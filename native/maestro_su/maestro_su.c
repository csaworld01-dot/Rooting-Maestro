/*
 * maestro-su v1.3.6: Standalone Root Client, Takeover Daemon & Superuser Policy Engine
 * Completely independent of Magisk (magiskd), KernelSU (ksud), and APatch (apd).
 *
 * Build with Android NDK (API 24+, compatible with Android 7.1.2+):
 *   aarch64-linux-android24-clang -O2 -Wall -Wextra -fPIE -pie -o maestro-su maestro_su.c
 *
 * Client modes:
 *   maestro-su -v / --version              Print version string
 *   maestro-su -V                          Print numeric version code
 *   maestro-su --status                    Check whether maestrod socket is reachable
 *   maestro-su --takeover-check            Print live SU takeover diagnostics (key=value)
 *   maestro-su --id                        Execute `id` via maestrod
 *   maestro-su -c "<cmd>"                  Execute a shell command as uid=0 via maestrod
 *   maestro-su [0] [sh] [-c "<cmd>"]       Standard Android su invocation compatibility
 *   maestro-su (stdin)                     Read shell script from stdin and execute
 *   maestro-su --decide <id> <a|d> <0|1> <token>
 *                                          Submit user Allow/Deny prompt decision
 *   maestro-su --reqinfo <id> <token>      Fetch pending request command preview
 *
 * Daemon mode:
 *   maestro-su --daemon                    Start maestrod (must run as uid=0)
 *
 * Security model:
 *   - Uses abstract Unix domain socket "\0maestro_su_daemon"
 *   - Verifies caller UID via kernel-enforced SO_PEERCRED (never trusts caller input)
 *   - Evaluates /data/adb/maestro/policies.conf:
 *       uid=allow|1|<epoch_ms>|<label>   (Remember Forever = Allow)
 *       uid=deny|1|<epoch_ms>|<label>    (Remember Forever = Deny)
 *       uid=ask|0|<epoch_ms>|<label>     (Ask Every Time)
 *       uid=allow / uid=deny             (Legacy short format)
 *   - Logs non-root requests to /data/adb/maestro/requests.log:
 *       <epoch_ms>|<uid>|<GRANTED|DENIED>|<cmd_preview>
 *   - Prompts Rooting Maestro SuperuserPromptActivity FIRST via /system/bin/am (posts interactive notification)
 *     (never delegates or falls through to Magisk!)
 *   - Validates prompt decisions against manager_uid + .prompt_token
 */

#define _GNU_SOURCE
#include <ctype.h>
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/file.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/time.h>
#include <sys/types.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>

#define MAESTRO_VERSION_STR   "maestro-su 1.3.6-takeover"
#define MAESTRO_VERSION_CODE  10306
#define MAESTRO_SOCKET_NAME   "maestro_su_daemon"
#define MAESTRO_HOME          "/data/adb/maestro"
#define MAESTRO_BIN_PATH      "/data/adb/maestro/bin/maestro-su"
#define MAESTRO_POLICY_FILE   "/data/adb/maestro/policies.conf"
#define MAESTRO_POLICY_LOCK   "/data/adb/maestro/.policies.lock"
#define MAESTRO_LOG_FILE      "/data/adb/maestro/requests.log"
#define MAESTRO_MANAGER_FILE  "/data/adb/maestro/manager_uid"
#define MAESTRO_TOKEN_FILE    "/data/adb/maestro/.prompt_token"
#define MAESTRO_PROMPTS_DIR   "/data/adb/maestro/prompts"
#define MAESTRO_BOOT_SCRIPT   "/data/adb/service.d/00-maestro-takeover.sh"
#define MAESTRO_POSTFS_SCRIPT "/data/adb/post-fs-data.d/00-maestro-takeover.sh"
#define MAESTRO_APP_COMPONENT "com.aistudio.rootingmaestro.xkmvqp/com.example.ui.SuperuserPromptActivity"

#define MAESTRO_MAX_CMD       8192
#define MAESTRO_MAX_LOG_LINES 300
#define MAESTRO_PROMPT_WAIT_S 60

/* Framed response types from maestrod -> client */
#define MSG_STDOUT 1U
#define MSG_STDERR 2U
#define MSG_EXIT   3U

/* Policy lookup results */
#define POL_ASK    0
#define POL_ALLOW  1
#define POL_DENY   2

static unsigned long long now_epoch_ms(void) {
    struct timeval tv;
    if (gettimeofday(&tv, NULL) != 0) return 0ULL;
    return (unsigned long long)tv.tv_sec * 1000ULL + (unsigned long long)(tv.tv_usec / 1000ULL);
}

