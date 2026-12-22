#!/system/bin/sh
# Standalone Rooting Maestro Environment Bootstrap Script
# Creates /data/adb/maestro/{bin,modules,logs} and policies.conf
# independent from /data/adb/magisk and /data/adb/modules.

set -e

MAESTRO_HOME="/data/adb/maestro"
BIN_DIR="$MAESTRO_HOME/bin"
MOD_DIR="$MAESTRO_HOME/modules"
LOG_DIR="$MAESTRO_HOME/logs"
POLICY_FILE="$MAESTRO_HOME/policies.conf"

if [ "$(id -u)" != "0" ]; then
  echo "ERROR: Run install_maestro_su.sh as uid=0 (root shell or recovery)."
  exit 1
fi

mkdir -p "$BIN_DIR" "$MOD_DIR" "$LOG_DIR"
chmod 700 "$MAESTRO_HOME" "$LOG_DIR"
chmod 755 "$BIN_DIR" "$MOD_DIR"

if [ ! -f "$POLICY_FILE" ]; then
  cat > "$POLICY_FILE" << 'EOF'
# Rooting Maestro standalone superuser policy file
# Format: <linux_uid>=allow|deny
0=allow
EOF
  chmod 600 "$POLICY_FILE"
fi

APP_UID="${2:-}"
if [ -n "$APP_UID" ] && ! grep -q "^${APP_UID}=" "$POLICY_FILE" 2>/dev/null; then
  echo "${APP_UID}=allow" >> "$POLICY_FILE"
  chmod 600 "$POLICY_FILE"
  echo "Authorized Rooting Maestro UID $APP_UID in $POLICY_FILE"
fi

# Create independent module installer helper (maestro-mod)
cat > "$BIN_DIR/maestro-mod" << 'EOF'
#!/system/bin/sh
# Minimal standalone module zip extractor for /data/adb/maestro/modules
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
  cp -f "$1" "$BIN_DIR/maestro-su"
  chmod 755 "$BIN_DIR/maestro-su"
  chcon u:object_r:system_file:s0 "$BIN_DIR/maestro-su" 2>/dev/null || true
  echo "Installed binary to $BIN_DIR/maestro-su"
fi

if [ -x "$BIN_DIR/maestro-su" ]; then
  # Symlink into /sbin only if /sbin is writable (e.g. Magisk tmpfs on Android 7.x).
  # Note: /sbin is ephemeral tmpfs and resets on reboot unless patched into boot.img ramdisk.
  if [ -d /sbin ] && ln -sf "$BIN_DIR/maestro-su" /sbin/maestro-su 2>/dev/null; then
    echo "Linked /sbin/maestro-su -> $BIN_DIR/maestro-su (until reboot; patch ramdisk for persistence)"
  else
    echo "NOTE: /sbin is read-only or unavailable. maestro-su remains at $BIN_DIR/maestro-su."
  fi

  # Start maestrod daemon detached if not already online
  if "$BIN_DIR/maestro-su" --status >/dev/null 2>&1; then
    echo "maestrod is already online (@maestro_su_daemon)."
  else
    if command -v setsid >/dev/null 2>&1; then
      setsid "$BIN_DIR/maestro-su" --daemon </dev/null >>"$LOG_DIR/maestrod.log" 2>&1 &
    elif command -v nohup >/dev/null 2>&1; then
      nohup "$BIN_DIR/maestro-su" --daemon </dev/null >>"$LOG_DIR/maestrod.log" 2>&1 &
    else
      "$BIN_DIR/maestro-su" --daemon </dev/null >>"$LOG_DIR/maestrod.log" 2>&1 &
    fi
    sleep 1
    if "$BIN_DIR/maestro-su" --status >/dev/null 2>&1; then
      echo "maestrod STARTED and online (@maestro_su_daemon)."
    else
      echo "WARNING: maestrod failed to stay online. Check $LOG_DIR/maestrod.log"
      tail -n 10 "$LOG_DIR/maestrod.log" 2>/dev/null || true
    fi
  fi
else
  echo "WARNING: No compiled maestro-su ELF binary is bundled in this APK."
  echo "Only the maestro-mod shell helper was created in $BIN_DIR."
  echo "Rebuild the APK via GitHub Actions CI (which embeds maestro-su-arm64-v8a / maestro-su-armeabi-v7a) or run build_ndk.sh and pass the binary to this script."
fi

echo "=== Contents of $BIN_DIR ==="
ls -la "$BIN_DIR"

