package com.example.data.repository

import android.content.Context
import com.example.data.model.DeviceReadinessReport
import com.example.data.model.ShellExecutionBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

enum class MeasurementKind(val label: String) {
    DIRECTLY_MEASURED("Directly Measured"),
    ESTIMATED("Estimated / Derived")
}

data class BenchmarkTestResult(
    val id: String,
    val name: String,
    val category: String,
    val score: Double,
    val unit: String,
    val durationMs: Long,
    val measurementKind: MeasurementKind,
    val notes: String
)

data class BenchmarkRunRecord(
    val id: String,
    val timestampMs: Long,
    val modeLabel: String,
    val conditionSignature: String,
    val deviceLabel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val kernelVersion: String,
    val primaryAbi: String,
    val cpuCores: Int,
    val totalRamMb: Long,
    val overallScore: Int,
    val overallKind: MeasurementKind,
    val methodologyNote: String,
    val tests: List<BenchmarkTestResult>,
    val telemetrySummary: BenchmarkTelemetrySummary? = null
) {
    fun formatReportText(): String = buildString {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        appendLine("=== MAESTRO BENCHMARKS REPORT ===")
        appendLine("Timestamp: $stamp")
        appendLine("Mode: $modeLabel")
        appendLine("Condition Key: $conditionSignature")
        appendLine("Device: $deviceLabel | Android $androidVersion (API $sdkInt)")
        appendLine("Kernel: $kernelVersion | ABI: $primaryAbi | Cores: $cpuCores | RAM: ${totalRamMb} MB")
        appendLine("Overall Composite Score: $overallScore pts (${overallKind.label})")
        telemetrySummary?.let { ts ->
            val vLine = ts.formatVoltageDropLine()
            val tLine = ts.formatThermalRiseLine()
            if (vLine != null || tLine != null) {
                appendLine()
                appendLine("--- Power & Thermal Telemetry ---")
                if (vLine != null) appendLine(vLine)
                if (tLine != null) appendLine(tLine)
                appendLine("Telemetry Samples: ${ts.sampleCount}")
            }
        }
        appendLine()
        appendLine("--- Individual Results ---")
        tests.forEach { t ->
            appendLine(
                String.format(
                    Locale.US,
                    "[%s] %s (%s): %.2f %s in %d ms — %s",
                    t.measurementKind.label,
                    t.name,
                    t.category,
                    t.score,
                    t.unit,
                    t.durationMs,
                    t.notes
                )
            )
        }
        appendLine()
        appendLine("Methodology: $methodologyNote")
        appendLine("Note: Root/Shizuku execution does not make benchmark scores more accurate.")
    }
}

/**
 * Repeatable, safe CPU, RAM, storage, and SHA-256 hashing benchmarks.
 * Cleans up temporary benchmark files immediately and labels measured vs derived scores honestly.
 */
object TechnicianBenchmarksEngine {

    private const val HISTORY_FILE = "maestro_benchmark_history.json"
    private const val MAX_HISTORY_ENTRIES = 20
    private const val CONDITION_SIG = "v1|cpu=40k_sc+mc|ram=16mb_copy|io=16mb_seq|sha=8mb"

    const val METHODOLOGY_NOTE =
        "Single-core & multi-core tests run fixed integer/float loops; RAM copies 16 MB buffers; " +
            "storage performs sequential 16 MB write+fsync and read inside app cache (OS page cache may accelerate reads). " +
            "Do not directly compare results across different modes, thermal states, or power-saving settings."

    fun buildComparisonWarning(a: BenchmarkRunRecord, b: BenchmarkRunRecord): String? {
        val diffs = mutableListOf<String>()
        if (a.conditionSignature != b.conditionSignature) diffs += "test workload version"
        if (a.modeLabel != b.modeLabel) diffs += "execution mode (${a.modeLabel} vs ${b.modeLabel})"
        if (a.deviceLabel != b.deviceLabel) diffs += "device hardware"
        if (a.sdkInt != b.sdkInt) diffs += "Android API level (${a.sdkInt} vs ${b.sdkInt})"
        return if (diffs.isEmpty()) null
        else "Caution: runs differ in ${diffs.joinToString(", ")}; scores may not be directly comparable."
    }

    fun computeCompositeScore(tests: List<BenchmarkTestResult>): Int {
        if (tests.isEmpty()) return 0
        var weighted = 0.0
        tests.forEach { t ->
            weighted += when (t.id) {
                "cpu_single" -> t.score * 0.4
                "cpu_multi" -> t.score * 0.25
                "ram_bandwidth" -> t.score * 0.08
                "storage_write" -> t.score * 0.5
                "storage_read" -> t.score * 0.25
                "crypto_sha256" -> t.score * 0.4
                else -> t.score * 0.1
            }
        }
        return weighted.toInt().coerceAtLeast(1)
    }