static int make_abstract_addr(struct sockaddr_un *addr) {
    size_t name_len = strlen(MAESTRO_SOCKET_NAME);
    memset(addr, 0, sizeof(*addr));
    addr->sun_family = AF_UNIX;
    if (name_len + 2 > sizeof(addr->sun_path)) return -1;
    addr->sun_path[0] = '\0';
    memcpy(addr->sun_path + 1, MAESTRO_SOCKET_NAME, name_len);
    return (int)(sizeof(sa_family_t) + 1 + name_len);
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

static int send_frame(int fd, uint32_t type, const void *data, uint32_t len) {
    uint32_t hdr[2];
    hdr[0] = type;
    hdr[1] = len;
    if (write_full(fd, hdr, sizeof(hdr)) != 0) return -1;
    if (len > 0 && data != NULL) {
        if (write_full(fd, data, (size_t)len) != 0) return -1;
    }
    return 0;
}

static int send_exit_code(int fd, int32_t code) {
    return send_frame(fd, MSG_EXIT, &code, (uint32_t)sizeof(code));
}

static int send_stderr_str(int fd, const char *s) {
    return send_frame(fd, MSG_STDERR, s, (uint32_t)strlen(s));
}

static void trim_line(char *s) {
    size_t n = strlen(s);
    while (n > 0 && (s[n - 1] == '\n' || s[n - 1] == '\r' || s[n - 1] == ' ' || s[n - 1] == '\t')) {
        s[n - 1] = '\0';
        n--;
    }
}

static void sanitize_single_line(const char *src, char *dst, size_t dst_sz) {
    size_t j = 0;
    size_t i = 0;
    if (dst_sz == 0) return;
    while (src[i] != '\0' && j + 1 < dst_sz) {
        unsigned char c = (unsigned char)src[i++];
        if (c == '|' || c == '\n' || c == '\r' || c == '\t') {
            dst[j++] = ' ';
        } else if (c >= 32 && c < 127) {
            dst[j++] = (char)c;
        }
    }
    dst[j] = '\0';
}

static int is_safe_id(const char *s) {
    size_t i = 0;
    if (s == NULL || s[0] == '\0') return 0;
    while (s[i] != '\0') {
        unsigned char c = (unsigned char)s[i++];
        if (!(isalnum(c) || c == '_' || c == '-')) return 0;
        if (i > 96) return 0;
    }
    return 1;
}

static int read_first_line(const char *path, char *buf, size_t buf_sz) {
    FILE *fp = fopen(path, "r");
    if (!fp) return -1;
    if (!fgets(buf, (int)buf_sz, fp)) {
        fclose(fp);
        return -1;
    }
    fclose(fp);
    trim_line(buf);
    return 0;
}

static uid_t read_manager_uid(void) {
    char buf[64];
    unsigned long v = 0;
    char *end = NULL;
    if (read_first_line(MAESTRO_MANAGER_FILE, buf, sizeof(buf)) != 0) return 0;
    v = strtoul(buf, &end, 10);
    if (end == buf || v == 0UL) return 0;
    return (uid_t)v;
}

static int verify_prompt_token(const char *token) {
    char stored[128];
    if (token == NULL || token[0] == '\0') return 0;
    if (read_first_line(MAESTRO_TOKEN_FILE, stored, sizeof(stored)) != 0) return 0;
    if (stored[0] == '\0') return 0;
    if (strlen(stored) != strlen(token)) return 0;
    return strcmp(stored, token) == 0 ? 1 : 0;
}

static int lookup_uid_policy(uid_t caller_uid) {
    FILE *fp;
    char line[512];
    int decision = POL_ASK;

    if (caller_uid == 0) return POL_ALLOW;

    {
        uid_t mgr_uid = read_manager_uid();
        if (mgr_uid != 0 && caller_uid == mgr_uid) {
            /* Manager app can be overridden in policies.conf; default Allow */
            decision = POL_ALLOW;
        }
    }

    fp = fopen(MAESTRO_POLICY_FILE, "r");
    if (!fp) return decision;

    while (fgets(line, sizeof(line), fp) != NULL) {
        unsigned int rule_uid = 0;
        char *eq;
        char *val;
        char *bar1;
        char *bar2;
        char action[32];
        int remember = 1;

        trim_line(line);
        if (line[0] == '#' || line[0] == '\0') continue;
        eq = strchr(line, '=');
        if (!eq) continue;
        *eq = '\0';
        rule_uid = (unsigned int)strtoul(line, NULL, 10);
        if ((uid_t)rule_uid != caller_uid) continue;

        val = eq + 1;
        memset(action, 0, sizeof(action));
        bar1 = strchr(val, '|');
        if (bar1 != NULL) {
            size_t alen = (size_t)(bar1 - val);
            if (alen >= sizeof(action)) alen = sizeof(action) - 1;
            memcpy(action, val, alen);
            action[alen] = '\0';
            bar2 = strchr(bar1 + 1, '|');
            if (bar2 != NULL) {
                char rem_buf[8];
                size_t rlen = (size_t)(bar2 - (bar1 + 1));
                if (rlen >= sizeof(rem_buf)) rlen = sizeof(rem_buf) - 1;
                memcpy(rem_buf, bar1 + 1, rlen);
                rem_buf[rlen] = '\0';
                remember = atoi(rem_buf);
            } else {
                remember = atoi(bar1 + 1);
            }
        } else {
            strncpy(action, val, sizeof(action) - 1);
            remember = (strcmp(action, "ask") == 0) ? 0 : 1;
        }

        if (strcmp(action, "ask") == 0 || remember == 0) {
            decision = POL_ASK;
        } else if (strcmp(action, "allow") == 0) {
            decision = POL_ALLOW;
        } else if (strcmp(action, "deny") == 0) {
            decision = POL_DENY;
        }
        break;
    }
    fclose(fp);
    return decision;
}

static void save_uid_policy(uid_t target_uid, const char *action, int remember) {
    FILE *in_fp;
    FILE *out_fp;
    int lock_fd;
    char tmp_path[192];
    char line[512];
    char prefix[32];
    char saved_label[96];
    size_t prefix_len;
    unsigned long long ts = now_epoch_ms();

    (void)mkdir(MAESTRO_HOME, 0700);
    lock_fd = open(MAESTRO_POLICY_LOCK, O_CREAT | O_RDWR, 0600);
    if (lock_fd >= 0) {
        (void)flock(lock_fd, LOCK_EX);
    }

    snprintf(tmp_path, sizeof(tmp_path), "%s.tmp.%ld", MAESTRO_POLICY_FILE, (long)getpid());
    snprintf(prefix, sizeof(prefix), "%u=", (unsigned int)target_uid);
    prefix_len = strlen(prefix);
    saved_label[0] = '\0';

    out_fp = fopen(tmp_path, "w");
    if (!out_fp) {
        if (lock_fd >= 0) {
            (void)flock(lock_fd, LOCK_UN);
            close(lock_fd);
        }
        return;
    }

    in_fp = fopen(MAESTRO_POLICY_FILE, "r");
    if (in_fp != NULL) {
        while (fgets(line, sizeof(line), in_fp) != NULL) {
            if (strncmp(line, prefix, prefix_len) == 0) {
                char *p1 = strchr(line + prefix_len, '|');
                char *p2 = p1 ? strchr(p1 + 1, '|') : NULL;
                char *p3 = p2 ? strchr(p2 + 1, '|') : NULL;
                if (p3 != NULL) {
                    strncpy(saved_label, p3 + 1, sizeof(saved_label) - 1);
                    saved_label[sizeof(saved_label) - 1] = '\0';
                    trim_line(saved_label);
                }
                continue;
            }
            fputs(line, out_fp);
        }
        fclose(in_fp);
    } else {
        fputs("# Rooting Maestro standalone superuser policy file\n", out_fp);
        fputs("# Format: <uid>=<allow|deny|ask>|<remember:1|0>|<updated_ms>|<label>\n", out_fp);
        fputs("0=allow|1|0|root\n", out_fp);
    }

    fprintf(out_fp, "%u=%s|%d|%llu|%s\n", (unsigned int)target_uid, action, remember ? 1 : 0, ts, saved_label);
    fclose(out_fp);
    (void)chmod(tmp_path, 0600);
    (void)rename(tmp_path, MAESTRO_POLICY_FILE);
    (void)chmod(MAESTRO_POLICY_FILE, 0600);

    if (lock_fd >= 0) {
        (void)flock(lock_fd, LOCK_UN);
        close(lock_fd);
    }
}

static void append_request_log(uid_t caller_uid, int granted, const char *cmd) {
    FILE *fp;
    char safe_cmd[256];
    unsigned long long ts = now_epoch_ms();

    if (caller_uid == 0) return;

    (void)mkdir(MAESTRO_HOME, 0700);
    sanitize_single_line(cmd, safe_cmd, sizeof(safe_cmd));
    fp = fopen(MAESTRO_LOG_FILE, "a");
    if (!fp) return;
    fprintf(fp, "%llu|%u|%s|%s\n", ts, (unsigned int)caller_uid, granted ? "GRANTED" : "DENIED", safe_cmd);
    fclose(fp);
    (void)chmod(MAESTRO_LOG_FILE, 0600);
}

static void launch_prompt_ui(const char *req_id, uid_t caller_uid, const char *token) {
    char uid_str[32];
    pid_t pid;

    snprintf(uid_str, sizeof(uid_str), "%u", (unsigned int)caller_uid);
    pid = fork();
    if (pid == 0) {
        int devnull = open("/dev/null", O_RDONLY);
        int logfd;
        if (devnull >= 0) {
            (void)dup2(devnull, STDIN_FILENO);
            if (devnull > 2) close(devnull);
        }
        (void)mkdir(MAESTRO_HOME "/logs", 0700);
        logfd = open(MAESTRO_HOME "/logs/maestrod.log", O_WRONLY | O_CREAT | O_APPEND, 0600);
        if (logfd >= 0) {
            (void)dup2(logfd, STDOUT_FILENO);
            (void)dup2(logfd, STDERR_FILENO);
            if (logfd > 2) close(logfd);
        } else {
            int dnout = open("/dev/null", O_WRONLY);
            if (dnout >= 0) {
                (void)dup2(dnout, STDOUT_FILENO);
                (void)dup2(dnout, STDERR_FILENO);
                if (dnout > 2) close(dnout);
            }
        }
        (void)setgid(0);
        (void)setuid(0);
        execl(
            "/system/bin/am", "am",
            "start",
            "--user", "0",
            "-n", MAESTRO_APP_COMPONENT,
            "-f", "0x10000000", /* FLAG_ACTIVITY_NEW_TASK (preserve active prompt dialog) */
            "--es", "req_id", req_id,
            "--ei", "caller_uid", uid_str,
            "--es", "token", token,
            (char *)NULL
        );
        fprintf(stderr, "maestrod: execl(/system/bin/am) failed errno=%d\n", errno);
        _exit(127);
    } else if (pid > 0) {
        int st = 0;
        (void)waitpid(pid, &st, 0);
        if (WIFEXITED(st) && WEXITSTATUS(st) != 0) {
            FILE *lf = fopen(MAESTRO_HOME "/logs/maestrod.log", "a");
            if (lf != NULL) {
                fprintf(lf, "maestrod: am start failed exit=%d req=%s uid=%u\n",
                        WEXITSTATUS(st), req_id, (unsigned int)caller_uid);
                fclose(lf);
            }
        }
    }
}

static int request_user_prompt(uid_t caller_uid, const char *cmd) {
    char token[128];
    char req_id[96];
    char req_path[256];
    char dec_path[256];
    FILE *fp;
    int waited_ms = 0;
    int decision = POL_DENY;

    if (read_first_line(MAESTRO_TOKEN_FILE, token, sizeof(token)) != 0 || token[0] == '\0') {
        return POL_DENY;
    }

    (void)mkdir(MAESTRO_HOME, 0700);
    (void)mkdir(MAESTRO_PROMPTS_DIR, 0700);
    snprintf(req_id, sizeof(req_id), "r_%u_%ld_%llu",
             (unsigned int)caller_uid, (long)getpid(), now_epoch_ms());
    snprintf(req_path, sizeof(req_path), "%s/%s.req", MAESTRO_PROMPTS_DIR, req_id);
    snprintf(dec_path, sizeof(dec_path), "%s/%s.dec", MAESTRO_PROMPTS_DIR, req_id);

    fp = fopen(req_path, "w");
    if (!fp) return POL_DENY;
    fprintf(fp, "%u\n%s\n", (unsigned int)caller_uid, cmd);
    fclose(fp);
    (void)chmod(req_path, 0600);

    launch_prompt_ui(req_id, caller_uid, token);

    while (waited_ms < MAESTRO_PROMPT_WAIT_S * 1000) {
        char dec_buf[64];
        if (read_first_line(dec_path, dec_buf, sizeof(dec_buf)) == 0) {
            if (strncmp(dec_buf, "allow", 5) == 0) {
                decision = POL_ALLOW;
            } else {
                decision = POL_DENY;
            }
            break;
        }
        usleep(150000);
        waited_ms += 150;
    }

    (void)unlink(req_path);
    (void)unlink(dec_path);
    return decision;
}

static void handle_decide_msg(int client_fd, uid_t peer_uid, const char *payload) {
    char req_id[96];
    char action[16];
    int remember = 0;
    char token[128];
    char req_path[256];
    char dec_path[256];
    char uid_line[64];
    uid_t mgr_uid = read_manager_uid();
    uid_t target_uid;
    FILE *fp;

    if (peer_uid != 0 && (mgr_uid == 0 || peer_uid != mgr_uid)) {
        (void)send_stderr_str(client_fd, "maestro-su: unauthorized decider UID\n");
        (void)send_exit_code(client_fd, 13);
        return;
    }

    memset(req_id, 0, sizeof(req_id));
    memset(action, 0, sizeof(action));
    memset(token, 0, sizeof(token));
    if (sscanf(payload, "%95s %15s %d %127s", req_id, action, &remember, token) != 4) {
        (void)send_stderr_str(client_fd, "maestro-su: invalid decide payload\n");
        (void)send_exit_code(client_fd, 2);
        return;
    }
    if (!is_safe_id(req_id) || !verify_prompt_token(token)) {
        (void)send_stderr_str(client_fd, "maestro-su: invalid token or request id\n");
        (void)send_exit_code(client_fd, 13);
        return;
    }
    if (strcmp(action, "allow") != 0 && strcmp(action, "deny") != 0) {
        (void)send_stderr_str(client_fd, "maestro-su: action must be allow or deny\n");
        (void)send_exit_code(client_fd, 2);
        return;
    }

    snprintf(req_path, sizeof(req_path), "%s/%s.req", MAESTRO_PROMPTS_DIR, req_id);
    if (read_first_line(req_path, uid_line, sizeof(uid_line)) == 0) {
        target_uid = (uid_t)strtoul(uid_line, NULL, 10);
        if (target_uid != 0) {
            if (remember) {
                save_uid_policy(target_uid, action, 1);
            } else {
                save_uid_policy(target_uid, "ask", 0);
            }
        }
    }

    snprintf(dec_path, sizeof(dec_path), "%s/%s.dec", MAESTRO_PROMPTS_DIR, req_id);
    {
        char dec_tmp[288];
        snprintf(dec_tmp, sizeof(dec_tmp), "%s.tmp.%ld", dec_path, (long)getpid());
        fp = fopen(dec_tmp, "w");
        if (fp != NULL) {
            fprintf(fp, "%s\n", action);
            fclose(fp);
            (void)chmod(dec_tmp, 0600);
            if (rename(dec_tmp, dec_path) != 0) {
                (void)unlink(dec_tmp);
            }
        }
    }
    (void)send_frame(client_fd, MSG_STDOUT, "OK\n", 3U);
    (void)send_exit_code(client_fd, 0);
}

static void handle_reqinfo_msg(int client_fd, uid_t peer_uid, const char *payload) {
    char req_id[96];
    char token[128];
    char req_path[256];
    char line[MAESTRO_MAX_CMD];
    uid_t mgr_uid = read_manager_uid();
    FILE *fp;

    if (peer_uid != 0 && (mgr_uid == 0 || peer_uid != mgr_uid)) {
        (void)send_exit_code(client_fd, 13);
        return;
    }
    memset(req_id, 0, sizeof(req_id));
    memset(token, 0, sizeof(token));
    if (sscanf(payload, "%95s %127s", req_id, token) != 2 || !is_safe_id(req_id) || !verify_prompt_token(token)) {
        (void)send_exit_code(client_fd, 13);
        return;
    }

    snprintf(req_path, sizeof(req_path), "%s/%s.req", MAESTRO_PROMPTS_DIR, req_id);
    fp = fopen(req_path, "r");
    if (!fp) {
        (void)send_exit_code(client_fd, 1);
        return;
    }
    /* Skip first line (UID), send remaining command preview */
    if (fgets(line, sizeof(line), fp) != NULL) {
        size_t n;
        while ((n = fread(line, 1, sizeof(line), fp)) > 0) {
            (void)send_frame(client_fd, MSG_STDOUT, line, (uint32_t)n);
        }
    }
    fclose(fp);
    (void)send_exit_code(client_fd, 0);
}

static void exec_and_stream(int client_fd, const char *cmd) {
    int out_pipe[2];
    int err_pipe[2];
    pid_t pid;
    int exit_code = 1;

    if (pipe(out_pipe) != 0) {
        (void)send_stderr_str(client_fd, "maestro-su: pipe failed\n");
        (void)send_exit_code(client_fd, 1);
        return;
    }
    if (pipe(err_pipe) != 0) {
        close(out_pipe[0]);
        close(out_pipe[1]);
        (void)send_stderr_str(client_fd, "maestro-su: pipe failed\n");
        (void)send_exit_code(client_fd, 1);
        return;
    }

    pid = fork();
    if (pid == 0) {
        close(out_pipe[0]);
        close(err_pipe[0]);
        if (dup2(out_pipe[1], STDOUT_FILENO) < 0 || dup2(err_pipe[1], STDERR_FILENO) < 0) {
            _exit(126);
        }
        close(out_pipe[1]);
        close(err_pipe[1]);
        close(client_fd);
        if (setgid(0) != 0 || setuid(0) != 0) {
            _exit(126);
        }
        execl("/system/bin/sh", "sh", "-c", cmd, (char *)NULL);
        _exit(127);
    }

    close(out_pipe[1]);
    close(err_pipe[1]);

    if (pid > 0) {
        int out_open = 1;
        int err_open = 1;
        char buf[4096];
        while (out_open || err_open) {
            fd_set rfds;
            int maxfd = -1;
            int sel;
            FD_ZERO(&rfds);
            if (out_open) {
                FD_SET(out_pipe[0], &rfds);
                if (out_pipe[0] > maxfd) maxfd = out_pipe[0];
            }
            if (err_open) {
                FD_SET(err_pipe[0], &rfds);
                if (err_pipe[0] > maxfd) maxfd = err_pipe[0];
            }
            sel = select(maxfd + 1, &rfds, NULL, NULL, NULL);
            if (sel < 0) {
                if (errno == EINTR) continue;
                break;
            }
            if (out_open && FD_ISSET(out_pipe[0], &rfds)) {
                ssize_t r = read(out_pipe[0], buf, sizeof(buf));
                if (r > 0) (void)send_frame(client_fd, MSG_STDOUT, buf, (uint32_t)r);
                else out_open = 0;
            }
            if (err_open && FD_ISSET(err_pipe[0], &rfds)) {
                ssize_t r = read(err_pipe[0], buf, sizeof(buf));
                if (r > 0) (void)send_frame(client_fd, MSG_STDERR, buf, (uint32_t)r);
                else err_open = 0;
            }
        }
        close(out_pipe[0]);
        close(err_pipe[0]);
        {
            int status = 0;
            if (waitpid(pid, &status, 0) > 0) {
                if (WIFEXITED(status)) exit_code = WEXITSTATUS(status);
                else if (WIFSIGNALED(status)) exit_code = 128 + WTERMSIG(status);
            }
        }
    } else {
        close(out_pipe[0]);
        close(err_pipe[0]);
        (void)send_stderr_str(client_fd, "maestro-su: fork failed\n");
        exit_code = 126;
    }

    (void)send_exit_code(client_fd, (int32_t)exit_code);
}

static void handle_client(int client_fd) {
    struct ucred cred;
    socklen_t cred_len = sizeof(cred);
    uint32_t cmd_len = 0;
    char cmd[MAESTRO_MAX_CMD];
    int decision;

    if (getsockopt(client_fd, SOL_SOCKET, SO_PEERCRED, &cred, &cred_len) != 0) {
        close(client_fd);
        return;
    }
    if (read_full(client_fd, &cmd_len, sizeof(cmd_len)) != 0 || cmd_len == 0 || cmd_len >= MAESTRO_MAX_CMD) {
        close(client_fd);
        return;
    }
    memset(cmd, 0, sizeof(cmd));
    if (read_full(client_fd, cmd, (size_t)cmd_len) != 0) {
        close(client_fd);
        return;
    }
    cmd[cmd_len] = '\0';

    /* Internal control messages */
    if (strncmp(cmd, "__MAESTRO_DECIDE__ ", 19) == 0) {
        handle_decide_msg(client_fd, cred.uid, cmd + 19);
        close(client_fd);
        return;
    }
    if (strncmp(cmd, "__MAESTRO_REQINFO__ ", 20) == 0) {
        handle_reqinfo_msg(client_fd, cred.uid, cmd + 20);
        close(client_fd);
        return;
    }

    decision = lookup_uid_policy(cred.uid);
    if (decision == POL_ASK) {
        decision = request_user_prompt(cred.uid, cmd);
    }

    if (decision != POL_ALLOW) {
        append_request_log(cred.uid, 0, cmd);
        (void)send_stderr_str(client_fd, "maestro-su: Permission denied by Rooting Maestro\n");
        (void)send_exit_code(client_fd, 13);
        close(client_fd);
        return;
    }

    append_request_log(cred.uid, 1, cmd);
    exec_and_stream(client_fd, cmd);
    close(client_fd);
}

static int run_daemon(void) {
    int srv;
    struct sockaddr_un addr;
    int addr_len;

    if (getuid() != 0) {
        fprintf(stderr, "maestro-su --daemon: must be started as uid=0 (current uid=%u)\n", getuid());
        return 1;
    }
    signal(SIGPIPE, SIG_IGN);
    signal(SIGCHLD, SIG_IGN);
    (void)mkdir(MAESTRO_HOME, 0700);
    (void)mkdir(MAESTRO_PROMPTS_DIR, 0700);

    srv = socket(AF_UNIX, SOCK_STREAM, 0);
    if (srv < 0) {
        perror("socket");
        return 1;
    }
    addr_len = make_abstract_addr(&addr);
    if (addr_len < 0) {
        close(srv);
        return 1;
    }
    if (bind(srv, (struct sockaddr *)&addr, (socklen_t)addr_len) != 0) {
        perror("bind");
        close(srv);
        return 1;
    }
    if (listen(srv, 32) != 0) {
        perror("listen");
        close(srv);
        return 1;
    }

    for (;;) {
        int cfd = accept(srv, NULL, NULL);
        pid_t worker;
        if (cfd < 0) {
            if (errno == EINTR) continue;
            break;
        }
        worker = fork();
        if (worker == 0) {
            close(srv);
            /* Parent ignores SIGCHLD to reap workers, but each worker MUST restore
             * SIG_DFL so waitpid() in exec_and_stream() & launch_prompt_ui() returns
             * the real child exit code instead of failing with ECHILD (exit 1). */
            signal(SIGCHLD, SIG_DFL);
            handle_client(cfd);
            _exit(0);
        }
        close(cfd);
    }
    close(srv);
    return 0;
}

static int run_client(const char *cmd, int probe_only) {
    int fd;
    struct sockaddr_un addr;
    int addr_len;
    size_t len;
    uint32_t send_len;
    int exit_code = 1;

    fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) {
        perror("socket");
        return 1;
    }
    addr_len = make_abstract_addr(&addr);
    if (addr_len < 0 || connect(fd, (struct sockaddr *)&addr, (socklen_t)addr_len) != 0) {
        close(fd);
        if (probe_only) {
            fprintf(stderr, "maestrod: offline\n");
        } else {
            fprintf(stderr, "maestro-su: maestrod daemon is offline\n");
        }
        return 1;
    }
    if (probe_only) {
        close(fd);
        printf("maestrod: online\n");
        return 0;
    }

    len = strlen(cmd);
    if (len == 0 || len >= MAESTRO_MAX_CMD) {
        close(fd);
        fprintf(stderr, "maestro-su: invalid command length\n");
        return 2;
    }
    send_len = (uint32_t)len;
    if (write_full(fd, &send_len, sizeof(send_len)) != 0 || write_full(fd, cmd, len) != 0) {
        close(fd);
        fprintf(stderr, "maestro-su: failed sending command\n");
        return 1;
    }

    for (;;) {
        uint32_t hdr[2];
        uint32_t mtype;
        uint32_t mlen;
        if (read_full(fd, hdr, sizeof(hdr)) != 0) break;
        mtype = hdr[0];
        mlen = hdr[1];
        if (mtype == MSG_EXIT) {
            int32_t code = 1;
            if (mlen == sizeof(code) && read_full(fd, &code, sizeof(code)) == 0) {
                exit_code = (int)code;
            }
            break;
        } else if (mtype == MSG_STDOUT || mtype == MSG_STDERR) {
            int target_fd = (mtype == MSG_STDOUT) ? STDOUT_FILENO : STDERR_FILENO;
            uint32_t left = mlen;
            char buf[4096];
            while (left > 0) {
                size_t chunk = (left > sizeof(buf)) ? sizeof(buf) : (size_t)left;
                if (read_full(fd, buf, chunk) != 0) {
                    close(fd);
                    return exit_code;
                }
                (void)write_full(target_fd, buf, chunk);
                left -= (uint32_t)chunk;
            }
        } else {
            break;
        }
    }

    close(fd);
    return exit_code;
}

