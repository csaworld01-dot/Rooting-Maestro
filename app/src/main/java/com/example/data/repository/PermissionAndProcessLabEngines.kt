package com.example.data.repository

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.example.data.model.AppPermissionSnapshot
import com.example.data.model.ObservedProcessEntry
import com.example.data.model.PermissionBaselineSnapshot
import com.example.data.model.PermissionChangeItem
import com.example.data.model.PermissionChangeKind
import com.example.data.model.PermissionMonitorReport
import com.example.data.model.ProcessObserverReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Secret Lab 5: Permission Change Monitor.
 * Captures and diffs runtime/granted permissions for installed apps. Never modifies permissions.
 */
object PermissionChangeMonitorEngine {

    private const val BASELINE_FILE = "lab_permission_baseline.json"

    suspend fun captureCurrentSnapshot(context: Context): PermissionBaselineSnapshot =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val packages = runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
                }
            }.getOrDefault(emptyList())

            val apps = linkedMapOf<String, AppPermissionSnapshot>()
            packages.forEach { pkg ->
                val appInfo = pkg.applicationInfo ?: return@forEach
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (isSystem) return@forEach
                val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg.packageName)
                val req = pkg.requestedPermissions.orEmpty()
                val flags = pkg.requestedPermissionsFlags ?: IntArray(0)
                val granted = sortedSetOf<String>()
                for (i in req.indices) {
                    val isGranted = i < flags.size &&
                        (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                    if (isGranted) granted += req[i]
                }
                apps[pkg.packageName] = AppPermissionSnapshot(
                    packageName = pkg.packageName,
                    appLabel = label,
                    grantedPermissions = granted
                )
            }
            PermissionBaselineSnapshot(capturedAtMs = System.currentTimeMillis(), apps = apps)
        }

    fun diffSnapshots(
        baseline: PermissionBaselineSnapshot,
        current: PermissionBaselineSnapshot
    ): List<PermissionChangeItem> {
        val changes = mutableListOf<PermissionChangeItem>()
        val now = current.capturedAtMs

        current.apps.forEach { (pkg, curApp) ->
            val oldApp = baseline.apps[pkg]
            if (oldApp == null) {
                changes += PermissionChangeItem(
                    packageName = pkg,
                    appLabel = curApp.appLabel,
                    permission = "${curApp.grantedPermissions.size} granted permission(s)",
                    kind = PermissionChangeKind.APP_ADDED,
                    detectedAtMs = now
                )
            } else {
                val added = curApp.grantedPermissions - oldApp.grantedPermissions
                val revoked = oldApp.grantedPermissions - curApp.grantedPermissions
                added.sorted().forEach { p ->
                    changes += PermissionChangeItem(pkg, curApp.appLabel, p, PermissionChangeKind.GRANTED, now)
                }
                revoked.sorted().forEach { p ->
                    changes += PermissionChangeItem(pkg, curApp.appLabel, p, PermissionChangeKind.REVOKED, now)
                }
            }
        }
        baseline.apps.forEach { (pkg, oldApp) ->
            if (pkg !in current.apps) {
                changes += PermissionChangeItem(
                    packageName = pkg,
                    appLabel = oldApp.appLabel,
                    permission = "${oldApp.grantedPermissions.size} prior permission(s)",
                    kind = PermissionChangeKind.APP_REMOVED,
                    detectedAtMs = now
                )
            }
        }
        return changes.sortedWith(compareBy({ it.kind.ordinal }, { it.appLabel.lowercase() }, { it.permission }))
    }

    suspend fun saveBaseline(context: Context, snapshot: PermissionBaselineSnapshot) =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, BASELINE_FILE)
                file.writeText(encodeSnapshot(snapshot), Charsets.UTF_8)
            }
        }

    suspend fun loadBaseline(context: Context): PermissionBaselineSnapshot? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, BASELINE_FILE)
                if (!file.exists()) return@runCatching null
                decodeSnapshot(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }

    fun encodeSnapshot(snapshot: PermissionBaselineSnapshot): String {
        val arr = JSONArray()
        snapshot.apps.values.forEach { app ->
            arr.put(JSONObject().apply {
                put("pkg", app.packageName)
                put("label", app.appLabel)
                put("perms", JSONArray(app.grantedPermissions.toList()))
            })
        }
        return JSONObject().apply {
            put("capturedAtMs", snapshot.capturedAtMs)
            put("apps", arr)
        }.toString()
    }

    fun decodeSnapshot(raw: String): PermissionBaselineSnapshot? = runCatching {
        val obj = JSONObject(raw)
        val ts = obj.optLong("capturedAtMs", 0L)
        val arr = obj.optJSONArray("apps") ?: return@runCatching null
        val apps = linkedMapOf<String, AppPermissionSnapshot>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val pkg = item.optString("pkg").takeIf { it.isNotBlank() } ?: continue
            val label = item.optString("label", pkg)
            val permsArr = item.optJSONArray("perms") ?: JSONArray()
            val perms = sortedSetOf<String>()
            for (j in 0 until permsArr.length()) {
                permsArr.optString(j).takeIf { it.isNotBlank() }?.let { perms += it }
            }
            apps[pkg] = AppPermissionSnapshot(pkg, label, perms)
        }
        PermissionBaselineSnapshot(ts, apps)
    }.getOrNull()

    suspend fun checkChanges(context: Context, saveIfMissing: Boolean = true): PermissionMonitorReport {
        val current = captureCurrentSnapshot(context)
        val existing = loadBaseline(context)
        if (existing == null) {
            if (saveIfMissing) saveBaseline(context, current)
            return PermissionMonitorReport(
                baselineCapturedAtMs = if (saveIfMissing) current.capturedAtMs else null,
                lastCheckedAtMs = current.capturedAtMs,
                trackedAppCount = current.apps.size,
                changes = emptyList(),
                note = "Initial baseline captured (${current.apps.size} user apps). Run Check Changes later to detect permission changes."
            )
        }
        val diff = diffSnapshots(existing, current)
        return PermissionMonitorReport(
            baselineCapturedAtMs = existing.capturedAtMs,
            lastCheckedAtMs = current.capturedAtMs,
            trackedAppCount = current.apps.size,
            changes = diff,
            note = if (diff.isEmpty()) "No permission changes detected since baseline." else "${diff.size} change(s) detected."
        )
    }
}

