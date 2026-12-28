package com.example.data.repository

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Build
import android.os.Process
import com.example.data.model.MaestroSuBundleInfo
import com.example.data.model.MaestroSuPolicyEntry
import com.example.data.model.SuPolicyDecision
import com.example.data.model.SuperuserAppPolicy
import com.example.data.model.SuperuserRequestLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Manages Rooting Maestro's standalone `maestro-su` v1.3.6 takeover binary,
 * `/data/adb/maestro/` environment, per-UID Superuser policies, request logs,
 * and direct abstract Unix socket callbacks for the live Allow/Deny prompt.
 */
class MaestroSuEngine(private val context: Context) {

    companion object {
        const val MAESTRO_VERSION = "maestro-su 1.3.6-takeover"
        const val SOCKET_NAME = "maestro_su_daemon"
        const val MAESTRO_HOME = "/data/adb/maestro"
        const val MAESTRO_BIN_DIR = "$MAESTRO_HOME/bin"
        const val MAESTRO_MODULES_DIR = "$MAESTRO_HOME/modules"
        const val MAESTRO_POLICY_FILE = "$MAESTRO_HOME/policies.conf"
        const val MAESTRO_LOG_FILE = "$MAESTRO_HOME/requests.log"
        const val MAESTRO_MOD_BIN = "$MAESTRO_BIN_DIR/maestro-mod"
        const val MAESTRO_SU_BIN = "$MAESTRO_BIN_DIR/maestro-su"
        const val RESTORE_MAGISK_SCRIPT = "$MAESTRO_BIN_DIR/restore-magisk-su.sh"

        val MAESTRO_SU_PATHS = listOf(
            MAESTRO_SU_BIN,
            "/sbin/maestro-su",
            "/debug_ramdisk/maestro-su",
            "/system/bin/maestro-su",
            "/system/xbin/maestro-su"
        )

        private const val MSG_STDOUT = 1
        private const val MSG_STDERR = 2
        private const val MSG_EXIT = 3

        /**
         * Sends a prompt command preview query directly to `maestrod` over the
         * abstract Unix domain socket `\0maestro_su_daemon`.
         */
        fun fetchPromptCommandOverSocket(reqId: String, token: String): String {
            val payload = "__MAESTRO_REQINFO__ $reqId $token"
            return sendControlMessage(payload).first.trim().ifBlank { "su root command" }
        }

        /**
         * Sends the user's Allow / Deny decision and Remember Forever flag back
         * to `maestrod` so the requesting app receives the decision immediately
         * without ever reaching Magisk.
         */
        fun sendPromptDecisionOverSocket(
            reqId: String,
            allow: Boolean,
            rememberForever: Boolean,
            token: String
        ): Pair<Boolean, String> {
            val action = if (allow) "allow" else "deny"
            val rem = if (rememberForever) 1 else 0
            val payload = "__MAESTRO_DECIDE__ $reqId $action $rem $token"
            val (out, code) = sendControlMessage(payload)
            return (code == 0) to out.trim()
        }

        private fun sendControlMessage(message: String): Pair<String, Int> {
            return runCatching {
                LocalSocket().use { sock ->
                    sock.connect(LocalSocketAddress(SOCKET_NAME, LocalSocketAddress.Namespace.ABSTRACT))
                    sock.soTimeout = 5000
                    val bytes = message.toByteArray(Charsets.UTF_8)
                    val out: OutputStream = sock.outputStream
                    val lenHdr = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder()).putInt(bytes.size).array()
                    out.write(lenHdr)
                    out.write(bytes)
                    out.flush()

                    val inp: InputStream = sock.inputStream
                    val stdout = ByteArrayOutputStream()
                    val hdrBuf = ByteArray(8)
                    var exitCode = 1
                    while (true) {
                        if (!readFully(inp, hdrBuf, 8)) break
                        val bb = ByteBuffer.wrap(hdrBuf).order(ByteOrder.nativeOrder())
                        val msgType = bb.int
                        val msgLen = bb.int
                        if (msgLen < 0 || msgLen > 65536) break
                        if (msgType == MSG_EXIT && msgLen == 4) {
                            val codeBuf = ByteArray(4)
                            if (readFully(inp, codeBuf, 4)) {
                                exitCode = ByteBuffer.wrap(codeBuf).order(ByteOrder.nativeOrder()).int
                            }
                            break
                        } else if (msgType == MSG_STDOUT || msgType == MSG_STDERR) {
                            val body = ByteArray(msgLen)
                            if (!readFully(inp, body, msgLen)) break
                            if (msgType == MSG_STDOUT) stdout.write(body)
                        } else {
                            break
                        }
                    }
                    stdout.toString(Charsets.UTF_8.name()) to exitCode
                }
            }.getOrElse { err ->
                (err.message ?: "Socket error") to -1
            }
        }