static int is_daemon_online(void) {
    int fd;
    struct sockaddr_un addr;
    int addr_len;
    int ok = 0;

    fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) return 0;
    addr_len = make_abstract_addr(&addr);
    if (addr_len >= 0 && connect(fd, (struct sockaddr *)&addr, (socklen_t)addr_len) == 0) {
        ok = 1;
    }
    close(fd);
    return ok;
}

static int check_su_path_is_maestro(const char *path, char *out_target, size_t out_sz) {
    char resolved[PATH_MAX];
    struct stat st_cand;
    struct stat st_bin;
    ssize_t n;

    if (out_target != NULL && out_sz > 0) {
        out_target[0] = '\0';
    }
    memset(resolved, 0, sizeof(resolved));
    n = readlink(path, resolved, sizeof(resolved) - 1);
    if (n > 0) {
        resolved[n] = '\0';
        if (out_target != NULL && out_sz > 0) {
            strncpy(out_target, resolved, out_sz - 1);
            out_target[out_sz - 1] = '\0';
        }
        if (strstr(resolved, "maestro-su") != NULL) return 1;
    } else if (realpath(path, resolved) != NULL) {
        if (out_target != NULL && out_sz > 0) {
            strncpy(out_target, resolved, out_sz - 1);
            out_target[out_sz - 1] = '\0';
        }
        if (strstr(resolved, "maestro-su") != NULL) return 1;
    } else {
        if (out_target != NULL && out_sz > 0) {
            strncpy(out_target, "missing", out_sz - 1);
            out_target[out_sz - 1] = '\0';
        }
    }

    if (stat(path, &st_cand) == 0 && stat(MAESTRO_BIN_PATH, &st_bin) == 0 &&
        st_cand.st_dev == st_bin.st_dev && st_cand.st_ino == st_bin.st_ino) {
        if (out_target != NULL && out_sz > 0) {
            strncpy(out_target, MAESTRO_BIN_PATH " (bind)", out_sz - 1);
            out_target[out_sz - 1] = '\0';
        }
        return 1;
    }
    return 0;
}