/**
 * Secret Lab 6: Process Observer.
 * Read-only process observer respecting Android's /proc restrictions and protecting
 * critical system processes via [GameBoosterSafeguard].
 */
object ProcessObserverEngine {

    suspend fun observe(context: Context): ProcessObserverReport = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(mi) }
        val totalMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        val availMb = (mi.availMem / (1024L * 1024L)).coerceAtLeast(0L)

        val entries = linkedMapOf<Int, ObservedProcessEntry>()

        // 1. Public ActivityManager runningAppProcesses (own app + visible depending on OS version)
        runCatching {
            am?.runningAppProcesses.orEmpty().forEach { proc ->
                val pssKb = runCatching {
                    am?.getProcessMemoryInfo(intArrayOf(proc.pid))?.firstOrNull()?.totalPss?.toLong()
                }.getOrNull()?.takeIf { it > 0L }
                val isCritical = GameBoosterSafeguard.isCriticalProcess(
                    pid = proc.pid,
                    cmdline = proc.processName,
                    currentOomScoreAdj = null
                ) || GameBoosterSafeguard.isProtectedSystemPackage(proc.processName)
                entries[proc.pid] = ObservedProcessEntry(
                    pid = proc.pid,
                    processName = proc.processName,
                    uid = proc.uid,
                    rssKb = pssKb,
                    importanceLabel = formatImportance(proc.importance),
                    isProtectedSystem = isCritical,
                    protectionReason = if (isCritical) "Protected critical Android process" else null
                )
            }
        }

        // 2. Always include current process with accurate RSS/heap
        val myPid = Process.myPid()
        if (myPid !in entries) {
            val rss = readProcVmRssKb(myPid)
            entries[myPid] = ObservedProcessEntry(
                pid = myPid,
                processName = context.packageName,
                uid = Process.myUid(),
                rssKb = rss,
                importanceLabel = "Foreground (Self)",
                isProtectedSystem = true,
                protectionReason = "Current app process"
            )
        }

        // 3. Best-effort read-only /proc scan (limited by hidepid on modern Android)
        val procDirs = runCatching {
            File("/proc").listFiles()
                ?.filter { it.isDirectory && it.name.all(Char::isDigit) }
                .orEmpty()
        }.getOrDefault(emptyList())
        var procReadableCount = 0
        for (dir in procDirs.take(80)) {
            val pid = dir.name.toIntOrNull() ?: continue
            if (pid in entries) {
                procReadableCount++
                continue
            }
            val cmd = runCatching {
                File(dir, "cmdline").readText(Charsets.UTF_8).replace('\u0000', ' ').trim()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
            procReadableCount++
            val rssKb = readProcVmRssKb(pid)
            val oomAdj = runCatching {
                File(dir, "oom_score_adj").readText(Charsets.UTF_8).trim().toIntOrNull()
            }.getOrNull()
            val critical = GameBoosterSafeguard.isCriticalProcess(pid, cmd, oomAdj)
            entries[pid] = ObservedProcessEntry(
                pid = pid,
                processName = cmd.take(64),
                uid = null,
                rssKb = rssKb,
                importanceLabel = if (critical) "System / Native" else "Accessible /proc",
                isProtectedSystem = critical,
                protectionReason = if (critical) "Protected by Safeguard" else null
            )
        }

        val sorted = entries.values.sortedWith(
            compareByDescending<ObservedProcessEntry> { it.isProtectedSystem }
                .thenByDescending { it.rssKb ?: 0L }
                .thenBy { it.pid }
        )

        val note = if (procReadableCount <= 2) {
            "Android sandboxing (hidepid) limits cross-app process visibility without Root/Shizuku. Showing accessible processes honestly."
        } else {
            "Read-only observer showing ${sorted.size} accessible process(es). Critical Android services are locked & protected."
        }

        ProcessObserverReport(
            sampledAtMs = System.currentTimeMillis(),
            processes = sorted,
            totalRamMb = totalMb,
            availRamMb = availMb,
            visibilityNote = note
        )
    }

    private fun readProcVmRssKb(pid: Int): Long? = runCatching {
        File("/proc/$pid/status").useLines { lines ->
            lines.firstOrNull { it.startsWith("VmRSS:") }
                ?.substringAfter("VmRSS:")
                ?.trim()
                ?.substringBefore(' ')
                ?.toLongOrNull()
        }
    }.getOrNull()

    private fun formatImportance(importance: Int): String = when (importance) {
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "Foreground"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "Visible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "Service"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED -> "Cached"
        else -> "Background"
    }
}
