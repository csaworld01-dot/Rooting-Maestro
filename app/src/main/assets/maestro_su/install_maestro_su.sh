#!/system/bin/sh
# Rooting Maestro v1.3.6 — Real SU Takeover Bootstrap Script
# 1. Sets up /data/adb/maestro/{bin,modules,logs,prompts,backups}
# 2. Saves Rooting Maestro manager UID and secret prompt token
# 3. Installs maestro-su binary and restarts maestrod daemon
# 4. Backs up Magisk's /sbin/su and replaces /sbin/su (plus PATH su binaries)
#    with maestro-su so Maestro handles EVERY root prompt FIRST
# 5. Installs post-fs-data.d and service.d boot takeover hooks

set -e

MAESTRO_HOME="/data/adb/maestro"
BIN_DIR="$MAESTRO_HOME/bin"
MOD_DIR="$MAESTRO_HOME/modules"
LOG_DIR="$MAESTRO_HOME/logs"
PROMPT_DIR="$MAESTRO_HOME/prompts"
BACKUP_DIR="$MAESTRO_HOME/backups"
POLICY_FILE="$MAESTRO_HOME/policies.conf"
LOG_FILE="$MAESTRO_HOME/requests.log"
MANAGER_FILE="$MAESTRO_HOME/manager_uid"
TOKEN_FILE="$MAESTRO_HOME/.prompt_token"
MAESTRO_SU="$BIN_DIR/maestro-su"

if [ "$(id -u)" != "0" ]; then
  echo "ERROR: Run install_maestro_su.sh as uid=0 (root shell or recovery)."
  exit 1
fi

mkdir -p "$BIN_DIR" "$MOD_DIR" "$LOG_DIR" "$PROMPT_DIR" "$BACKUP_DIR"
chmod 700 "$MAESTRO_HOME" "$LOG_DIR" "$PROMPT_DIR" "$BACKUP_DIR"
chmod 755 "$BIN_DIR" "$MOD_DIR"

touch "$LOG_FILE"
chmod 600 "$LOG_FILE"

if [ ! -f "$POLICY_FILE" ]; then
  cat > "$POLICY_FILE" << 'EOF'
# Rooting Maestro standalone superuser policy file
# Format: <uid>=<allow|deny|ask>|<remember:1|0>|<updated_ms>|<label>
0=allow|1|0|root
EOF
  chmod 600 "$POLICY_FILE"
fi

# Save manager app UID ($2) and authorize it in policies.conf
APP_UID="${2:-}"
if [ -n "$APP_UID" ]; then
  echo "$APP_UID" > "$MANAGER_FILE"
  chmod 600 "$MANAGER_FILE"
  if ! grep -q "^${APP_UID}=" "$POLICY_FILE" 2>/dev/null; then
    echo "${APP_UID}=allow|1|0|Rooting Maestro" >> "$POLICY_FILE"
    chmod 600 "$POLICY_FILE"
    echo "Authorized Rooting Maestro manager UID $APP_UID"
  fi
fi

# Ensure secret prompt token exists (used by maestrod to verify Allow/Deny callbacks)
NEW_TOKEN="${3:-}"
if [ ! -s "$TOKEN_FILE" ]; then
  if [ -n "$NEW_TOKEN" ]; then
    echo "$NEW_TOKEN" > "$TOKEN_FILE"
  elif [ -r /proc/sys/kernel/random/uuid ]; then
    tr -d '-' < /proc/sys/kernel/random/uuid > "$TOKEN_FILE"
  else
    echo "maestro_$(date +%s)_$$" > "$TOKEN_FILE"
  fi
  chmod 600 "$TOKEN_FILE"
fi

# Create independent module installer helper (maestro-mod)
cat > "$BIN_DIR/maestro-mod" << 'EOF'
#!/system/bin/sh
set -e
ZIP="$1"
if [ -z "$ZIP" ] || [ ! -f "$ZIP" ]; then
  echo "Usage: maestro-mod /path/to/module.zip"
  exit 1
fi
TMP="/data/local/tmp/maestro_mod_$$"
mkdir -p "$TMP"
unzip -oq "$ZIP" -d "$TMP"
if [ ! -f "$TMP/module.prop" ]; then
  echo "ERROR: module.prop missing in $ZIP"
  rm -rf "$TMP"
  exit 2
