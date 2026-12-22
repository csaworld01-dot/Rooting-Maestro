package com.example.data.repository

import android.content.Context
import android.os.Build
import android.os.Process
import com.example.data.model.MaestroSuBundleInfo
import com.example.data.model.MaestroSuPolicyEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Manages Rooting Maestro's own standalone `maestro-su` binary & `/data/adb/maestro/`
 * environment, fully separated from Magisk (`/data/adb/magisk` and `magiskd`).
 */
class MaestroSuEngine(private val context: Context) {

    companion object {
        const val MAESTRO_VERSION = "maestro-su 1.0.0-standalone"
        const val SOCKET_NAME = "maestro_su_daemon"
        const val MAESTRO_HOME = "/data/adb/maestro"
        const val MAESTRO_BIN_DIR = "$MAESTRO_HOME/bin"
        const val MAESTRO_MODULES_DIR = "$MAESTRO_HOME/modules"
        const val MAESTRO_POLICY_FILE = "$MAESTRO_HOME/policies.conf"
        const val MAESTRO_MOD_BIN = "$MAESTRO_BIN_DIR/maestro-mod"

        val MAESTRO_SU_PATHS = listOf(
            "$MAESTRO_BIN_DIR/maestro-su",
            "/debug_ramdisk/maestro-su",
            "/system/bin/maestro-su",
            "/system/xbin/maestro-su",
            "/sbin/maestro-su"
        )
    }

    suspend fun inspectBundledAssets(): MaestroSuBundleInfo = withContext(Dispatchers.IO) {
        val cBytes = readAssetBytes("maestro_su/maestro_su.c")
        val shBytes = readAssetBytes("maestro_su/install_maestro_su.sh")
        val envExists = runCatching { File(MAESTRO_HOME).exists() }.getOrDefault(false)
        val matchedAsset = findMatchingBinaryAsset()
        val deviceAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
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
            binaryAssetName = matchedAsset,
            binaryBundled = matchedAsset != null,
            binaryInstalledOnDevice = binOnDevice
        )
    }

    private fun findMatchingBinaryAsset(): String? {
        val assetFiles = runCatching { context.assets.list("maestro_su")?.toSet().orEmpty() }.getOrDefault(emptySet())
        for (abi in Build.SUPPORTED_ABIS) {
            val candidate = "maestro-su-$abi"
            if (candidate in assetFiles) return candidate
        }
        return null
    }

    suspend fun readAssetText(assetPath: String): String = withContext(Dispatchers.IO) {
        runCatching {
            context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
    }

    /**
     * Stages install_maestro_su.sh in cache and runs it via an active uid=0 shell
     * to bootstrap /data/adb/maestro/{bin,modules,logs}, policies.conf, and maestro-mod.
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
            val shellCmd = if (binArg.isNotEmpty()) {
                "sh '$escapedScript' '$binArg' '$appUid'"
            } else {
                "sh '$escapedScript' '' '$appUid'"
            }
            val proc = ProcessBuilder(listOf(suPath, "-c", shellCmd)).start()
            val outBuf = StringBuilder()
            val errBuf = StringBuilder()
            val outThread = Thread {
                runCatching { outBuf.append(proc.inputStream.bufferedReader().use { it.readText() }) }
            }.apply { start() }
            val errThread = Thread {
                runCatching { errBuf.append(proc.errorStream.bufferedReader().use { it.readText() }) }
            }.apply { start() }
            val ok = proc.waitForCompat(25L)
            if (!ok) {
                proc.destroyCompat()
                outThread.join(300)
                errThread.join(300)
                return@withContext Result.failure(IllegalStateException("Bootstrap script timed out."))
            }
            outThread.join(500)
            errThread.join(500)
            val out = outBuf.toString()
            val err = errBuf.toString()
            val combined = buildString {
                if (out.isNotBlank()) appendLine(out.trim())
                if (err.isNotBlank()) appendLine(err.trim())
            }.trim().ifBlank { "Exit ${proc.exitValue()}" }
            if (proc.exitValue() == 0) Result.success(combined)
            else Result.failure(IllegalStateException(combined))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tmpScript.delete() }
            runCatching { tmpBinary?.delete() }
        }
    }

    suspend fun loadPolicies(suPath: String): List<MaestroSuPolicyEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val proc = ProcessBuilder(listOf(suPath, "-c", "cat $MAESTRO_POLICY_FILE 2>/dev/null")).start()
            val outBuf = StringBuilder()
            val outThread = Thread {
                runCatching { outBuf.append(proc.inputStream.bufferedReader().use { it.readText() }) }
            }.apply { start() }
            val ok = proc.waitForCompat(8L)
            if (!ok) {
                proc.destroyCompat()
                outThread.join(300)
                return@withContext emptyList()
            }
            outThread.join(500)
            val text = outBuf.toString()
            text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('=') }
                .mapNotNull { line ->
                    val uid = line.substringBefore('=').trim().toIntOrNull() ?: return@mapNotNull null
                    val action = line.substringAfter('=').trim().lowercase()
                    MaestroSuPolicyEntry(uid = uid, allow = action == "allow")
                }
                .toList()
        }.getOrDefault(emptyList())
    }

    suspend fun setUidPolicy(suPath: String, uid: Int, allow: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val action = if (allow) "allow" else "deny"
        val cmd = """
            mkdir -p $MAESTRO_HOME
            touch $MAESTRO_POLICY_FILE
            grep -v '^${uid}=' $MAESTRO_POLICY_FILE > ${MAESTRO_POLICY_FILE}.tmp || true
            echo "${uid}=$action" >> ${MAESTRO_POLICY_FILE}.tmp
            mv ${MAESTRO_POLICY_FILE}.tmp $MAESTRO_POLICY_FILE
            chmod 600 $MAESTRO_POLICY_FILE
        """.trimIndent()
        runCatching {
            val proc = ProcessBuilder(listOf(suPath, "-c", cmd)).start()
            val errBuf = StringBuilder()
            val errThread = Thread {
                runCatching { errBuf.append(proc.errorStream.bufferedReader().use { it.readText() }) }
            }.apply { start() }
            val ok = proc.waitForCompat(10L)
            if (!ok) {
                proc.destroyCompat()
                errThread.join(300)
                error("Policy command timed out.")
            }
            errThread.join(500)
            val err = errBuf.toString()
            if (proc.exitValue() == 0) "Policy saved: UID $uid -> $action"
            else error(err.ifBlank { "Exit ${proc.exitValue()}" })
        }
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
