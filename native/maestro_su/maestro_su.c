/*
 * maestro-su: Standalone Root Client & Unix-Socket Daemon for Rooting Maestro
 * Completely independent of Magisk (magiskd), KernelSU (ksud), and APatch (apd).
 *
 * Build with Android NDK (see build_ndk.sh):
 *   aarch64-linux-android28-clang -O2 -Wall -Wextra -static -o maestro-su maestro_su.c
 *
 * Modes:
 *   maestro-su -v             Print version string
 *   maestro-su -V             Print numeric version code
 *   maestro-su --status       Check whether the maestrod socket is reachable
 *   maestro-su --id           Execute `id` via maestrod
 *   maestro-su -c "<cmd>"     Execute a shell command as uid=0 via maestrod
 *   maestro-su --daemon       Start maestrod (must be launched as uid=0 from init/ramdisk)
 *
 * Security model:
 *   - Uses abstract Unix domain socket "\0maestro_su_daemon"
 *   - Verifies caller UID using kernel-enforced SO_PEERCRED (never trusts caller input)
 *   - Evaluates per-UID policy from /data/adb/maestro/policies.conf (uid=allow|deny)
 *   - Always allows uid=0 (root) and shell/ADB bootstrap uid=2000 only if explicitly allowed
 */

#define _GNU_SOURCE
#include <errno.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/types.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <unistd.h>

#define MAESTRO_VERSION_STR "maestro-su 1.0.0-standalone"
#define MAESTRO_VERSION_CODE 10000
#define MAESTRO_SOCKET_NAME "maestro_su_daemon"
#define MAESTRO_POLICY_FILE "/data/adb/maestro/policies.conf"
#define MAESTRO_MAX_CMD 4096

static int make_abstract_addr(struct sockaddr_un *addr) {
    memset(addr, 0, sizeof(*addr));
    addr->sun_family = AF_UNIX;
    /* Leading NUL byte selects Linux abstract socket namespace */
    size_t name_len = strlen(MAESTRO_SOCKET_NAME);
    if (name_len + 2 > sizeof(addr->sun_path)) return -1;
    addr->sun_path[0] = '\0';
    memcpy(addr->sun_path + 1, MAESTRO_SOCKET_NAME, name_len);
    return (int)(sizeof(sa_family_t) + 1 + name_len);
}

static int is_uid_allowed(uid_t caller_uid) {
    if (caller_uid == 0) return 1;

    FILE *fp = fopen(MAESTRO_POLICY_FILE, "r");
    if (!fp) return 0;

    char line[256];
    int allowed = 0;
    while (fgets(line, sizeof(line), fp) != NULL) {
        if (line[0] == '#' || line[0] == '\n') continue;
        unsigned int rule_uid = 0;
        char action[32] = {0};
        if (sscanf(line, "%u=%31s", &rule_uid, action) == 2) {
            if ((uid_t)rule_uid == caller_uid) {
                allowed = (strcmp(action, "allow") == 0) ? 1 : 0;
                break;
            }
        }
    }
    fclose(fp);
    return allowed;
}

static int read_full(int fd, void *buf, size_t n) {
    unsigned char *p = (unsigned char *)buf;
    size_t left = n;
    while (left > 0) {
        ssize_t r = read(fd, p, left);
        if (r < 0) {
            if (errno == EINTR) continue;
            return -1;
        }
        if (r == 0) return -1;
        p += (size_t)r;
        left -= (size_t)r;
    }
    return 0;
}

static int write_full(int fd, const void *buf, size_t n) {
    const unsigned char *p = (const unsigned char *)buf;
    size_t left = n;
    while (left > 0) {
        ssize_t w = write(fd, p, left);
        if (w < 0) {
            if (errno == EINTR) continue;
            return -1;
        }
        p += (size_t)w;
        left -= (size_t)w;
    }
    return 0;
}