    suspend fun runSuite(
        context: Context,
        report: DeviceReadinessReport?,
        requestedBackend: ShellExecutionBackend,
        modeLabel: String,
        execPrivileged: ((String) -> String?)? = null,
        onTelemetryUpdate: ((PowerThermalSnapshot, BenchmarkTelemetrySummary) -> Unit)? = null,
        onProgress: (Float, String) -> Unit
    ): BenchmarkRunRecord = withContext(Dispatchers.IO) {
        suspend fun reportProgress(fraction: Float, message: String) {
            withContext(Dispatchers.Main.immediate) {
                onProgress(fraction, message)
            }
        }
        val baseline = runCatching { PowerThermalTelemetryEngine.sample(context, execPrivileged) }
            .getOrElse { PowerThermalSnapshot(sampledAtMs = System.currentTimeMillis()) }
        val tracker = BenchmarkTelemetryTracker(baseline)
        if (onTelemetryUpdate != null) {
            withContext(Dispatchers.Main.immediate) {
                onTelemetryUpdate(baseline, tracker.snapshotSummary())
            }
        }

        val samplerJob = launch(Dispatchers.IO) {
            while (isActive) {
                delay(250L)
                val snap = runCatching { PowerThermalTelemetryEngine.sample(context, execPrivileged) }.getOrNull()
                    ?: continue
                tracker.recordSample(snap)
                if (onTelemetryUpdate != null) {
                    val summary = tracker.snapshotSummary()
                    withContext(Dispatchers.Main.immediate) {
                        onTelemetryUpdate(snap, summary)
                    }
                }
            }
        }

        val results = mutableListOf<BenchmarkTestResult>()
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
        try {
            reportProgress(0.08f, "Running CPU single-core compute test...")
            results += runCpuSingleCore()

            reportProgress(0.26f, "Running CPU multi-core compute test ($cores threads)...")
            results += runCpuMultiCore(cores)

            reportProgress(0.45f, "Running RAM memory copy bandwidth test...")
            results += runRamBandwidthTest()

            reportProgress(0.64f, "Running SHA-256 cryptographic throughput test...")
            results += runSha256ThroughputTest()

            reportProgress(0.80f, "Running sequential storage write & read test...")
            results += runStorageSequentialTests(context)
        } finally {
            samplerJob.cancel()
        }

        val endSample = runCatching { PowerThermalTelemetryEngine.sample(context, execPrivileged) }.getOrNull()
        if (endSample != null) {
            tracker.recordSample(endSample)
        }
        val telemetrySummary = tracker.snapshotSummary().takeIf { it.hasAnyMetric }
        if (endSample != null && onTelemetryUpdate != null) {
            withContext(Dispatchers.Main.immediate) {
                onTelemetryUpdate(endSample, tracker.snapshotSummary())
            }
        }

        val probeNote = when (requestedBackend) {
            ShellExecutionBackend.ROOT -> "Mode recorded as ROOT (no root-exclusive accuracy claim)."
            ShellExecutionBackend.SHIZUKU -> "Mode recorded as SHIZUKU (standard JVM/POSIX workload)."
            else -> "Mode recorded as NON-ROOT standard sandbox."
        }
        val overall = computeCompositeScore(results)
        val record = BenchmarkRunRecord(
            id = "bench_${System.currentTimeMillis()}",
            timestampMs = System.currentTimeMillis(),
            modeLabel = modeLabel,
            conditionSignature = CONDITION_SIG,
            deviceLabel = if (report != null) "${report.manufacturer} ${report.model}" else "Android Device",
            androidVersion = report?.androidVersion ?: android.os.Build.VERSION.RELEASE ?: "?",
            sdkInt = report?.sdkInt ?: android.os.Build.VERSION.SDK_INT,
            kernelVersion = report?.kernelVersion ?: System.getProperty("os.version") ?: "Unknown",
            primaryAbi = report?.primaryAbi ?: android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" },
            cpuCores = cores,
            totalRamMb = report?.totalRamMb ?: 0L,
            overallScore = overall,
            overallKind = MeasurementKind.ESTIMATED,
            methodologyNote = "$METHODOLOGY_NOTE $probeNote",
            tests = results,
            telemetrySummary = telemetrySummary
        )
        saveToHistory(context, record)
        reportProgress(1.0f, "Benchmark complete.")
        record
    }

