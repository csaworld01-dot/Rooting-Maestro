package com.example.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

enum class BootloopStage(val label: String, val shortTag: String) {
    HEALTHY("Healthy (No action)", "OK"),
    DISABLE_MODULES("Stage 1: Disable all modules", "STG-1"),
    DISABLE_MODIFICATIONS("Stage 2: Disable all modifications", "STG-2"),
    REBOOT_FASTBOOT("Stage 3: Auto-reboot to FASTBOOT", "FASTBT")
}

data class BootloopStopperConfig(
    val disableModulesAfter: Int = 4,
    val disableModsAfter: Int = 8,
    val fastbootAfter: Int = 12,
    val healthyBootSettleSec: Int = 30
) {
    fun normalized(): BootloopStopperConfig {
        val s1 = disableModulesAfter.coerceIn(1, 20)
        val s2 = disableModsAfter.coerceIn(s1 + 1, 40)
        val s3 = fastbootAfter.coerceIn(s2 + 1, 60)
        val settle = healthyBootSettleSec.coerceIn(10, 180)
        return copy(
            disableModulesAfter = s1,
            disableModsAfter = s2,
            fastbootAfter = s3,
            healthyBootSettleSec = settle
        )
    }
}

data class BootloopStopperStatus(
    val installed: Boolean = false,
    val resetHookInstalled: Boolean = false,
    val currentCount: Int = 0,
    val modsDisabledFlag: Boolean = false,
    val lastLogLine: String = "",
    val diagnostic: String = "Not checked yet"
)

/**
 * Life Saver Feature 7: 3-Stage Custom Bootloop Stopper.
 *
 * Escalation defaults (configurable):
 * - 4 consecutive failed boots  -> Disable all modules (/data/adb/modules & /data/adb/maestro/modules)
 * - 8 consecutive failed boots  -> Disable all modifications (disable post-fs-data.d/service.d hooks except stopper, remove module execution, write mods_disabled flag)
 * - 12 consecutive failed boots -> Automatically reboot into FASTBOOT (bootloader) mode
 *
 * A companion service.d reset hook waits until `sys.boot_completed=1` and a settle window passes,
 * then resets the counter back to 0 so normal reboots never trigger escalation.
 */
object BootloopStopperManager {

    const val STOPPER_HOME = "/data/adb/maestro/bootloop_stopper"
    const val COUNTER_FILE = "$STOPPER_HOME/count"
    const val LOG_FILE = "$STOPPER_HOME/stopper.log"
    const val MODS_DISABLED_FLAG = "$STOPPER_HOME/mods_disabled"
    const val POST_FS_HOOK_PATH = "/data/adb/post-fs-data.d/05-maestro-bootloop-stopper.sh"
    const val SERVICE_RESET_PATH = "/data/adb/service.d/05-maestro-bootloop-reset.sh"

    fun evaluateStage(failedBootCount: Int, config: BootloopStopperConfig): BootloopStage {
        val cfg = config.normalized()
        return when {
            failedBootCount >= cfg.fastbootAfter -> BootloopStage.REBOOT_FASTBOOT
            failedBootCount >= cfg.disableModsAfter -> BootloopStage.DISABLE_MODIFICATIONS
            failedBootCount >= cfg.disableModulesAfter -> BootloopStage.DISABLE_MODULES
            else -> BootloopStage.HEALTHY
        }
    }

