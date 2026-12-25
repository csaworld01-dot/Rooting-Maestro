package com.example.data.repository

import android.content.Context
import android.os.Build
import com.example.data.model.InstalledModule
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SystemSnapshot(
    val id: String,
    val label: String,
    val timestampMs: Long,
    val androidRelease: String,
    val sdkInt: Int,
    val effectiveApi: Int,
    val deviceModel: String,
    val deviceCode: String,
    val activeSlot: String,
    val selinuxMode: String,
    val kernelRelease: String,
    val securityPatch: String,
    val buildFingerprint: String,
    val rooted: Boolean,
    val suProvider: String,
    val modules: List<SnapshotModuleEntry>,
    val suPaths: List<String>
)

data class SnapshotModuleEntry(
    val id: String,
    val name: String,
    val version: String,
    val enabled: Boolean
)

enum class DiffKind(val label: String) {
    ADDED("ADDED"),
    REMOVED("REMOVED"),
    CHANGED("CHANGED")
}

data class SnapshotDiffItem(
    val field: String,
    val before: String,
    val after: String,
    val kind: DiffKind
)

/**
 * Real System Snapshot & Diff engine for Rooting Maestro v1.3.8.
 * Saves structured JSON snapshots of OS/API/SELinux/slot/kernel/modules/su state
 * locally and computes real field-by-field diffs between any two snapshots
 * or between a saved snapshot and the live device.
 */
object SystemSnapshotEngine {

    const val EXPORT_DIR = "/sdcard/RootingMaestro/snapshots"
    private const val INTERNAL_DIR = "snapshots"

    suspend fun captureLive(
        label: String,
        effectiveApi: Int,
        deviceCode: String,
        activeSlot: String,
        selinuxMode: String,
        securityPatch: String,
        rooted: Boolean,
        suProvider: String,
        installedModules: List<InstalledModule>,
        suPath: String?
    ): SystemSnapshot {
        val ts = System.currentTimeMillis()
        val id = "snap_$ts"
        val kernel = runShScriptCompat("uname -r", timeoutSec = 4L).stdout.trim().ifBlank { System.getProperty("os.version") ?: "unknown" }
        val discoveredSu = if (rooted && !suPath.isNullOrBlank()) {
            SuConflictDoctor.scan(suPath).binaries.map { "${it.path} (${it.type.label})" }.sorted()
        } else {
            emptyList()
        }
        return SystemSnapshot(
            id = id,
            label = label.trim().ifBlank { "Snapshot ${formatShortTime(ts)}" },
            timestampMs = ts,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            effectiveApi = effectiveApi,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            deviceCode = deviceCode.ifBlank { Build.DEVICE ?: "unknown" },
            activeSlot = activeSlot.ifBlank { "A-only" },
            selinuxMode = selinuxMode.ifBlank { "Unknown" },
            kernelRelease = kernel,
            securityPatch = securityPatch.ifBlank { "Unknown" },
            buildFingerprint = Build.FINGERPRINT ?: "unknown",
            rooted = rooted,
            suProvider = suProvider.ifBlank { "None" },
            modules = installedModules.sortedBy { it.id }.map {
                SnapshotModuleEntry(
                    id = it.id,
                    name = it.name,
                    version = it.version,
                    enabled = !it.isDisabled
                )
            },
            suPaths = discoveredSu
        )
    }

    fun saveSnapshot(context: Context, snapshot: SystemSnapshot): Result<File> = runCatching {
        val dir = File(context.filesDir, INTERNAL_DIR).apply { mkdirs() }
        val file = File(dir, "${snapshot.id}.json")
        file.writeText(toJson(snapshot), Charsets.UTF_8)
        file
    }