fi
MOD_ID="$(grep '^id=' "$TMP/module.prop" | head -n1 | cut -d= -f2 | tr -cd 'A-Za-z0-9._-')"
if [ -z "$MOD_ID" ]; then
  echo "ERROR: invalid module id"
  rm -rf "$TMP"
  exit 3
fi
DEST="/data/adb/maestro/modules/$MOD_ID"
rm -rf "$DEST"
mkdir -p "$DEST"
cp -a "$TMP/." "$DEST/"
rm -rf "$TMP"
echo "Installed standalone module '$MOD_ID' into $DEST"
EOF
chmod 755 "$BIN_DIR/maestro-mod"

# Install compiled maestro-su ELF binary if provided as $1
if [ -n "${1:-}" ] && [ -f "$1" ]; then
  cp -f "$1" "$MAESTRO_SU"
  chmod 755 "$MAESTRO_SU"
  chcon u:object_r:system_file:s0 "$MAESTRO_SU" 2>/dev/null || true
  echo "Installed binary to $MAESTRO_SU"
fi

# Create reusable boot takeover hook (runs FIRST before Magisk services on reboot)
mkdir -p /data/adb/post-fs-data.d /data/adb/service.d
cat > /data/adb/post-fs-data.d/00-maestro-takeover.sh << 'EOF'
#!/system/bin/sh
# Rooting Maestro v1.3.6 — Early boot SU takeover hook
MAESTRO_HOME="/data/adb/maestro"
MAESTRO_SU="$MAESTRO_HOME/bin/maestro-su"
LOG_FILE="$MAESTRO_HOME/logs/maestrod.log"
BACKUP_DIR="$MAESTRO_HOME/backups"

[ -x "$MAESTRO_SU" ] || exit 0
mkdir -p "$MAESTRO_HOME/logs" "$MAESTRO_HOME/prompts" "$BACKUP_DIR"

# 1) Start maestrod FIRST before other root managers handle requests
if ! "$MAESTRO_SU" --status >/dev/null 2>&1; then
  if command -v setsid >/dev/null 2>&1; then
    setsid "$MAESTRO_SU" --daemon </dev/null >>"$LOG_FILE" 2>&1 &
  elif command -v nohup >/dev/null 2>&1; then
    nohup "$MAESTRO_SU" --daemon </dev/null >>"$LOG_FILE" 2>&1 &
  else
    "$MAESTRO_SU" --daemon </dev/null >>"$LOG_FILE" 2>&1 &
  fi
  echo "$!" > "$MAESTRO_HOME/maestrod.pid" 2>/dev/null || true
fi

# 2) Ensure /sbin/maestro-su and /sbin/su point to maestro-su (not Magisk)
if [ -d /sbin ]; then
  ln -sf "$MAESTRO_SU" /sbin/maestro-su 2>/dev/null || true
  if [ -e /sbin/su ] && [ ! -f "$BACKUP_DIR/sbin_su.target" ]; then
    OLD_TGT="$(readlink /sbin/su 2>/dev/null || echo 'FILE')"
    case "$OLD_TGT" in
      *maestro-su*) ;;
      *)
        echo "$OLD_TGT" > "$BACKUP_DIR/sbin_su.target"
        if [ "$OLD_TGT" = "FILE" ]; then
          cp -af /sbin/su "$BACKUP_DIR/magisk_su.orig" 2>/dev/null || true
        fi
        ;;
    esac
  fi
  # Atomic symlink swap so /sbin/su is never left deleted if ln fails
  if ln -sf "$MAESTRO_SU" /sbin/su.maestro_tmp 2>/dev/null && mv -f /sbin/su.maestro_tmp /sbin/su 2>/dev/null; then
    :
  else
    rm -f /sbin/su.maestro_tmp 2>/dev/null || true
    mount --bind "$MAESTRO_SU" /sbin/su 2>/dev/null || true
  fi
fi

# 3) Mask any remaining PATH su binaries (bind-mount fallback without deleting stock files)
for CANDIDATE in /system/xbin/su /system/bin/su /su/bin/su; do
  if [ -e "$CANDIDATE" ]; then
    VER="$("$CANDIDATE" -v 2>/dev/null || true)"
    case "$VER" in
      *maestro-su*) ;;
      *)
        mount --bind "$MAESTRO_SU" "$CANDIDATE" 2>/dev/null || true
        ;;
    esac
  fi