static int run_takeover_check(void) {
    char sbin_link[PATH_MAX];
    char path_link[PATH_MAX];
    int daemon_ok = is_daemon_online();
    int sbin_is_maestro = 0;
    int path_is_maestro = 0;
    int boot_ok = (access(MAESTRO_BOOT_SCRIPT, X_OK) == 0 || access(MAESTRO_POSTFS_SCRIPT, X_OK) == 0) ? 1 : 0;
    char mgr_uid_buf[64];
    const char *path_candidates[] = { "/system/xbin/su", "/system/bin/su", "/su/bin/su", NULL };
    int idx;

    memset(sbin_link, 0, sizeof(sbin_link));
    memset(path_link, 0, sizeof(path_link));
    sbin_is_maestro = check_su_path_is_maestro("/sbin/su", sbin_link, sizeof(sbin_link));

    strncpy(path_link, "missing", sizeof(path_link) - 1);
    for (idx = 0; path_candidates[idx] != NULL; idx++) {
        char tmp_tgt[PATH_MAX];
        if (check_su_path_is_maestro(path_candidates[idx], tmp_tgt, sizeof(tmp_tgt))) {
            path_is_maestro = 1;
            snprintf(path_link, sizeof(path_link), "%s -> %s", path_candidates[idx], tmp_tgt);
            break;
        }
        if (strcmp(path_link, "missing") == 0 && strcmp(tmp_tgt, "missing") != 0) {
            snprintf(path_link, sizeof(path_link), "%s -> %s", path_candidates[idx], tmp_tgt);
        }
    }

    if (read_first_line(MAESTRO_MANAGER_FILE, mgr_uid_buf, sizeof(mgr_uid_buf)) != 0) {
        strncpy(mgr_uid_buf, "0", sizeof(mgr_uid_buf) - 1);
    }

    printf("version=%s\n", MAESTRO_VERSION_STR);
    printf("maestrod_online=%d\n", daemon_ok);
    printf("sbin_su_target=%s\n", sbin_link);
    printf("sbin_su_is_maestro=%d\n", sbin_is_maestro);
    printf("path_su_target=%s\n", path_link);
    printf("path_su_is_maestro=%d\n", path_is_maestro);
    printf("boot_script_installed=%d\n", boot_ok);
    printf("manager_uid=%s\n", mgr_uid_buf);
    printf("takeover_active=%d\n", (daemon_ok && (sbin_is_maestro || path_is_maestro)) ? 1 : 0);
    return 0;
}

