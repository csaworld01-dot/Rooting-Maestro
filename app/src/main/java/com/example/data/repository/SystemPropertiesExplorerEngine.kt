package com.example.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class PropCategory(val label: String) {
    ALL("All"),
    BUILD("Build"),
    HARDWARE("Hardware"),
    SECURITY_AVB("Security / AVB"),
    DALVIK_VM("Dalvik / VM"),
    DISPLAY_MEDIA("Display / Media"),
    NETWORK("Network"),
    VENDOR("Vendor / OEM")
}

data class ClassifiedSystemProp(
    val key: String,
    val value: String,
    val category: PropCategory
)

data class SystemPropertiesSnapshot(
    val sampledAtMs: Long,
    val accessMethod: String,
    val privilegeLabel: String,
    val props: List<ClassifiedSystemProp>,
    val errorNote: String? = null
)

/**
 * Read-only System Properties Explorer reusing [SystemPropTweaker.loadProps]
 * and [LogAnalyzerEngine.redactSensitiveData] for safe export.
 */
object SystemPropertiesExplorerEngine {

    fun classifyCategory(key: String): PropCategory {
        val k = key.lowercase(Locale.US)
        return when {
            k.startsWith("ro.boot.vbmeta") || k.startsWith("ro.boot.verifiedboot") ||
                k.startsWith("ro.boot.verity") || k.contains("selinux") ||
                k.startsWith("ro.crypto") || k.startsWith("ro.secure") ||
                k.startsWith("ro.adb.") -> PropCategory.SECURITY_AVB
            k.startsWith("dalvik.") || k.startsWith("pm.dexopt") ||
                k.contains(".art.") -> PropCategory.DALVIK_VM
            k.startsWith("ro.sf.") || k.startsWith("persist.sys.display") ||
                k.contains("media.") || k.contains("audio.") ||
                k.contains("surfaceflinger") -> PropCategory.DISPLAY_MEDIA
            k.startsWith("net.") || k.startsWith("wifi.") ||
                k.startsWith("ro.telephony") || k.startsWith("gsm.") ||
                k.contains(".dns") -> PropCategory.NETWORK
            k.startsWith("ro.hardware") || k.startsWith("ro.board") ||
                k.startsWith("ro.product.cpu") || k.startsWith("ro.soc.") ||
                k.startsWith("ro.arch") || k.startsWith("ro.boot.hardware") -> PropCategory.HARDWARE
            k.startsWith("ro.vendor.") || k.startsWith("vendor.") ||
                k.startsWith("persist.vendor.") -> PropCategory.VENDOR
            k.startsWith("ro.build.") || k.startsWith("ro.product.") ||
                k.startsWith("ro.system.") -> PropCategory.BUILD
            else -> PropCategory.BUILD
        }
    }

    suspend fun load(
        suPath: String? = null,
        useShizuku: Boolean = false,
        shizukuExecutor: (suspend (String) -> String?)? = null
    ): SystemPropertiesSnapshot = withContext(Dispatchers.IO) {
        val (rawList, privilegeLabel, errorMsg) = when {
            !suPath.isNullOrBlank() -> {
                val res = SystemPropTweaker.loadProps(suPath)
                Triple(res.getOrDefault(emptyList()), "ROOT (su getprop — read-only)", res.exceptionOrNull()?.message)
            }
            useShizuku && shizukuExecutor != null -> {
                val stdout = shizukuExecutor("getprop")
                val parsed = if (stdout != null) SystemPropTweaker.parseGetpropOutput(stdout) else emptyList()
                Triple(
                    parsed,
                    "SHIZUKU (shell getprop — read-only)",
                    if (parsed.isEmpty()) "Shizuku getprop returned no properties." else null
                )
            }
            else -> {
                val res = SystemPropTweaker.loadProps(null)
                Triple(res.getOrDefault(emptyList()), "STANDARD (non-root getprop — read-only)", res.exceptionOrNull()?.message)
            }
        }
        val classified = rawList
            .distinctBy { it.key }
            .map { ClassifiedSystemProp(it.key, it.value, classifyCategory(it.key)) }
        SystemPropertiesSnapshot(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Read-only Android `getprop` command",
            privilegeLabel = privilegeLabel,
            props = classified,
            errorNote = if (classified.isEmpty()) errorMsg else null
        )
    }

    fun filter(
        props: List<ClassifiedSystemProp>,
        query: String,
        category: PropCategory
    ): List<ClassifiedSystemProp> {
        val q = query.trim().lowercase(Locale.US)
        return props.filter { p ->
            val okCat = category == PropCategory.ALL || p.category == category
            val okQ = q.isEmpty() || p.key.lowercase(Locale.US).contains(q) ||
                p.value.lowercase(Locale.US).contains(q)
            okCat && okQ
        }
    }

    fun formatExport(props: List<ClassifiedSystemProp>, redact: Boolean): String = buildString {
        appendLine("=== MAESTRO SYSTEM PROPERTIES EXPORT (READ-ONLY) ===")
        appendLine("Count: ${props.size} | Redacted: $redact")
        appendLine()
        props.forEach { p ->
            val line = "[${p.key}]: [${p.value}]"
            appendLine(if (redact) LogAnalyzerEngine.redactSensitiveData(line) else line)
        }
    }
}