static void handle_client(int client_fd) {
    struct ucred cred;
    socklen_t cred_len = sizeof(cred);
    if (getsockopt(client_fd, SOL_SOCKET, SO_PEERCRED, &cred, &cred_len) != 0) {
        close(client_fd);
        return;
    }

    unsigned int cmd_len = 0;
    if (read_full(client_fd, &cmd_len, sizeof(cmd_len)) != 0 || cmd_len == 0 || cmd_len >= MAESTRO_MAX_CMD) {
        close(client_fd);
        return;
    }

    char cmd[MAESTRO_MAX_CMD];
    memset(cmd, 0, sizeof(cmd));
    if (read_full(client_fd, cmd, cmd_len) != 0) {
        close(client_fd);
        return;
    }
    cmd[cmd_len] = '\0';

    if (!is_uid_allowed(cred.uid)) {
        const char *deny_msg = "maestro-su: permission denied (add UID in /data/adb/maestro/policies.conf)\n";
        (void)write_full(client_fd, deny_msg, strlen(deny_msg));
        close(client_fd);
        return;
    }

    pid_t pid = fork();
    if (pid == 0) {
        if (dup2(client_fd, STDOUT_FILENO) < 0 || dup2(client_fd, STDERR_FILENO) < 0) {
            _exit(126);
        }
        close(client_fd);
        if (setgid(0) != 0 || setuid(0) != 0) {
            _exit(126);
        }
        execl("/system/bin/sh", "sh", "-c", cmd, (char *)NULL);
        _exit(127);
    } else if (pid > 0) {
        int status = 0;
        (void)waitpid(pid, &status, 0);
    }
    close(client_fd);
}

static int run_daemon(void) {
    if (getuid() != 0) {
        fprintf(stderr, "maestro-su --daemon: must be started as uid=0 (current uid=%u)\n", getuid());
        return 1;
    }
    signal(SIGPIPE, SIG_IGN);
    signal(SIGCHLD, SIG_IGN);

    int srv = socket(AF_UNIX, SOCK_STREAM, 0);
    if (srv < 0) {
        perror("socket");
        return 1;
    }

    struct sockaddr_un addr;
    int addr_len = make_abstract_addr(&addr);
    if (addr_len < 0) {
        close(srv);
        return 1;
    }

    if (bind(srv, (struct sockaddr *)&addr, (socklen_t)addr_len) != 0) {
        perror("bind");
        close(srv);
        return 1;
    }
    if (listen(srv, 16) != 0) {
        perror("listen");
        close(srv);
        return 1;
    }

    for (;;) {
        int cfd = accept(srv, NULL, NULL);
        if (cfd < 0) {
            if (errno == EINTR) continue;
            break;
        }
        pid_t worker = fork();
        if (worker == 0) {
            close(srv);
            handle_client(cfd);
            _exit(0);
        }
        close(cfd);
    }
    close(srv);
    return 0;
}

static int run_client(const char *cmd, int probe_only) {
    int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) {
        perror("socket");
        return 1;
    }
    struct sockaddr_un addr;
    int addr_len = make_abstract_addr(&addr);
    if (addr_len < 0 || connect(fd, (struct sockaddr *)&addr, (socklen_t)addr_len) != 0) {
        close(fd);
        if (probe_only) {
            fprintf(stderr, "maestrod: offline\n");
        } else {
            fprintf(stderr, "maestro-su: maestrod daemon is not running (requires uid=0 boot/ramdisk integration)\n");
        }
        return 1;
    }
    if (probe_only) {
        close(fd);
        printf("maestrod: online\n");
        return 0;
    }

    size_t len = strlen(cmd);
    if (len == 0 || len >= MAESTRO_MAX_CMD) {
        close(fd);
        fprintf(stderr, "maestro-su: invalid command length\n");
        return 2;
    }
    unsigned int send_len = (unsigned int)len;
    if (write_full(fd, &send_len, sizeof(send_len)) != 0 || write_full(fd, cmd, len) != 0) {
        close(fd);
        fprintf(stderr, "maestro-su: failed sending command\n");
        return 1;
    }

    char buf[4096];
    ssize_t r;
    while ((r = read(fd, buf, sizeof(buf))) > 0) {
        (void)write_full(STDOUT_FILENO, buf, (size_t)r);
    }
    close(fd);
    return 0;
}

int main(int argc, char **argv) {
    if (argc < 2) {
        printf("%s\nUsage: maestro-su [-v|-V|--status|--id|--daemon|-c <cmd>]\n", MAESTRO_VERSION_STR);
        return 0;
    }
    if (strcmp(argv[1], "-v") == 0) {
        printf("%s\n", MAESTRO_VERSION_STR);
        return 0;
    }
    if (strcmp(argv[1], "-V") == 0) {
        printf("%d\n", MAESTRO_VERSION_CODE);
        return 0;
    }
    if (strcmp(argv[1], "--status") == 0) {
        return run_client("", 1);
    }
    if (strcmp(argv[1], "--daemon") == 0) {
        return run_daemon();
    }
    if (strcmp(argv[1], "--id") == 0) {
        return run_client("id", 0);
    }
    if (strcmp(argv[1], "-c") == 0 && argc >= 3) {
        return run_client(argv[2], 0);
    }
    fprintf(stderr, "maestro-su: unknown arguments\n");
    return 2;
}