static int read_stdin_cmd(char *buf, size_t buf_sz) {
    size_t total = 0;
    while (total + 1 < buf_sz) {
        ssize_t r = read(STDIN_FILENO, buf + total, buf_sz - 1 - total);
        if (r < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (r == 0) break;
        total += (size_t)r;
    }
    buf[total] = '\0';
    trim_line(buf);
    return (total > 0) ? 0 : -1;
}

int main(int argc, char **argv) {
    int i;
    const char *cmd_arg = NULL;

    if (argc < 2) {
        const char *prog = strrchr(argv[0], '/');
        prog = prog ? (prog + 1) : argv[0];
        if (strcmp(prog, "maestrod") == 0) {
            return run_daemon();
        }
        char stdin_buf[MAESTRO_MAX_CMD];
        if (!isatty(STDIN_FILENO) && read_stdin_cmd(stdin_buf, sizeof(stdin_buf)) == 0) {
            return run_client(stdin_buf, 0);
        }
        printf("%s\nUsage: maestro-su [-v|-V|--status|--takeover-check|--id|--daemon|-c <cmd>]\n", MAESTRO_VERSION_STR);
        return 0;
    }

    if (strcmp(argv[1], "-v") == 0 || strcmp(argv[1], "--version") == 0) {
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
    if (strcmp(argv[1], "--takeover-check") == 0) {
        return run_takeover_check();
    }
    if (strcmp(argv[1], "--daemon") == 0) {
        return run_daemon();
    }
    if (strcmp(argv[1], "--id") == 0) {
        return run_client("id", 0);
    }
    if (strcmp(argv[1], "--decide") == 0 && argc >= 6) {
        char msg[384];
        snprintf(msg, sizeof(msg), "__MAESTRO_DECIDE__ %s %s %s %s", argv[2], argv[3], argv[4], argv[5]);
        return run_client(msg, 0);
    }
    if (strcmp(argv[1], "--reqinfo") == 0 && argc >= 4) {
        char msg[384];
        snprintf(msg, sizeof(msg), "__MAESTRO_REQINFO__ %s %s", argv[2], argv[3]);
        return run_client(msg, 0);
    }

    /* Flexible Android su argument parsing (Root Checker, shells, scripts) */
    for (i = 1; i < argc; i++) {
        if (strcmp(argv[i], "-c") == 0 || strcmp(argv[i], "--command") == 0) {
            if (i + 1 < argc) {
                cmd_arg = argv[i + 1];
                break;
            }
        } else if (strcmp(argv[i], "-s") == 0 || strcmp(argv[i], "--shell") == 0) {
            i++; /* skip shell path */
        } else if (strcmp(argv[i], "-m") == 0 || strcmp(argv[i], "-mm") == 0 ||
                   strcmp(argv[i], "-p") == 0 || strcmp(argv[i], "--preserve-environment") == 0 ||
                   strcmp(argv[i], "--mount-master") == 0 || strcmp(argv[i], "-") == 0 ||
                   strcmp(argv[i], "0") == 0 || strcmp(argv[i], "root") == 0) {
            continue;
        } else if (strcmp(argv[i], "sh") == 0 && i + 2 < argc && strcmp(argv[i + 1], "-c") == 0) {
            cmd_arg = argv[i + 2];
            break;
        } else if (argv[i][0] != '-') {
            cmd_arg = argv[i];
            break;
        }
    }

    if (cmd_arg != NULL) {
        return run_client(cmd_arg, 0);
    }

    {
        char stdin_buf[MAESTRO_MAX_CMD];
        if (!isatty(STDIN_FILENO) && read_stdin_cmd(stdin_buf, sizeof(stdin_buf)) == 0) {
            return run_client(stdin_buf, 0);
        }
    }

    fprintf(stderr, "maestro-su: no command specified\n");
    return 2;
}