    fun generatePostFsDataScript(config: BootloopStopperConfig = BootloopStopperConfig()): String {
        val cfg = config.normalized()
        return """
            #!/system/bin/sh
            # Rooting Maestro — 3-Stage Bootloop Stopper (post-fs-data.d)
            # Stage 1 (>=${cfg.disableModulesAfter} boots): Disable all modules
            # Stage 2 (>=${cfg.disableModsAfter} boots): Disable all modifications & boot scripts (keeps stopper)
            # Stage 3 (>=${cfg.fastbootAfter} boots): Reboot automatically into FASTBOOT mode

            STOPPER_HOME="$STOPPER_HOME"
            COUNT_FILE="$COUNTER_FILE"
            LOG_FILE="$LOG_FILE"
            MODS_FLAG="$MODS_DISABLED_FLAG"
            S1=${cfg.disableModulesAfter}
            S2=${cfg.disableModsAfter}
            S3=${cfg.fastbootAfter}

            mkdir -p "${'$'}STOPPER_HOME" 2>/dev/null || true
            chmod 700 "${'$'}STOPPER_HOME" 2>/dev/null || true

            log_msg() {
              echo "[${'$'}(date '+%Y-%m-%d %H:%M:%S' 2>/dev/null || echo boot)] ${'$'}1" >> "${'$'}LOG_FILE" 2>/dev/null || true
            }

            disable_all_modules() {
              for root in /data/adb/modules /data/adb/maestro/modules; do
                [ -d "${'$'}root" ] || continue
                for m in "${'$'}root"/*; do
                  [ -d "${'$'}m" ] || continue
                  touch "${'$'}m/disable" 2>/dev/null || true
                done
              done
            }

            disable_all_modifications() {
              disable_all_modules
              touch "${'$'}MODS_FLAG" 2>/dev/null || true
              # Disable other post-fs-data.d & service.d scripts (never disable the stopper itself)
              for dir in /data/adb/post-fs-data.d /data/adb/service.d; do
                [ -d "${'$'}dir" ] || continue
                for s in "${'$'}dir"/*.sh; do
                  [ -f "${'$'}s" ] || continue
                  case "${'$'}s" in
                    *05-maestro-bootloop-stopper.sh|*05-maestro-bootloop-reset.sh) continue ;;
                  esac
                  chmod 644 "${'$'}s" 2>/dev/null || true
                  mv -f "${'$'}s" "${'$'}s.disabled" 2>/dev/null || true
                done
              done
              # Neutralize Magisk / KSU / APatch startup flags if present
              if command -v magisk >/dev/null 2>&1; then
                magisk --sqlite "UPDATE settings SET value=0 WHERE key='zygisk';" 2>/dev/null || true
              fi
            }

            COUNT=0
            if [ -f "${'$'}COUNT_FILE" ]; then
              RAW="${'$'}(tr -cd '0-9' < "${'$'}COUNT_FILE" 2>/dev/null)"
              [ -n "${'$'}RAW" ] && COUNT="${'$'}RAW"
            fi
            COUNT=${'$'}((COUNT + 1))
            echo "${'$'}COUNT" > "${'$'}COUNT_FILE"
            sync 2>/dev/null || true

            log_msg "Boot attempt #${'$'}COUNT (thresholds: S1=${'$'}S1 S2=${'$'}S2 S3=${'$'}S3)"

            if [ "${'$'}COUNT" -ge "${'$'}S3" ]; then
              log_msg "STAGE 3 TRIGGERED: Bootloop #${'$'}COUNT >= ${'$'}S3 -> Rebooting to FASTBOOT"
              disable_all_modifications
              sync 2>/dev/null || true
              svc power reboot bootloader 2>/dev/null || setprop sys.powerctl reboot,bootloader 2>/dev/null || /system/bin/reboot bootloader 2>/dev/null || reboot bootloader
              exit 0
            elif [ "${'$'}COUNT" -ge "${'$'}S2" ]; then
              log_msg "STAGE 2 TRIGGERED: Bootloop #${'$'}COUNT >= ${'$'}S2 -> Disabling ALL modifications"
              disable_all_modifications
              sync 2>/dev/null || true
            elif [ "${'$'}COUNT" -ge "${'$'}S1" ]; then
              log_msg "STAGE 1 TRIGGERED: Bootloop #${'$'}COUNT >= ${'$'}S1 -> Disabling ALL modules"
              disable_all_modules
              sync 2>/dev/null || true
            fi
            exit 0
        """.trimIndent()
    }

    fun generateBootResetScript(config: BootloopStopperConfig = BootloopStopperConfig()): String {
        val cfg = config.normalized()
        return """
            #!/system/bin/sh
            # Rooting Maestro — Bootloop Stopper Healthy-Boot Reset Hook (service.d)
            COUNT_FILE="$COUNTER_FILE"
            LOG_FILE="$LOG_FILE"
            SETTLE_SEC=${cfg.healthyBootSettleSec}

            (
              i=0
              while [ "${'$'}(getprop sys.boot_completed 2>/dev/null)" != "1" ] && [ "${'$'}i" -lt 180 ]; do
                sleep 2
                i=${'$'}((i + 2))
              done
              sleep "${'$'}SETTLE_SEC"
              if [ "${'$'}(getprop sys.boot_completed 2>/dev/null)" = "1" ]; then
                mkdir -p "$STOPPER_HOME" 2>/dev/null || true
                echo "0" > "${'$'}COUNT_FILE"
                sync 2>/dev/null || true
                echo "[${'$'}(date '+%Y-%m-%d %H:%M:%S' 2>/dev/null || echo ok)] Healthy boot confirmed — counter reset to 0" >> "${'$'}LOG_FILE" 2>/dev/null || true
              fi
            ) &
            exit 0
        """.trimIndent()
    }

    fun generateAdbInstallCommand(): String =
        "adb shell su -c \"mkdir -p $STOPPER_HOME /data/adb/post-fs-data.d /data/adb/service.d && chmod 755 $POST_FS_HOOK_PATH $SERVICE_RESET_PATH && echo 0 > $COUNTER_FILE\""