    private fun runCpuSingleCore(): BenchmarkTestResult {
        val t0 = System.nanoTime()
        val ops = cpuWorkKernel(seed = 1337L, rounds = 40_000)
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        val kopsPerSec = (ops / 1000.0) / (elapsedMs / 1000.0)
        return BenchmarkTestResult(
            id = "cpu_single",
            name = "CPU Single-Core",
            category = "CPU",
            score = kopsPerSec,
            unit = "kOps/s",
            durationMs = elapsedMs,
            measurementKind = MeasurementKind.DIRECTLY_MEASURED,
            notes = "Fixed integer mixing + sqrt kernel (1 thread)"
        )
    }

    private suspend fun runCpuMultiCore(cores: Int): BenchmarkTestResult = coroutineScope {
        val t0 = System.nanoTime()
        val totalOps = (0 until cores).map { idx ->
            async(Dispatchers.Default) { cpuWorkKernel(seed = 1337L + idx * 97L, rounds = 25_000) }
        }.awaitAll().sum()
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        val kopsPerSec = (totalOps / 1000.0) / (elapsedMs / 1000.0)
        BenchmarkTestResult(
            id = "cpu_multi",
            name = "CPU Multi-Core ($cores threads)",
            category = "CPU",
            score = kopsPerSec,
            unit = "kOps/s",
            durationMs = elapsedMs,
            measurementKind = MeasurementKind.DIRECTLY_MEASURED,
            notes = "Parallel coroutine dispatch across $cores logical cores"
        )
    }

    private fun cpuWorkKernel(seed: Long, rounds: Int): Long {
        var acc = seed
        var fp = 1.0001
        for (i in 1..rounds) {
            acc = (acc * 6364136223846793005L + 1442695040888963407L) xor (i.toLong() shl 7)
            fp = sqrt(fp + ((acc and 0xFFL) + 1L).toDouble())
            if (fp > 1000.0) fp = 1.0001
        }
        // Prevent dead-code elimination side effects implicitly via return value.
        return if (fp >= 0.0) rounds.toLong() * 8L else acc
    }

    private fun runRamBandwidthTest(): BenchmarkTestResult {
        val sizeBytes = 16 * 1024 * 1024
        val src = ByteArray(sizeBytes) { (it * 31 and 0xFF).toByte() }
        val dst = ByteArray(sizeBytes)
        val passes = 8
        val t0 = System.nanoTime()
        for (p in 0 until passes) {
            System.arraycopy(src, 0, dst, 0, sizeBytes)
            dst[p] = (dst[p].toInt() xor p).toByte()
        }
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        val mbMoved = (sizeBytes.toDouble() * passes) / (1024.0 * 1024.0)
        val mbPerSec = mbMoved / (elapsedMs / 1000.0)
        return BenchmarkTestResult(
            id = "ram_bandwidth",
            name = "RAM Sequential Copy",
            category = "RAM",
            score = mbPerSec,
            unit = "MB/s",
            durationMs = elapsedMs,
            measurementKind = MeasurementKind.DIRECTLY_MEASURED,
            notes = "8x 16 MB in-memory arraycopy passes (JVM heap)"
        )
    }

    private fun runSha256ThroughputTest(): BenchmarkTestResult {
        val block = ByteArray(64 * 1024) { (it * 13 and 0xFF).toByte() }
        val iterations = 128 // 8 MB total
        val md = MessageDigest.getInstance("SHA-256")
        val t0 = System.nanoTime()
        repeat(iterations) { md.update(block) }
        val digest = md.digest()
        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        val totalMb = (block.size.toDouble() * iterations) / (1024.0 * 1024.0)
        val mbPerSec = totalMb / (elapsedMs / 1000.0)
        return BenchmarkTestResult(
            id = "crypto_sha256",
            name = "SHA-256 Hashing",
            category = "Crypto",
            score = mbPerSec,
            unit = "MB/s",
            durationMs = elapsedMs,
            measurementKind = MeasurementKind.DIRECTLY_MEASURED,
            notes = "8 MB deterministic payload (digest prefix %02x%02x)".format(digest[0], digest[1])
        )
    }

