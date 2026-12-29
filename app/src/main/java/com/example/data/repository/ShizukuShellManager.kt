package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.data.model.ShizukuAccessState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Manages Shizuku binder lifecycle, permission requests, and privileged shell execution
 * on non-rooted (ADB uid=2000) and rooted (uid=0) devices.
 */
class ShizukuShellManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val SHIZUKU_DOCS_URL = "https://shizuku.rikka.app/"
        const val REQUEST_CODE_PERMISSION = 42071
        private const val MAX_OUTPUT_BYTES = 512 * 1024

        @Volatile
        private var cachedNewProcessMethod = runCatching {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
        }.getOrNull()

        internal fun runShizukuCommandSync(command: String, timeoutSec: Long = 15L): ShellExecOut {
            val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            if (!alive) {
                return ShellExecOut(-1, "", "Shizuku service is not running.")
            }
            val granted = runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            if (!granted) {
                return ShellExecOut(-1, "", "Shizuku permission has not been granted.")
            }
            return runShizukuProcess(arrayOf("/system/bin/sh", "-c", command), timeoutSec)
        }

        private fun runShizukuProcess(cmd: Array<String>, timeoutSec: Long): ShellExecOut {
            val method = cachedNewProcessMethod ?: runCatching {
                Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                ).apply {
                    isAccessible = true
                    cachedNewProcessMethod = this
                }
            }.getOrNull() ?: return ShellExecOut(
                -1,
                "",
                "Shizuku remote process API unavailable on this Shizuku version."
            )

            var process: ShizukuRemoteProcess? = null
            return try {
                process = method.invoke(null, cmd, null, null) as? ShizukuRemoteProcess
                    ?: return ShellExecOut(-1, "", "Shizuku returned a null process handle.")

                val outBuf = StringBuilder()
                val errBuf = StringBuilder()
                val tOut = Thread {
                    runCatching { outBuf.append(readBoundedText(process.inputStream)) }
                }.apply { isDaemon = true; start() }
                val tErr = Thread {
                    runCatching { errBuf.append(readBoundedText(process.errorStream)) }
                }.apply { isDaemon = true; start() }

                val finished = runCatching { process.waitForCompat(timeoutSec) }
                    .getOrElse { waitForProcessApi24(process, timeoutSec) }

                if (!finished) {
                    runCatching { process.destroy() }
                    tOut.join(300)
                    tErr.join(300)
                    return ShellExecOut(
                        exitCode = 124,
                        stdout = outBuf.toString(),
                        stderr = errBuf.toString().ifBlank { "Timed out after ${timeoutSec}s" }
                    )
                }

                tOut.join(500)
                tErr.join(500)
                ShellExecOut(
                    exitCode = runCatching { process.exitValue() }.getOrDefault(-1),
                    stdout = outBuf.toString(),
                    stderr = errBuf.toString()
                )
            } catch (t: Throwable) {
                val rootCause = t.cause ?: t
                ShellExecOut(-1, "", rootCause.message ?: "Shizuku command failed.")
            } finally {
                runCatching { process?.destroy() }
            }
        }

        private fun waitForProcessApi24(process: Process, timeoutSec: Long): Boolean {
            val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec)
            while (System.nanoTime() < deadlineNs) {
                try {
                    process.exitValue()
                    return true
                } catch (_: IllegalThreadStateException) {
                    try {
                        Thread.sleep(25L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return false
                    }
                }
            }
            return false
        }

        private fun readBoundedText(stream: InputStream): String {
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    val remaining = MAX_OUTPUT_BYTES - total
                    if (remaining <= 0) break
                    val toWrite = minOf(read, remaining)
                    out.write(buf, 0, toWrite)
                    total += toWrite
                }
                return out.toString(Charsets.UTF_8.name())
            }
        }
    }

    private var onChangeCallback: (() -> Unit)? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        onChangeCallback?.invoke()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        onChangeCallback?.invoke()
    }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == REQUEST_CODE_PERMISSION) {
            onChangeCallback?.invoke()
        }
    }

    fun registerListeners(onChanged: () -> Unit) {
        onChangeCallback = onChanged
        runCatching { Shizuku.addBinderReceivedListenerSticky(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(permissionResultListener) }
    }

    fun unregisterListeners() {
        onChangeCallback = null
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
    }

    fun inspectStatus(): ShizukuAccessState {
        val installed = isShizukuAppInstalled()
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            return ShizukuAccessState(
                installed = installed,
                binderAlive = false,
                permissionGranted = false,
                shizukuVersion = -1,
                serverUid = -1,
                statusMessage = if (installed) {
                    "Shizuku app is installed, but its service is stopped. Start Shizuku via Wireless Debugging (Android 11+) or ADB, then tap Refresh."
                } else {
                    "Shizuku is not installed. Install Shizuku to run ADB-privileged commands and browse protected folders without root."
                },
                lastCheckedMs = System.currentTimeMillis()
            )
        }

        val preV11 = runCatching { Shizuku.isPreV11() }.getOrDefault(false)
        val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
        val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
        val granted = !preV11 && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        val message = when {
            preV11 -> "Shizuku version is too old (< v11). Update Shizuku from GitHub or Play Store."
            !granted -> "Shizuku v$version is active (uid=$uid). Tap \"Grant Shizuku\" to authorize Rooting Maestro."
            uid == 0 -> "Shizuku v$version granted with ROOT privileges (uid=0). Full shell and File Manager access ready."
            else -> "Shizuku v$version granted (ADB shell uid=$uid). Non-rooted shell and File Manager access ready."
        }

        return ShizukuAccessState(
            installed = installed || binderAlive,
            binderAlive = true,
            permissionGranted = granted,
            shizukuVersion = version,
            serverUid = uid,
            statusMessage = message,
            lastCheckedMs = System.currentTimeMillis()
        )
    }

    fun requestPermission(): Result<String> {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            return Result.failure(IllegalStateException("Shizuku service is not running. Start it first."))
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(false)) {
            return Result.failure(IllegalStateException("Shizuku v11 or newer is required."))
        }
        val alreadyGranted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (alreadyGranted) {
            return Result.success("Shizuku permission is already granted.")
        }
        return runCatching {
            Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
            "Requested Shizuku permission…"
        }
    }

    fun openShizukuOrWebsite(): Boolean {
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        }.getOrNull()
        if (launchIntent != null) {
            return runCatching {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }
        return runCatching {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOCS_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)
    }

    internal suspend fun execute(command: String, timeoutSec: Long = 15L): ShellExecOut =
        withContext(Dispatchers.IO) {
            runShizukuCommandSync(command, timeoutSec)
        }

    private fun isShizukuAppInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }
}