    suspend fun installHooks(suPath: String, config: BootloopStopperConfig): Result<String> =
        withContext(Dispatchers.IO) {
            val postFs = generatePostFsDataScript(config)
            val resetSh = generateBootResetScript(config)
            val script = """
                set -e
                mkdir -p '$STOPPER_HOME' /data/adb/post-fs-data.d /data/adb/service.d
                chmod 700 '$STOPPER_HOME'
                cat > '$POST_FS_HOOK_PATH' << 'MAESTRO_EOF_POSTFS'
                $postFs
                MAESTRO_EOF_POSTFS
                cat > '$SERVICE_RESET_PATH' << 'MAESTRO_EOF_RESET'
                $resetSh
                MAESTRO_EOF_RESET
                chmod 755 '$POST_FS_HOOK_PATH' '$SERVICE_RESET_PATH'
                echo "0" > '$COUNTER_FILE'
                rm -f '$MODS_DISABLED_FLAG'
                sync 2>/dev/null || true
                echo "Installed 3-stage Bootloop Stopper (${config.normalized().disableModulesAfter}/${config.normalized().disableModsAfter}/${config.normalized().fastbootAfter}) & reset hook."
            """.trimIndent()
            execSu(suPath, script)
        }

    suspend fun inspectStatus(suPath: String): Result<BootloopStopperStatus> =
        withContext(Dispatchers.IO) {
            val script = """
                [ -x '$POST_FS_HOOK_PATH' ] && echo "installed=1" || echo "installed=0"
                [ -x '$SERVICE_RESET_PATH' ] && echo "reset=1" || echo "reset=0"
                [ -f '$MODS_DISABLED_FLAG' ] && echo "mods_disabled=1" || echo "mods_disabled=0"
                if [ -f '$COUNTER_FILE' ]; then
                  echo "count=${'$'}(tr -cd '0-9' < '$COUNTER_FILE' 2>/dev/null)"
                else
                  echo "count=0"
                fi
                if [ -f '$LOG_FILE' ]; then
                  echo "last=${'$'}(tail -n 1 '$LOG_FILE' 2>/dev/null)"
                else
                  echo "last="
                fi
            """.trimIndent()
            execSu(suPath, script).map { out ->
                val map = out.lineSequence().mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
                }.toMap()
                val installed = map["installed"] == "1"
                val resetOk = map["reset"] == "1"
                val count = map["count"]?.toIntOrNull() ?: 0
                val modsOff = map["mods_disabled"] == "1"
                val last = map["last"].orEmpty()
                val diag = when {
                    installed && resetOk -> "ACTIVE: Counter=$count (healthy reset hook installed)"
                    installed -> "PARTIAL: Stopper installed, reset hook missing"
                    else -> "NOT INSTALLED: Tap Install Hooks to enable bootloop protection"
                }
                BootloopStopperStatus(
                    installed = installed,
                    resetHookInstalled = resetOk,
                    currentCount = count,
                    modsDisabledFlag = modsOff,
                    lastLogLine = last,
                    diagnostic = diag
                )
            }
        }

    suspend fun resetCounter(suPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            execSu(
                suPath,
                "mkdir -p '$STOPPER_HOME' && echo '0' > '$COUNTER_FILE' && rm -f '$MODS_DISABLED_FLAG' && sync && echo 'Bootloop counter reset to 0.'"
            )
        }

    suspend fun uninstallHooks(suPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            execSu(
                suPath,
                "rm -f '$POST_FS_HOOK_PATH' '$SERVICE_RESET_PATH' '$MODS_DISABLED_FLAG' && echo '0' > '$COUNTER_FILE' 2>/dev/null || true && echo 'Bootloop Stopper hooks removed.'"
            )
        }

    private fun execSu(suPath: String, command: String): Result<String> = runCatching {
        val process = ProcessBuilder(listOf(suPath, "-c", command)).start()
        val outBuf = StringBuilder()
        val errBuf = StringBuilder()
        val tOut = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.inputStream)).use { outBuf.append(it.readText()) }
            }
        }
        val tErr = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.errorStream)).use { errBuf.append(it.readText()) }
            }
        }
        tOut.start(); tErr.start()
        val finished = process.waitForCompat(20L)
        if (!finished) {
            process.destroyCompat()
            tOut.join(400); tErr.join(400)
            error("Root command timed out.")
        }
        tOut.join(400); tErr.join(400)
        val combined = listOf(outBuf.toString().trim(), errBuf.toString().trim())
            .filter { it.isNotEmpty() }.joinToString("\n")
        if (process.exitValue() == 0) combined.ifBlank { "Done." }
        else error(combined.ifBlank { "Exit ${process.exitValue()}" })
    }
}
