package com.example

import com.example.data.model.VerifiedPrivilegeLevel
import com.example.data.model.VerifiedShellSession
import com.example.data.repository.AppInspectorEngine
import com.example.data.repository.BenchmarkRunRecord
import com.example.data.repository.BenchmarkTestResult
import com.example.data.repository.CompatibilityCheckerEngine
import com.example.data.repository.CompatibilityStatus
import com.example.data.repository.DeviceHealthEngine
import com.example.data.repository.LogAnalyzerEngine
import com.example.data.repository.LogCategory
import com.example.data.repository.LogSeverity
import com.example.data.repository.MeasurementKind
import com.example.data.repository.NetworkDiagnosticsEngine
import com.example.data.repository.StorageAnalyzerEngine
import com.example.data.repository.StorageCategory
import com.example.data.repository.TechnicianBenchmarksEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TechnicianDashboardTest {

    @Test
    fun logAnalyzer_redactsSensitiveTokensEmailsSerialsAndIps() {
        val raw = "12-29 10:00:01.123 E/Auth: Bearer abc123.def.ghi password=supersecret api_key:XYZ99 user@example.com ip=192.168.1.45 ro.serialno=ABCD123456"
        val redacted = LogAnalyzerEngine.redactSensitiveData(raw)
        assertFalse(redacted.contains("abc123.def.ghi"))
        assertFalse(redacted.contains("supersecret"))
        assertFalse(redacted.contains("XYZ99"))
        assertFalse(redacted.contains("user@example.com"))
        assertFalse(redacted.contains("192.168.1.45"))
        assertFalse(redacted.contains("ABCD123456"))
        assertTrue(redacted.contains("[REDACTED]"))
        assertTrue(redacted.contains("[REDACTED_EMAIL]"))
        assertTrue(redacted.contains("[REDACTED_IP]"))
    }

    @Test
    fun logAnalyzer_parsesSeverityCategoryAndCautiousHint() {
        val parsed = LogAnalyzerEngine.parseLine("12-29 12:34:56.789 W/SELinux: avc: denied { read } for pid=123")
        assertEquals("12-29 12:34:56.789", parsed.timestamp)
        assertEquals(LogSeverity.WARN, parsed.severity)
        assertEquals(LogCategory.ROOT_SECURITY, parsed.category)
        assertNotNull(parsed.hint)
        assertFalse(parsed.hint!!.contains("definitely", ignoreCase = true))
    }

    @Test
    fun logAnalyzer_filtersByQuerySeverityAndCategory() {
        val lines = listOf(
            LogAnalyzerEngine.parseLine("12-29 01:00:00.000 E/Network: UnknownHostException api.test"),
            LogAnalyzerEngine.parseLine("12-29 01:00:01.000 I/System: boot complete")
        )
        val filtered = LogAnalyzerEngine.filter(lines, "dns", LogSeverity.ERROR, LogCategory.NETWORK)
        assertEquals(1, filtered.size)
        assertTrue(filtered.first().raw.contains("UnknownHostException"))
    }

    @Test
    fun benchmarks_roundTripsHistoryJsonAndFlagsMismatchedConditions() {
        val recA = BenchmarkRunRecord(
            id = "b1",
            timestampMs = 1000L,
            modeLabel = "Non-Root Mode",
            conditionSignature = "v1|std",
            deviceLabel = "Pixel Test",
            androidVersion = "14",
            sdkInt = 34,
            kernelVersion = "6.1.0",
            primaryAbi = "arm64-v8a",
            cpuCores = 8,
            totalRamMb = 8192L,
            overallScore = 500,
            overallKind = MeasurementKind.ESTIMATED,
            methodologyNote = "test",
            tests = listOf(
                BenchmarkTestResult("cpu_single", "CPU Single", "CPU", 120.5, "kOps/s", 200L, MeasurementKind.DIRECTLY_MEASURED, "ok")
            )
        )
        val recB = recA.copy(id = "b2", modeLabel = "Root Mode", sdkInt = 35)
        val json = TechnicianBenchmarksEngine.encodeHistoryJson(listOf(recA))
        val decoded = TechnicianBenchmarksEngine.decodeHistoryJson(json)
        assertEquals(1, decoded.size)
        assertEquals("b1", decoded.first().id)
        assertEquals(MeasurementKind.DIRECTLY_MEASURED, decoded.first().tests.first().measurementKind)
        val warning = TechnicianBenchmarksEngine.buildComparisonWarning(recA, recB)
        assertNotNull(warning)
        assertTrue(warning!!.contains("execution mode"))
        assertNull(TechnicianBenchmarksEngine.buildComparisonWarning(recA, recA))
    }

    @Test
    fun compatibilityChecker_neverMarksModelMatchAloneAsVerified() {
        val modelOnly = CompatibilityCheckerEngine.evaluateCustomResource(
            query = "recovery_SM-S911B.img",
            model = "SM-S911B",
            codename = "dm1q",
            product = "dm1qxxx",
            fingerprint = "samsung/dm1qxxx/dm1q:14/UP1A/1:user/release-keys",
            abi = "arm64-v8a",
            sdk = 34,
            kmi = "android14-5.15"
        )
        assertEquals(CompatibilityStatus.UNKNOWN, modelOnly.status)

        val wrongArch = CompatibilityCheckerEngine.evaluateCustomResource(
            query = "tool-dm1q-armeabi-v7a.zip",
            model = "SM-S911B",
            codename = "dm1q",
            product = "dm1qxxx",
            fingerprint = "fp",
            abi = "arm64-v8a",
            sdk = 34,
            kmi = "android14-5.15"
        )
        assertEquals(CompatibilityStatus.INCOMPATIBLE, wrongArch.status)

        val exactKmiAndCodename = CompatibilityCheckerEngine.evaluateCustomResource(
            query = "ksu-dm1q-android14-5.15.img",
            model = "SM-S911B",
            codename = "dm1q",
            product = "dm1qxxx",
            fingerprint = "fp",
            abi = "arm64-v8a",
            sdk = 34,
            kmi = "android14-5.15"
        )
        assertEquals(CompatibilityStatus.VERIFIED, exactKmiAndCodename.status)
    }

    @Test
    fun storageAnalyzer_classifiesCategoriesAndRespectsScanBudget() {
        assertEquals(StorageCategory.CACHE_TEMP, StorageAnalyzerEngine.classifyFile("foo.tmp", "/a/b/foo.tmp"))
        assertEquals(StorageCategory.CACHE_TEMP, StorageAnalyzerEngine.classifyFile("blob", "/data/cache/blob"))
        assertEquals(StorageCategory.ARCHIVES, StorageAnalyzerEngine.classifyFile("boot.img", "/sdcard/Download/boot.img"))
        assertEquals(StorageCategory.IMAGES, StorageAnalyzerEngine.classifyFile("photo.png", "/sdcard/DCIM/photo.png"))

        val tmpRoot = createTempDirectory("maestro_storage_test").toFile()
        try {
            File(tmpRoot, "a.txt").writeText("hello")
            File(tmpRoot, "b.txt").writeText("world!")
            File(tmpRoot, "c.txt").writeText("123456")
            val stats = StorageAnalyzerEngine.scanDirectoryBounded(tmpRoot, maxDepth = 2, remainingBudget = 2)
            assertTrue(stats.hitBudget)
            assertEquals(2, stats.entriesVisited)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun networkDiagnostics_distinguishesLocalVsInternetWithoutOverclaimingFault() {
        val offline = NetworkDiagnosticsEngine.buildConclusion(localConnected = false, internetValidated = false, anyInternetProbeOk = false)
        assertTrue(offline.contains("No active local network"))
        val blocked = NetworkDiagnosticsEngine.buildConclusion(localConnected = true, internetValidated = false, anyInternetProbeOk = false)
        assertTrue(blocked.contains("does not prove the network itself is faulty"))
    }

    @Test
    fun deviceHealth_and_appInspector_helpersWorkAccurately() {
        assertEquals("1d 2h 3m", DeviceHealthEngine.formatUptime((86_400L + 7_200L + 180L) * 1000L))
        val parsed = DeviceHealthEngine.parseCpuStatLine("cpu  100 50 50 800 100 0 0 0")
        assertEquals(1100L to 900L, parsed)

        val (req, granted) = AppInspectorEngine.extractPermissionSplit(
            names = arrayOf("android.permission.CAMERA", "android.permission.INTERNET"),
            flags = intArrayOf(0, android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED)
        )
        assertEquals(2, req.size)
        assertEquals(listOf("android.permission.INTERNET"), granted)

        val session = VerifiedShellSession(level = VerifiedPrivilegeLevel.SHIZUKU, uid = 2000)
        assertEquals("SHIZUKU (uid=2000)", session.displayBadge)
    }
}