    private fun runStorageSequentialTests(context: Context): List<BenchmarkTestResult> {
        val tempFile = File(context.cacheDir, "maestro_bench_tmp_${System.nanoTime()}.bin")
        val chunk = ByteArray(256 * 1024) { (it * 17 and 0xFF).toByte() }
        val chunks = 64 // 16 MB
        val totalMb = (chunk.size.toDouble() * chunks) / (1024.0 * 1024.0)
        return try {
            val w0 = System.nanoTime()
            FileOutputStream(tempFile).use { fos ->
                repeat(chunks) { fos.write(chunk) }
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            val writeMs = ((System.nanoTime() - w0) / 1_000_000L).coerceAtLeast(1L)
            val writeMbps = totalMb / (writeMs / 1000.0)

            val readBuf = ByteArray(256 * 1024)
            var bytesRead = 0L
            val r0 = System.nanoTime()
            FileInputStream(tempFile).use { fis ->
                while (true) {
                    val n = fis.read(readBuf)
                    if (n <= 0) break
                    bytesRead += n
                }
            }
            val readMs = ((System.nanoTime() - r0) / 1_000_000L).coerceAtLeast(1L)
            val readMb = bytesRead / (1024.0 * 1024.0)
            val readMbps = readMb / (readMs / 1000.0)

            listOf(
                BenchmarkTestResult(
                    id = "storage_write",
                    name = "Storage Seq Write (fsync)",
                    category = "Storage",
                    score = writeMbps,
                    unit = "MB/s",
                    durationMs = writeMs,
                    measurementKind = MeasurementKind.DIRECTLY_MEASURED,
                    notes = "16 MB temp file in app cache; deleted after run"
                ),
                BenchmarkTestResult(
                    id = "storage_read",
                    name = "Storage Seq Read",
                    category = "Storage",
                    score = readMbps,
                    unit = "MB/s",
                    durationMs = readMs,
                    measurementKind = MeasurementKind.DIRECTLY_MEASURED,
                    notes = "OS page cache may inflate sequential read speed"
                )
            )
        } catch (err: Exception) {
            listOf(
                BenchmarkTestResult(
                    id = "storage_write",
                    name = "Storage Seq Write/Read",
                    category = "Storage",
                    score = 0.0,
                    unit = "MB/s",
                    durationMs = 0L,
                    measurementKind = MeasurementKind.DIRECTLY_MEASURED,
                    notes = "Unavailable: ${err.message ?: "insufficient cache space or I/O error"}"
                )
            )
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    fun loadHistory(context: Context): List<BenchmarkRunRecord> = runCatching {
        val file = File(context.filesDir, HISTORY_FILE)
        if (!file.exists()) return emptyList()
        decodeHistoryJson(file.readText())
    }.getOrDefault(emptyList())

    fun saveToHistory(context: Context, record: BenchmarkRunRecord) {
        runCatching {
            val updated = (listOf(record) + loadHistory(context)).take(MAX_HISTORY_ENTRIES)
            File(context.filesDir, HISTORY_FILE).writeText(encodeHistoryJson(updated))
        }
    }

    fun clearHistory(context: Context) {
        runCatching { File(context.filesDir, HISTORY_FILE).delete() }
    }

    internal fun encodeHistoryJson(records: List<BenchmarkRunRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            val obj = JSONObject()
                .put("id", r.id)
                .put("timestampMs", r.timestampMs)
                .put("modeLabel", r.modeLabel)
                .put("conditionSignature", r.conditionSignature)
                .put("deviceLabel", r.deviceLabel)
                .put("androidVersion", r.androidVersion)
                .put("sdkInt", r.sdkInt)
                .put("kernelVersion", r.kernelVersion)
                .put("primaryAbi", r.primaryAbi)
                .put("cpuCores", r.cpuCores)
                .put("totalRamMb", r.totalRamMb)
                .put("overallScore", r.overallScore)
                .put("overallKind", r.overallKind.name)
                .put("methodologyNote", r.methodologyNote)
            val testsArr = JSONArray()
            r.tests.forEach { t ->
                testsArr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("name", t.name)
                        .put("category", t.category)
                        .put("score", t.score)
                        .put("unit", t.unit)
                        .put("durationMs", t.durationMs)
                        .put("measurementKind", t.measurementKind.name)
                        .put("notes", t.notes)
                )
            }
            obj.put("tests", testsArr)
            r.telemetrySummary?.let { ts ->
                val tsObj = JSONObject()
                    .put("sampleCount", ts.sampleCount)
                ts.startVoltageV?.let { tsObj.put("startVoltageV", it) }
                ts.minVoltageV?.let { tsObj.put("minVoltageV", it) }
                ts.endVoltageV?.let { tsObj.put("endVoltageV", it) }
                ts.startCpuTempC?.let { tsObj.put("startCpuTempC", it.toDouble()) }
                ts.peakCpuTempC?.let { tsObj.put("peakCpuTempC", it.toDouble()) }
                ts.startGpuTempC?.let { tsObj.put("startGpuTempC", it.toDouble()) }
                ts.peakGpuTempC?.let { tsObj.put("peakGpuTempC", it.toDouble()) }
                ts.startBatteryTempC?.let { tsObj.put("startBatteryTempC", it.toDouble()) }
                ts.peakBatteryTempC?.let { tsObj.put("peakBatteryTempC", it.toDouble()) }
                obj.put("telemetrySummary", tsObj)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun decodeHistoryJson(raw: String): List<BenchmarkRunRecord> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val testsArr = obj.optJSONArray("tests") ?: JSONArray()
                val tests = buildList {
                    for (j in 0 until testsArr.length()) {
                        val t = testsArr.optJSONObject(j) ?: continue
                        val kind = runCatching {
                            MeasurementKind.valueOf(t.optString("measurementKind"))
                        }.getOrDefault(MeasurementKind.DIRECTLY_MEASURED)
                        add(
                            BenchmarkTestResult(
                                id = t.optString("id"),
                                name = t.optString("name"),
                                category = t.optString("category"),
                                score = t.optDouble("score", 0.0),
                                unit = t.optString("unit"),
                                durationMs = t.optLong("durationMs", 0L),
                                measurementKind = kind,
                                notes = t.optString("notes")
                            )
                        )
                    }
                }
                val overallKind = runCatching {
                    MeasurementKind.valueOf(obj.optString("overallKind"))
                }.getOrDefault(MeasurementKind.ESTIMATED)
                val tsObj = obj.optJSONObject("telemetrySummary")
                val telemetry = if (tsObj != null) {
                    BenchmarkTelemetrySummary(
                        startVoltageV = tsObj.optDouble("startVoltageV").takeUnless { it.isNaN() },
                        minVoltageV = tsObj.optDouble("minVoltageV").takeUnless { it.isNaN() },
                        endVoltageV = tsObj.optDouble("endVoltageV").takeUnless { it.isNaN() },
                        startCpuTempC = tsObj.optDouble("startCpuTempC").takeUnless { it.isNaN() }?.toFloat(),
                        peakCpuTempC = tsObj.optDouble("peakCpuTempC").takeUnless { it.isNaN() }?.toFloat(),
                        startGpuTempC = tsObj.optDouble("startGpuTempC").takeUnless { it.isNaN() }?.toFloat(),
                        peakGpuTempC = tsObj.optDouble("peakGpuTempC").takeUnless { it.isNaN() }?.toFloat(),
                        startBatteryTempC = tsObj.optDouble("startBatteryTempC").takeUnless { it.isNaN() }?.toFloat(),
                        peakBatteryTempC = tsObj.optDouble("peakBatteryTempC").takeUnless { it.isNaN() }?.toFloat(),
                        sampleCount = tsObj.optInt("sampleCount", 0)
                    ).takeIf { it.hasAnyMetric }
                } else null
                add(
                    BenchmarkRunRecord(
                        id = obj.optString("id"),
                        timestampMs = obj.optLong("timestampMs", 0L),
                        modeLabel = obj.optString("modeLabel"),
                        conditionSignature = obj.optString("conditionSignature"),
                        deviceLabel = obj.optString("deviceLabel"),
                        androidVersion = obj.optString("androidVersion"),
                        sdkInt = obj.optInt("sdkInt", 24),
                        kernelVersion = obj.optString("kernelVersion"),
                        primaryAbi = obj.optString("primaryAbi"),
                        cpuCores = obj.optInt("cpuCores", 1),
                        totalRamMb = obj.optLong("totalRamMb", 0L),
                        overallScore = obj.optInt("overallScore", 0),
                        overallKind = overallKind,
                        methodologyNote = obj.optString("methodologyNote"),
                        tests = tests,
                        telemetrySummary = telemetry
                    )
                )
            }
        }
    }

    suspend fun exportReport(
        context: Context,
        record: BenchmarkRunRecord,
        suPath: String?,
        shizukuReady: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(record.timestampMs))
        MaestroStorage.writeTextWithPrivilegedFallback(
            context = context,
            subDir = MaestroStorage.SUB_EXPORTS,
            fileName = "maestro_benchmark_$stamp.txt",
            content = record.formatReportText(),
            suPath = suPath,
            shizukuReady = shizukuReady
        ).map { (path, warning) ->
            if (warning != null) "$path (WARNING: $warning)" else path
        }
    }
}