done
EOF
chmod 755 /data/adb/post-fs-data.d/00-maestro-takeover.sh
cp -f /data/adb/post-fs-data.d/00-maestro-takeover.sh /data/adb/service.d/00-maestro-takeover.sh
chmod 755 /data/adb/service.d/00-maestro-takeover.sh

# Create restore script so the user can cleanly roll back to Magisk's su anytime
cat > "$BIN_DIR/restore-magisk-su.sh" << 'EOF'
#!/system/bin/sh
BACKUP_DIR="/data/adb/maestro/backups"
rm -f /data/adb/post-fs-data.d/00-maestro-takeover.sh /data/adb/service.d/00-maestro-takeover.sh 2>/dev/null || true
for CANDIDATE in /sbin/su /system/xbin/su /system/bin/su /su/bin/su; do
  umount "$CANDIDATE" 2>/dev/null || true
done
if [ -f "$BACKUP_DIR/sbin_su.target" ]; then
  TGT="$(cat "$BACKUP_DIR/sbin_su.target")"
  if [ "$TGT" = "FILE" ] && [ -f "$BACKUP_DIR/magisk_su.orig" ]; then
    cp -af "$BACKUP_DIR/magisk_su.orig" /sbin/su 2>/dev/null || true
  elif [ "$TGT" != "FILE" ] && [ -n "$TGT" ]; then
    rm -f /sbin/su 2>/dev/null && ln -sf "$TGT" /sbin/su 2>/dev/null || true
  fi
elif [ -e /sbin/magisk ]; then
  rm -f /sbin/su 2>/dev/null && ln -sf /sbin/magisk /sbin/su 2>/dev/null || true
fi
if [ -f /data/adb/maestro/maestrod.pid ]; then
  OLD_PID="$(cat /data/adb/maestro/maestrod.pid 2>/dev/null || echo '')"
  if [ -n "$OLD_PID" ] && [ "$OLD_PID" != "$$" ] && [ "$OLD_PID" != "$PPID" ]; then
    kill "$OLD_PID" 2>/dev/null || true
  fi
  rm -f /data/adb/maestro/maestrod.pid 2>/dev/null || true
fi
echo "Restored previous su handler."
EOF
chmod 755 "$BIN_DIR/restore-magisk-su.sh"

# Take over RIGHT NOW
if [ -x "$MAESTRO_SU" ]; then
  # Stop any older daemon version so v1.3.6 takes over the socket cleanly
  if [ -n "${1:-}" ]; then
    if [ -f "$MAESTRO_HOME/maestrod.pid" ]; then
      OLD_PID="$(cat "$MAESTRO_HOME/maestrod.pid" 2>/dev/null || echo '')"
      if [ -n "$OLD_PID" ] && [ "$OLD_PID" != "$$" ] && [ "$OLD_PID" != "$PPID" ]; then
        kill "$OLD_PID" 2>/dev/null || true
      fi
      rm -f "$MAESTRO_HOME/maestrod.pid" 2>/dev/null || true
    fi
    sleep 1
  fi

  sh /data/adb/post-fs-data.d/00-maestro-takeover.sh
  sleep 1

  # Verify honest live takeover status
  echo "=== TAKEOVER VERIFICATION ==="
  "$MAESTRO_SU" --takeover-check 2>&1 || true
  echo "sbin_su_version=$("/sbin/su" -v 2>/dev/null || echo 'unknown')"
  if "$MAESTRO_SU" --status >/dev/null 2>&1 && "$MAESTRO_SU" --takeover-check 2>/dev/null | grep -q "takeover_active=1"; then
    echo "TAKEOVER_OK=1"
  else
    echo "TAKEOVER_OK=0"
    echo "WARNING: maestro-su was installed, but /sbin/su is not yet pointing to maestro-su or maestrod is offline."
  fi
else
  echo "TAKEOVER_OK=0"
  echo "WARNING: No compiled maestro-su ELF binary is bundled in this APK."
  echo "Only maestro-mod and takeover scripts were created."
fi

echo "=== Contents of $BIN_DIR ==="
ls -la "$BIN_DIR"
