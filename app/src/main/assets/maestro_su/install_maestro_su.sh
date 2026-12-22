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

# If a compiled maestro-su ELF binary sits beside this script, install it
if [ -f "$1" ]; then
  cp "$1" "$BIN_DIR/maestro-su"
  chmod 755 "$BIN_DIR/maestro-su"
  echo "Installed binary to $BIN_DIR/maestro-su"
fi

echo "Rooting Maestro standalone environment ready at $MAESTRO_HOME"
ls -la "$MAESTRO_HOME"
