package com.example.data.repository

import java.util.Locale

enum class PropLintLevel(val label: String) {
    OK("OK"),
    WARN("WARN"),
    ERROR("ERROR")
}

data class PropLintIssue(
    val lineNumber: Int?,
    val key: String?,
    val level: PropLintLevel,
    val message: String
)

data class ModulePropLintResult(
    val valid: Boolean,
    val parsedMap: Map<String, String>,
    val issues: List<PropLintIssue>,
    val autoFixedText: String
) {
    val errorCount: Int get() = issues.count { it.level == PropLintLevel.ERROR }
    val warnCount: Int get() = issues.count { it.level == PropLintLevel.WARN }
}

/**
 * Lab 10 (v1.3.8a): Offline Magisk / KernelSU / APatch / Maestro `module.prop` Manifest Linter.
 * Validates official module.prop rules and outputs an auto-cleaned manifest.
 */
object ModulePropLinter {

    private val officialIdRegex = Regex("""^[a-zA-Z][a-zA-Z0-9._-]+$""")
    private val requiredKeys = listOf("id", "name", "version", "versionCode", "author", "description")
    private val knownOptionalKeys = setOf(
        "updateJson",
        "minMagisk",
        "support",
        "donate",
        "banner",
        "action",
        "api"
    )

    val sampleValid = """
        id=maestro_sample_mod
        name=Maestro Sample Module
        version=v1.2.0
        versionCode=120
        author=RootingMaestro
        description=Systemless demo module validated for Magisk, KSU, APatch & Maestro.
        updateJson=https://example.com/update.json
    """.trimIndent()

    val sampleBroken = """
        id=123 bad module!
        name=Broken Module
        version=1.0
        versionCode=v10
        description=Missing author & insecure update URL
        updateJson=http://example.com/update.json
        not_a_key_value_line
    """.trimIndent()

    fun lint(raw: String): ModulePropLintResult {
        val issues = mutableListOf<PropLintIssue>()
        val map = linkedMapOf<String, String>()
        val seenKeys = mutableSetOf<String>()

        raw.lines().forEachIndexed { idx, originalLine ->
            val lineNum = idx + 1
            val trimmed = originalLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed

            if (originalLine.endsWith(" ") || originalLine.endsWith("\t")) {
                issues += PropLintIssue(
                    lineNum, null, PropLintLevel.WARN,
                    "Trailing whitespace detected on line $lineNum."
                )
            }

            val eqIdx = originalLine.indexOf('=')
            if (eqIdx <= 0) {
                issues += PropLintIssue(
                    lineNum, null, PropLintLevel.ERROR,
                    "Malformed line $lineNum: expected key=value."
                )
                return@forEachIndexed
            }

            val key = originalLine.substring(0, eqIdx).trim()
            val value = originalLine.substring(eqIdx + 1).trim()

            if (!seenKeys.add(key)) {
                issues += PropLintIssue(
                    lineNum, key, PropLintLevel.WARN,
                    "Duplicate key '$key' (later value overrides earlier value)."
                )
            }
            if (key !in requiredKeys && key !in knownOptionalKeys) {
                issues += PropLintIssue(
                    lineNum, key, PropLintLevel.WARN,
                    "Non-standard key '$key' (ignored by some managers)."
                )
            }
            map[key] = value
        }

        // Required keys check
        for (req in requiredKeys) {
            val v = map[req]
            if (v.isNullOrBlank()) {
                issues += PropLintIssue(
                    null, req, PropLintLevel.ERROR,
                    "Missing required key '$req'."
                )
            }
        }

        // Official Magisk ID rule
        map["id"]?.takeIf { it.isNotBlank() }?.let { id ->
            if (!officialIdRegex.matches(id)) {
                issues += PropLintIssue(
                    null, "id", PropLintLevel.ERROR,
                    "Invalid id '$id': must start with a letter and only use [a-zA-Z0-9._-]."
                )
            }
        }

        // versionCode must be an integer
        map["versionCode"]?.takeIf { it.isNotBlank() }?.let { vc ->
            val parsed = vc.toIntOrNull()
            if (parsed == null || parsed <= 0) {
                issues += PropLintIssue(
                    null, "versionCode", PropLintLevel.ERROR,
                    "Invalid versionCode '$vc': must be a positive integer (e.g. 120)."
                )
            }
        }

        // updateJson should be https://
        map["updateJson"]?.takeIf { it.isNotBlank() }?.let { url ->
            val lower = url.lowercase(Locale.US)
            when {
                lower.startsWith("http://") -> issues += PropLintIssue(
                    null, "updateJson", PropLintLevel.WARN,
                    "updateJson uses insecure http:// — Magisk/KSU prefer https://."
                )
                !lower.startsWith("https://") -> issues += PropLintIssue(
                    null, "updateJson", PropLintLevel.ERROR,
                    "updateJson '$url' must start with https://."
                )
            }
        }

        // Description length hint
        map["description"]?.let { desc ->
            if (desc.length > 180) {
                issues += PropLintIssue(
                    null, "description", PropLintLevel.WARN,
                    "Description is ${desc.length} chars; keep under 180 for clean manager cards."
                )
            }
        }

        // Build cleaned auto-fixed manifest
        val fixedId = map["id"].orEmpty()
            .trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { s ->
                val cleaned = s.replace(Regex("_+"), "_").trim('_')
                when {
                    cleaned.isEmpty() -> "my_maestro_module"
                    !cleaned.first().isLetter() -> "mod_$cleaned"
                    else -> cleaned
                }
            }
        val fixedVc = map["versionCode"]?.filter { it.isDigit() }?.toIntOrNull()?.takeIf { it > 0 } ?: 100
        val fixedUpdate = map["updateJson"]?.trim()?.let { u ->
            if (u.startsWith("http://", ignoreCase = true)) "https://" + u.substring(7) else u
        }

        val autoFixed = buildString {
            appendLine("id=$fixedId")
            appendLine("name=${map["name"].orEmpty().ifBlank { "My Module" }}")
            appendLine("version=${map["version"].orEmpty().ifBlank { "v1.0.0" }}")
            appendLine("versionCode=$fixedVc")
            appendLine("author=${map["author"].orEmpty().ifBlank { "Unknown" }}")
            appendLine("description=${map["description"].orEmpty().ifBlank { "Systemless Android module." }}")
            if (!fixedUpdate.isNullOrBlank()) {
                appendLine("updateJson=$fixedUpdate")
            }
            map.forEach { (k, v) ->
                if (k !in requiredKeys && k != "updateJson" && k in knownOptionalKeys && v.isNotBlank()) {
                    appendLine("$k=$v")
                }
            }
        }.trimEnd()

        val valid = issues.none { it.level == PropLintLevel.ERROR }
        return ModulePropLintResult(
            valid = valid,
            parsedMap = map,
            issues = issues,
            autoFixedText = autoFixed
        )
    }
}