    fun listSnapshots(context: Context): List<SystemSnapshot> {
        val dir = File(context.filesDir, INTERNAL_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            .orEmpty()
            .mapNotNull { file -> runCatching { fromJson(file.readText(Charsets.UTF_8)) }.getOrNull() }
            .sortedByDescending { it.timestampMs }
    }

    fun deleteSnapshot(context: Context, snapshotId: String): Boolean {
        val safeId = snapshotId.replace(Regex("[^A-Za-z0-9_-]"), "")
        if (safeId.isBlank()) return false
        val file = File(File(context.filesDir, INTERNAL_DIR), "$safeId.json")
        return file.exists() && file.delete()
    }

    fun exportSnapshotToSdcard(context: Context, suPath: String?, snapshot: SystemSnapshot): Result<String> {
        val fileName = "${snapshot.id}.json"
        val dest = "$EXPORT_DIR/$fileName"
        val json = toJson(snapshot)
        return runCatching {
            if (!suPath.isNullOrBlank()) {
                val cmd = "mkdir -p ${shellSingleQuote(EXPORT_DIR)} && cat <<'MAESTRO_SNAP_EOF' > ${shellSingleQuote(dest)}\n$json\nMAESTRO_SNAP_EOF\n"
                val out = runSuScriptCompat(suPath, cmd, timeoutSec = 10L)
                if (out.exitCode == 0) return@runCatching dest
            }
            if (!AndroidApiCompatEngine.useScopedStorageApi29()) {
                val legacyDir = File(EXPORT_DIR)
                if (legacyDir.mkdirs() || legacyDir.canWrite()) {
                    val legacyDest = File(legacyDir, fileName)
                    if (runCatching { legacyDest.writeText(json, Charsets.UTF_8) }.isSuccess) {
                        return@runCatching legacyDest.absolutePath
                    }
                }
            }
            val fallbackDir = File(context.getExternalFilesDir(null) ?: context.filesDir, INTERNAL_DIR)
            fallbackDir.mkdirs()
            val fallbackFile = File(fallbackDir, fileName)
            fallbackFile.writeText(json, Charsets.UTF_8)
            fallbackFile.absolutePath
        }
    }

    fun toJson(snap: SystemSnapshot): String {
        val root = JSONObject().apply {
            put("id", snap.id)
            put("label", snap.label)
            put("timestampMs", snap.timestampMs)
            put("androidRelease", snap.androidRelease)
            put("sdkInt", snap.sdkInt)
            put("effectiveApi", snap.effectiveApi)
            put("deviceModel", snap.deviceModel)
            put("deviceCode", snap.deviceCode)
            put("activeSlot", snap.activeSlot)
            put("selinuxMode", snap.selinuxMode)
            put("kernelRelease", snap.kernelRelease)
            put("securityPatch", snap.securityPatch)
            put("buildFingerprint", snap.buildFingerprint)
            put("rooted", snap.rooted)
            put("suProvider", snap.suProvider)
            put("modules", JSONArray().apply {
                snap.modules.forEach { m ->
                    put(
                        JSONObject().apply {
                            put("id", m.id)
                            put("name", m.name)
                            put("version", m.version)
                            put("enabled", m.enabled)
                        }
                    )
                }
            })
            put("suPaths", JSONArray().apply { snap.suPaths.forEach { put(it) } })
        }
        return root.toString(2)
    }

    fun fromJson(json: String): SystemSnapshot {
        val o = JSONObject(json)
        val modsArr = o.optJSONArray("modules") ?: JSONArray()
        val modules = buildList {
            for (i in 0 until modsArr.length()) {
                val m = modsArr.optJSONObject(i) ?: continue
                add(
                    SnapshotModuleEntry(
                        id = m.optString("id"),
                        name = m.optString("name"),
                        version = m.optString("version"),
                        enabled = m.optBoolean("enabled", true)
                    )
                )
            }
        }
        val suArr = o.optJSONArray("suPaths") ?: JSONArray()
        val suPaths = buildList {
            for (i in 0 until suArr.length()) {
                add(suArr.optString(i))
            }
        }
        return SystemSnapshot(
            id = o.optString("id"),
            label = o.optString("label"),
            timestampMs = o.optLong("timestampMs"),
            androidRelease = o.optString("androidRelease"),
            sdkInt = o.optInt("sdkInt"),
            effectiveApi = o.optInt("effectiveApi", o.optInt("sdkInt")),
            deviceModel = o.optString("deviceModel"),
            deviceCode = o.optString("deviceCode"),
            activeSlot = o.optString("activeSlot"),
            selinuxMode = o.optString("selinuxMode"),
            kernelRelease = o.optString("kernelRelease"),
            securityPatch = o.optString("securityPatch"),
            buildFingerprint = o.optString("buildFingerprint"),
            rooted = o.optBoolean("rooted"),
            suProvider = o.optString("suProvider"),
            modules = modules,
            suPaths = suPaths
        )
    }

    fun diffSnapshots(before: SystemSnapshot, after: SystemSnapshot): List<SnapshotDiffItem> {
        val items = mutableListOf<SnapshotDiffItem>()

        fun compareField(name: String, oldVal: String, newVal: String) {
            if (oldVal != newVal) {
                items.add(SnapshotDiffItem(name, oldVal, newVal, DiffKind.CHANGED))
            }
        }

        compareField("Android Version", "${before.androidRelease} (SDK ${before.sdkInt})", "${after.androidRelease} (SDK ${after.sdkInt})")
        compareField("Effective API Cap", "API ${before.effectiveApi}", "API ${after.effectiveApi}")
        compareField("Active Slot", before.activeSlot, after.activeSlot)
        compareField("SELinux Mode", before.selinuxMode, after.selinuxMode)
        compareField("Kernel", before.kernelRelease, after.kernelRelease)
        compareField("Security Patch", before.securityPatch, after.securityPatch)
        compareField("Root State", "${if (before.rooted) "ROOTED" else "UNROOTED"} (${before.suProvider})", "${if (after.rooted) "ROOTED" else "UNROOTED"} (${after.suProvider})")
        compareField("Build Fingerprint", before.buildFingerprint, after.buildFingerprint)

        // Modules diff
        val oldMods = before.modules.associateBy { it.id }
        val newMods = after.modules.associateBy { it.id }
        val allModIds = (oldMods.keys + newMods.keys).sorted()
        allModIds.forEach { id ->
            val oldM = oldMods[id]
            val newM = newMods[id]
            when {
                oldM == null && newM != null -> items.add(
                    SnapshotDiffItem(
                        "Module: ${newM.name}",
                        "—",
                        "${newM.version} (${if (newM.enabled) "ON" else "OFF"})",
                        DiffKind.ADDED
                    )
                )
                oldM != null && newM == null -> items.add(
                    SnapshotDiffItem(
                        "Module: ${oldM.name}",
                        "${oldM.version} (${if (oldM.enabled) "ON" else "OFF"})",
                        "—",
                        DiffKind.REMOVED
                    )
                )
                oldM != null && newM != null && (oldM.enabled != newM.enabled || oldM.version != newM.version) -> items.add(
                    SnapshotDiffItem(
                        "Module: ${newM.name}",
                        "${oldM.version} (${if (oldM.enabled) "ON" else "OFF"})",
                        "${newM.version} (${if (newM.enabled) "ON" else "OFF"})",
                        DiffKind.CHANGED
                    )
                )
            }
        }

        // SU binaries diff
        val oldSu = before.suPaths.toSet()
        val newSu = after.suPaths.toSet()
        (newSu - oldSu).sorted().forEach { path ->
            items.add(SnapshotDiffItem("su Binary", "—", path, DiffKind.ADDED))
        }
        (oldSu - newSu).sorted().forEach { path ->
            items.add(SnapshotDiffItem("su Binary", path, "—", DiffKind.REMOVED))
        }

        return items
    }

    fun formatShortTime(ts: Long): String =
        SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date(ts))
}