        private fun readFully(inp: InputStream, buf: ByteArray, len: Int): Boolean {
            var offset = 0
            while (offset < len) {
                val r = inp.read(buf, offset, len - offset)
                if (r <= 0) return false
                offset += r
            }
            return true
        }
    }

    suspend fun inspectBundledAssets(): MaestroSuBundleInfo = withContext(Dispatchers.IO) {
        val cBytes = readAssetBytes("maestro_su/maestro_su.c")
        val shBytes = readAssetBytes("maestro_su/install_maestro_su.sh")
        val envExists = runCatching { File(MAESTRO_HOME).exists() }.getOrDefault(false)
        val preferredAbis = MaestroSuAbiSelector.normalizePreferredAbis(Build.SUPPORTED_ABIS.toList())
        val matched = findMatchingBinaryAsset(preferredAbis)
        val deviceAbi = preferredAbis.firstOrNull().orEmpty().ifBlank { "unknown" }
        val binOnDevice = MAESTRO_SU_PATHS.any { p -> runCatching { File(p).exists() }.getOrDefault(false) }
        MaestroSuBundleInfo(
            version = MAESTRO_VERSION,
            socketName = SOCKET_NAME,
            homeDir = MAESTRO_HOME,
            sourceBytes = cBytes.size.toLong(),
            sourceSha256 = sha256(cBytes),
            installScriptSha256 = sha256(shBytes),
            environmentBootstrapped = envExists,
            deviceAbi = deviceAbi,
            binaryAssetName = matched,
            binaryBundled = matched != null,
            binaryInstalledOnDevice = binOnDevice
        )
    }

    private fun findMatchingBinaryAsset(
        preferredAbis: List<String> = Build.SUPPORTED_ABIS.toList()
    ): String? {
        val assetFiles = runCatching { context.assets.list("maestro_su")?.toSet().orEmpty() }.getOrDefault(emptySet())
        return MaestroSuAbiSelector.selectBinaryForAbis(assetFiles, preferredAbis)?.second
    }

    suspend fun readAssetText(assetPath: String): String = withContext(Dispatchers.IO) {
        runCatching {
            context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
    }

    /**
     * Stages install_maestro_su.sh + ABI-matched maestro-su binary (if bundled),
     * authorizes Rooting Maestro's own UID, replaces /sbin/su, installs early boot hooks,
     * and starts maestrod so Maestro takes over root prompts from Magisk.
     */
    suspend fun bootstrapEnvironment(suPath: String): Result<String> = withContext(Dispatchers.IO) {
        val scriptText = readAssetText("maestro_su/install_maestro_su.sh")
        if (scriptText.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Bundled install_maestro_su.sh missing."))
        }
        val tmpScript = File(context.cacheDir, "install_maestro_su.sh")
        val matchedAsset = findMatchingBinaryAsset()
        val tmpBinary = if (matchedAsset != null) File(context.cacheDir, matchedAsset) else null
        return@withContext try {
            tmpScript.writeText(scriptText, Charsets.UTF_8)
            tmpScript.setReadable(true, false)
            if (matchedAsset != null && tmpBinary != null) {
                context.assets.open("maestro_su/$matchedAsset").use { input ->
                    tmpBinary.outputStream().use { output -> input.copyTo(output) }
                }
                tmpBinary.setReadable(true, false)
            }
            val escapedScript = tmpScript.absolutePath.replace("'", "'\\''")
            val binArg = tmpBinary?.absolutePath?.replace("'", "'\\''").orEmpty()
            val appUid = Process.myUid()
            val fallbackToken = java.util.UUID.randomUUID().toString().replace("-", "")
            val shellCmd = "sh '$escapedScript' '$binArg' '$appUid' '$fallbackToken'"
            execRootText(suPath, shellCmd, 35L)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tmpScript.delete() }
            runCatching { tmpBinary?.delete() }
        }
    }

    suspend fun restoreMagiskSu(suPath: String): Result<String> = withContext(Dispatchers.IO) {
        val cmd = """
            if [ -x $RESTORE_MAGISK_SCRIPT ]; then
              sh $RESTORE_MAGISK_SCRIPT
            else
              echo "Restore script not found at $RESTORE_MAGISK_SCRIPT."
              exit 1
            fi
        """.trimIndent()
        execRootText(suPath, cmd, 20L)
    }

    suspend fun loadSuperuserPolicies(suPath: String): List<SuperuserAppPolicy> = withContext(Dispatchers.IO) {
        val raw = execRootText(suPath, "cat $MAESTRO_POLICY_FILE 2>/dev/null || true", 8L).getOrDefault("")
        val parsed = linkedMapOf<Int, SuperuserAppPolicy>()
        val myUid = Process.myUid()
        val myPackage = context.packageName
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('=') }
            .forEach { line ->
                val uid = line.substringBefore('=').trim().toIntOrNull() ?: return@forEach
                if (uid == 0 || uid == myUid) return@forEach
                val value = line.substringAfter('=').trim()
                val parts = value.split('|')
                val decision = SuPolicyDecision.fromId(parts.getOrNull(0))
                val remember = when {
                    parts.size >= 2 -> parts[1].trim() == "1"
                    decision == SuPolicyDecision.ASK -> false
                    else -> true
                }
                val ts = parts.getOrNull(2)?.trim()?.toLongOrNull() ?: 0L
                val storedLabel = parts.getOrNull(3)?.trim().orEmpty()
                val (pkg, label) = resolveAppIdentity(uid, storedLabel)
                if (pkg == myPackage) return@forEach
                parsed[uid] = SuperuserAppPolicy(
                    uid = uid,
                    packageName = pkg,
                    appName = label,
                    decision = decision,
                    rememberForever = remember,
                    lastUpdatedMs = ts
                )
            }
        parsed.values.sortedBy { it.appName.lowercase() }
    }

    suspend fun loadRequestLogs(suPath: String): List<SuperuserRequestLog> = withContext(Dispatchers.IO) {
        val raw = execRootText(suPath, "tail -n 150 $MAESTRO_LOG_FILE 2>/dev/null || true", 8L).getOrDefault("")
        val result = mutableListOf<SuperuserRequestLog>()
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains('|') }
            .forEachIndexed { idx, line ->
                val parts = line.split('|', limit = 4)
                if (parts.size < 3) return@forEachIndexed
                val ts = parts[0].trim().toLongOrNull() ?: 0L
                val uid = parts[1].trim().toIntOrNull() ?: return@forEachIndexed
                val granted = parts[2].trim().equals("GRANTED", ignoreCase = true)
                val cmd = parts.getOrNull(3)?.trim().orEmpty().ifBlank { "su" }
                val (pkg, label) = resolveAppIdentity(uid, "")
                result.add(
                    SuperuserRequestLog(
                        id = "${ts}_${uid}_$idx",
                        timestampMs = ts,
                        uid = uid,
                        packageName = pkg,
                        appName = label,
                        granted = granted,
                        commandPreview = cmd
                    )
                )
            }
        result.asReversed()
    }

    suspend fun saveSuperuserPolicy(
        suPath: String,
        uid: Int,
        decision: SuPolicyDecision,
        rememberForever: Boolean,
        appLabel: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (uid == 0 || uid == Process.myUid()) {
            return@withContext Result.failure(
                IllegalArgumentException("Rooting Maestro keeps its own manager access automatically.")
            )
        }
        val safeLabel = appLabel.replace(Regex("[^A-Za-z0-9 ._()-]"), "").take(48)
        val remFlag = if (decision == SuPolicyDecision.ASK) 0 else if (rememberForever) 1 else 0
        val effectiveDecision = if (remFlag == 0) "ask" else decision.id
        val ts = System.currentTimeMillis()
        val entry = "${uid}=${effectiveDecision}|${remFlag}|${ts}|${safeLabel}"
        val lockFile = "$MAESTRO_HOME/.policies.lock"
        val cmd = """
            mkdir -p $MAESTRO_HOME
            touch $MAESTRO_POLICY_FILE
            UPDATE_POLICY() {
              TMP="${MAESTRO_POLICY_FILE}.tmp.${'$'}${'$'}"
              grep -v '^${uid}=' $MAESTRO_POLICY_FILE > "${'$'}TMP" || true
              echo "$entry" >> "${'$'}TMP"
              mv "${'$'}TMP" $MAESTRO_POLICY_FILE
              chmod 600 $MAESTRO_POLICY_FILE
            }
            if command -v flock >/dev/null 2>&1; then
              (
                flock -x 9 || exit 1
                UPDATE_POLICY
              ) 9>"$lockFile"
            else
              UPDATE_POLICY
            fi
        """.trimIndent()
        execRootText(suPath, cmd, 10L).map {
            "Saved UID $uid -> ${if (remFlag == 0) "Ask Every Time" else decision.label}"
        }
    }

    suspend fun clearRequestLogs(suPath: String): Result<String> = withContext(Dispatchers.IO) {
        execRootText(suPath, ": > $MAESTRO_LOG_FILE && chmod 600 $MAESTRO_LOG_FILE", 8L).map {
            "Cleared Superuser request log."
        }
    }

    suspend fun loadPolicies(suPath: String): List<MaestroSuPolicyEntry> = withContext(Dispatchers.IO) {
        loadSuperuserPolicies(suPath).map {
            MaestroSuPolicyEntry(uid = it.uid, allow = it.decision == SuPolicyDecision.ALLOW && it.rememberForever)
        }
    }

    suspend fun setUidPolicy(suPath: String, uid: Int, allow: Boolean): Result<String> =
        saveSuperuserPolicy(
            suPath = suPath,
            uid = uid,
            decision = if (allow) SuPolicyDecision.ALLOW else SuPolicyDecision.DENY,
            rememberForever = true
        )

    fun resolveAppIdentity(uid: Int, fallbackLabel: String = ""): Pair<String, String> {
        if (uid == 0) return "root" to "System Root (UID 0)"
        if (uid == 2000) return "com.android.shell" to "ADB Shell (UID 2000)"
        return runCatching {
            val pm = context.packageManager
            val pkgs = pm.getPackagesForUid(uid)
            val pkg = pkgs?.firstOrNull().orEmpty()
            if (pkg.isNotBlank()) {
                @Suppress("DEPRECATION")
                val info = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(info).toString().ifBlank { pkg }
                pkg to label
            } else {
                "uid:$uid" to fallbackLabel.ifBlank { "App UID $uid" }
            }
        }.getOrElse {
            "uid:$uid" to fallbackLabel.ifBlank { "App UID $uid" }
        }
    }

    private fun execRootText(suPath: String, cmd: String, timeoutSec: Long): Result<String> = runCatching {
        val proc = ProcessBuilder(listOf(suPath, "-c", cmd)).start()
        val outBuf = StringBuilder()
        val errBuf = StringBuilder()
        val outThread = Thread {
            runCatching { outBuf.append(proc.inputStream.bufferedReader().use { it.readText() }) }
        }.apply { start() }
        val errThread = Thread {
            runCatching { errBuf.append(proc.errorStream.bufferedReader().use { it.readText() }) }
        }.apply { start() }
        val ok = proc.waitForCompat(timeoutSec)
        if (!ok) {
            proc.destroyCompat()
            outThread.join(300)
            errThread.join(300)
            error("Command timed out after ${timeoutSec}s.")
        }
        outThread.join(500)
        errThread.join(500)
        val combined = buildString {
            if (outBuf.isNotBlank()) appendLine(outBuf.toString().trim())
            if (errBuf.isNotBlank()) appendLine(errBuf.toString().trim())
        }.trim().ifBlank { "Exit ${proc.exitValue()}" }
        if (proc.exitValue() == 0) combined else error(combined)
    }

    private fun readAssetBytes(path: String): ByteArray = runCatching {
        context.assets.open(path).use { it.readBytes() }
    }.getOrDefault(ByteArray(0))

    private fun sha256(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "unavailable"
        return MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }
}
