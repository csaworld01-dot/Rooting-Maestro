package com.example

import com.example.data.model.BackupBundle
import com.example.data.model.BackupChecklistPayload
import com.example.data.model.BackupFileManagerPayload
import com.example.data.model.BackupManifest
import com.example.data.model.BackupModuleEntry
import com.example.data.model.BackupScope
import com.example.data.model.BackupSecretLabPayload
import com.example.data.model.BackupSettingsPayload
import com.example.data.model.BackupSuPolicyEntry
import com.example.data.model.BackupUiState
import com.example.data.model.RestoreItemStatus
import com.example.data.repository.SurviveUninstallBackupEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SurviveUninstallBackupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleBundle(scope: BackupScope = BackupScope.ALL): BackupBundle {
        val fakeModBytes = createMiniModuleZip("demo_mod", "Demo Mod", "v1.2")
        val modHash = SurviveUninstallBackupEngine.sha256Hex(fakeModBytes)
        val modEntry = BackupModuleEntry(
            moduleId = "demo_mod",
            displayName = "Demo Mod",
            version = "v1.2",
            zipEntryPath = "modules/zips/demo_mod.zip",
            sha256Hex = modHash,
            sizeBytes = fakeModBytes.size.toLong(),
            isDisabled = false
        )
        return BackupBundle(
            manifest = BackupManifest(scope = scope),
            settings = BackupSettingsPayload(
                designModeId = "aptio_bios",
                darkPrefId = "light",
                selectedEngineId = "kernelsu",
                biosPaletteModeId = "ibm_green",
                biosScanlinesEnabled = false,
                setupDone = true,
                userRoleId = "technician",
                legacySuEnabled = true,
                apiCapOverride = 33,
                maestroGithubRepo = "owner/repo"
            ),
            checklist = BackupChecklistPayload(
                completedStepIds = setOf("step_backup", "step_unlock"),
                bookmarkedCommandIds = setOf("cmd_adb_devices")
            ),
            suPolicies = listOf(
                BackupSuPolicyEntry(
                    uid = 10200,
                    packageName = "com.example.tool",
                    appName = "Tool App",
                    decisionId = "allow",
                    rememberForever = true,
                    lastUpdatedMs = 1_700_000_000_000L
                )
            ),
            gameBoosterProfilesJson = """{"com.game.one":{"packageName":"com.game.one","appLabel":"Game One","profile":"max_fps"}}""",
            gameBoosterLogsJson = """[]""",
            fileManagerPrefs = BackupFileManagerPayload(
                homePath = "/storage/emulated/0",
                tabPaths = listOf("/storage/emulated/0", "/storage/emulated/0/Download"),
                activeTabIndex = 1,
                showHidden = true,
                sortMode = "SIZE",
                preferredBackend = "SHIZUKU",
                encryptionWarningSeen = true
            ),
            secretLab = BackupSecretLabPayload(
                devFlagUnlocked = true,
                biosPaletteModeId = "ibm_green",
                biosScanlinesEnabled = false
            ),
            modules = listOf(modEntry),
            moduleZipBytes = mapOf(modEntry.zipEntryPath to fakeModBytes)
        )
    }

    private fun createMiniModuleZip(id: String, name: String, version: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("module.prop"))
            zos.write("id=$id\nname=$name\nversion=$version\n".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    @Test
    fun fullBackup_roundTripPreservesAllSectionsAndModuleZip() {
        val original = sampleBundle(BackupScope.ALL)
        val zipBytes = SurviveUninstallBackupEngine.createBackupZipBytes(original, nowMs = 1_750_000_000_000L)

        val parsed = SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(zipBytes))
            .getOrThrow()

        assertEquals(BackupScope.ALL, parsed.manifest.scope)
        assertEquals(original.settings, parsed.settings)
        assertEquals(original.checklist, parsed.checklist)
        assertEquals(original.suPolicies, parsed.suPolicies)
        assertEquals(original.gameBoosterProfilesJson, parsed.gameBoosterProfilesJson)
        assertEquals(original.fileManagerPrefs, parsed.fileManagerPrefs)
        assertEquals(original.secretLab, parsed.secretLab)
        assertEquals(1, parsed.modules.size)
        assertArrayEquals(
            original.moduleZipBytes["modules/zips/demo_mod.zip"],
            parsed.moduleZipBytes["modules/zips/demo_mod.zip"]
        )

        val targetDir = tempFolder.newFolder("restored_mods")
        val moduleItems = SurviveUninstallBackupEngine.restoreModulesToDir(
            targetDir,
            parsed.modules,
            parsed.moduleZipBytes
        )
        assertEquals(1, moduleItems.size)
        assertEquals(RestoreItemStatus.VERIFIED, moduleItems.first().status)
        assertTrue(File(targetDir, "demo_mod.zip").exists())

        val report = SurviveUninstallBackupEngine.buildRestoreVerificationReport(
            sourceName = "test.maestro-backup.zip",
            expected = parsed,
            actualSettings = parsed.settings,
            actualChecklist = parsed.checklist,
            actualSuPoliciesCount = parsed.suPolicies?.size,
            actualFileManager = parsed.fileManagerPrefs,
            actualSecretLab = parsed.secretLab,
            actualGbProfilesJson = parsed.gameBoosterProfilesJson,
            moduleItems = moduleItems
        )
        assertTrue(report.success)
        assertEquals(0, report.failedCount)
        assertEquals("Restored 1 modules, 15 settings, 1 profiles - 0 failed", report.summaryHeadline)
    }

    @Test
    fun separateExports_onlyIncludeRequestedScope() {
        val base = sampleBundle()

        val modsZip = SurviveUninstallBackupEngine.createBackupZipBytes(
            base.copy(manifest = BackupManifest(scope = BackupScope.MODULES))
        )
        val modsParsed = SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(modsZip)).getOrThrow()
        assertEquals(BackupScope.MODULES, modsParsed.manifest.scope)
        assertEquals(1, modsParsed.modules.size)
        assertNull(modsParsed.settings)
        assertNull(modsParsed.gameBoosterProfilesJson)

        val settingsZip = SurviveUninstallBackupEngine.createBackupZipBytes(
            base.copy(manifest = BackupManifest(scope = BackupScope.SETTINGS))
        )
        val settingsParsed = SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(settingsZip)).getOrThrow()
        assertEquals(BackupScope.SETTINGS, settingsParsed.manifest.scope)
        assertNotNull(settingsParsed.settings)
        assertTrue(settingsParsed.modules.isEmpty())
        assertNull(settingsParsed.gameBoosterProfilesJson)

        val gbZip = SurviveUninstallBackupEngine.createBackupZipBytes(
            base.copy(manifest = BackupManifest(scope = BackupScope.GAME_BOOSTER))
        )
        val gbParsed = SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(gbZip)).getOrThrow()
        assertEquals(BackupScope.GAME_BOOSTER, gbParsed.manifest.scope)
        assertNotNull(gbParsed.gameBoosterProfilesJson)
        assertNull(gbParsed.settings)
        assertTrue(gbParsed.modules.isEmpty())
    }

    @Test
    fun autoBackup_keepsOnlyNewestThreeArchives() {
        val dir = tempFolder.newFolder("auto_backups")
        val payload = "backup-data".toByteArray(Charsets.UTF_8)
        val baseTime = 1_750_000_000_000L

        val createdNames = mutableListOf<String>()
        for (i in 0 until 5) {
            val (file, remaining) = SurviveUninstallBackupEngine.writeAutoBackupAndPrune(
                targetDir = dir,
                zipBytes = payload,
                nowMs = baseTime + (i * 10_000L),
                maxKeep = 3
            )
            createdNames.add(file.name)
            assertTrue(remaining <= 3)
        }

        val left = dir.listFiles().orEmpty().map { it.name }.sorted()
        assertEquals(3, left.size)
        assertEquals(createdNames.takeLast(3).sorted(), left)
        assertFalse(left.contains(createdNames[0]))
        assertFalse(left.contains(createdNames[1]))
    }

    @Test
    fun failedImport_rejectsCorruptTamperedAndZipSlipArchives() {
        // 1. Corrupt non-zip bytes
        val corrupt = SurviveUninstallBackupEngine.parseAndValidateBackupZip(
            ByteArrayInputStream("not-a-zip".toByteArray())
        )
        assertTrue(corrupt.isFailure)

        // 2. Missing manifest.json
        val noManifest = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("settings.json"))
                zos.write("{}".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        assertTrue(SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(noManifest)).isFailure)

        // 3. Zip-Slip path traversal entry
        val zipSlip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("../evil.txt"))
                zos.write("pwn".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        assertTrue(SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(zipSlip)).isFailure)

        // 4. Tampered payload (SHA-256 checksum mismatch)
        val validZip = SurviveUninstallBackupEngine.createBackupZipBytes(sampleBundle(BackupScope.SETTINGS))
        val tamperedZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                ZipInputStream(ByteArrayInputStream(validZip)).use { zis ->
                    while (true) {
                        val e = zis.nextEntry ?: break
                        val data = zis.readBytes()
                        zos.putNextEntry(ZipEntry(e.name))
                        if (e.name == "settings.json") {
                            zos.write(String(data, Charsets.UTF_8).replace("aptio_bios", "material3").toByteArray())
                        } else {
                            zos.write(data)
                        }
                        zos.closeEntry()
                    }
                }
            }
        }.toByteArray()
        val tamperedRes = SurviveUninstallBackupEngine.parseAndValidateBackupZip(ByteArrayInputStream(tamperedZip))
        assertTrue(tamperedRes.isFailure)
        assertTrue(tamperedRes.exceptionOrNull()?.message?.contains("Checksum", ignoreCase = true) == true)
    }

    @Test
    fun restoreVerification_reportsFailedItemsWhenValuesMismatch() {
        val expected = sampleBundle(BackupScope.SETTINGS)
        val mismatchedSettings = expected.settings?.copy(designModeId = "material3")
        val report = SurviveUninstallBackupEngine.buildRestoreVerificationReport(
            sourceName = "mismatch.maestro-backup.zip",
            expected = expected,
            actualSettings = mismatchedSettings,
            actualChecklist = expected.checklist,
            actualSuPoliciesCount = expected.suPolicies?.size,
            actualFileManager = expected.fileManagerPrefs,
            actualSecretLab = expected.secretLab,
            actualGbProfilesJson = expected.gameBoosterProfilesJson,
            moduleItems = emptyList()
        )
        assertFalse(report.success)
        assertEquals(1, report.failedCount)
        assertEquals("Design Mode", report.failedItems.first().name)
        assertTrue(report.summaryHeadline.contains("1 failed"))
    }

    @Test
    fun sevenDayReminder_triggersOnlyWhenOlderThanSevenDaysOrNeverExported() {
        val now = 1_750_000_000_000L
        val sixDaysAgo = now - (6L * 24L * 60L * 60L * 1000L)
        val eightDaysAgo = now - (8L * 24L * 60L * 60L * 1000L)

        assertTrue(BackupUiState(lastManualExportMs = 0L).shouldShowSevenDayReminder(now))
        assertEquals("Backup is 7 days old - Export now?", BackupUiState(lastManualExportMs = 0L).reminderText(now))
        assertFalse(BackupUiState(lastManualExportMs = sixDaysAgo).shouldShowSevenDayReminder(now))
        assertTrue(BackupUiState(lastManualExportMs = eightDaysAgo).shouldShowSevenDayReminder(now))
        assertTrue(BackupUiState(lastManualExportMs = eightDaysAgo).reminderText(now).contains("Export now?"))
    }
}
