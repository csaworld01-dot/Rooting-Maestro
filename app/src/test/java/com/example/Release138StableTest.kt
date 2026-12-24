package com.example

import com.example.data.model.SuPolicyDecision
import com.example.data.repository.AndroidApiCompatEngine
import com.example.data.repository.ApiFeatureState
import com.example.data.repository.AppAuditFilter
import com.example.data.repository.AuditedAppEntry
import com.example.data.repository.DiffKind
import com.example.data.repository.RootAppAuditor
import com.example.data.repository.SnapshotModuleEntry
import com.example.data.repository.SystemSnapshot
import com.example.data.repository.SystemSnapshotEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Release138StableTest {

    @Test
    fun apiCompatEngine_capsAndroid712At25AndAllowsLowerOverrideOnNewerOs() {
        // Android 7.1.2 (SDK 25): even if override requests 33, max effective API stays 25
        assertEquals(25, AndroidApiCompatEngine.effectiveApi(deviceSdk = 25, capOverride = 0))
        assertEquals(25, AndroidApiCompatEngine.effectiveApi(deviceSdk = 25, capOverride = 33))
        assertEquals(24, AndroidApiCompatEngine.effectiveApi(deviceSdk = 25, capOverride = 24))

        val nougatProfile = AndroidApiCompatEngine.inspectProfile(
            deviceSdk = 25,
            deviceRelease = "7.1.2",
            capOverride = 0
        )
        assertEquals(25, nougatProfile.effectiveMaxApi)
        assertFalse(nougatProfile.isManuallyCapped)
        val notifChannel = nougatProfile.capabilities.first { it.id == "notif_channel" }
        assertEquals(ApiFeatureState.UNSUPPORTED, notifChannel.state)
        assertTrue(notifChannel.activeBehavior.contains("PRIORITY_MAX"))

        // Android 14 (SDK 34) capped to API 25 -> newer features become CAPPED
        val cappedProfile = AndroidApiCompatEngine.inspectProfile(
            deviceSdk = 34,
            deviceRelease = "14",
            capOverride = 25
        )
        assertEquals(25, cappedProfile.effectiveMaxApi)
        assertTrue(cappedProfile.isManuallyCapped)
        val cappedNotif = cappedProfile.capabilities.first { it.id == "notif_channel" }
        val cappedPkgFlags = cappedProfile.capabilities.first { it.id == "pkg_flags" }
        assertEquals(ApiFeatureState.CAPPED, cappedNotif.state)
        assertEquals(ApiFeatureState.CAPPED, cappedPkgFlags.state)
    }

    @Test
    fun systemSnapshotEngine_roundTripsJsonAndDiffsChangesAccurately() {
        val before = SystemSnapshot(
            id = "snap_1",
            label = "Baseline",
            timestampMs = 1_700_000_000_000L,
            androidRelease = "7.1.2",
            sdkInt = 25,
            effectiveApi = 25,
            deviceModel = "VM Device",
            deviceCode = "vm_arm64",
            activeSlot = "A-only",
            selinuxMode = "Permissive",
            kernelRelease = "4.9.112",
            securityPatch = "2018-01-01",
            buildFingerprint = "fp1",
            rooted = true,
            suProvider = "maestro-su",
            modules = listOf(
                SnapshotModuleEntry("mod_a", "Mod A", "1.0", enabled = true),
                SnapshotModuleEntry("mod_b", "Mod B", "2.0", enabled = true)
            ),
            suPaths = listOf("/data/adb/maestro/bin/maestro-su")
        )

        val roundTripped = SystemSnapshotEngine.fromJson(SystemSnapshotEngine.toJson(before))
        assertEquals(before, roundTripped)

        val after = before.copy(
            id = "snap_2",
            label = "After Flash",
            selinuxMode = "Enforcing",
            modules = listOf(
                SnapshotModuleEntry("mod_a", "Mod A", "1.0", enabled = false),
                SnapshotModuleEntry("mod_c", "Mod C", "3.0", enabled = true)
            ),
            suPaths = listOf("/data/adb/maestro/bin/maestro-su", "/sbin/su")
        )

        val diffs = SystemSnapshotEngine.diffSnapshots(before, after)
        assertTrue(diffs.any { it.field == "SELinux Mode" && it.kind == DiffKind.CHANGED })
        assertTrue(diffs.any { it.field == "Module: Mod A" && it.kind == DiffKind.CHANGED })
        assertTrue(diffs.any { it.field == "Module: Mod B" && it.kind == DiffKind.REMOVED })
        assertTrue(diffs.any { it.field == "Module: Mod C" && it.kind == DiffKind.ADDED })
        assertTrue(diffs.any { it.field == "su Binary" && it.kind == DiffKind.ADDED && it.after == "/sbin/su" })
    }

    @Test
    fun rootAppAuditor_scoresRiskAndFiltersApps() {
        val (highScore, highFlags) = RootAppAuditor.scoreRisk(
            requestedPermissions = listOf(
                "android.permission.REQUEST_INSTALL_PACKAGES",
                "android.permission.SYSTEM_ALERT_WINDOW"
            ),
            isDebuggable = true,
            isSideloaded = true,
            suDecision = SuPolicyDecision.ALLOW
        )
        assertTrue(highScore >= 6)
        assertTrue(highFlags.contains("DEBUGGABLE"))
        assertTrue(highFlags.contains("SIDELOADED"))
        assertTrue(highFlags.contains("ROOT ALLOWED"))

        val apps = listOf(
            AuditedAppEntry("com.root.tool", "Root Tool", 10100, "1.0", highScore, highFlags, true, true, null, SuPolicyDecision.ALLOW),
            AuditedAppEntry("com.safe.app", "Safe App", 10101, "2.0", 0, emptyList(), false, false, "com.android.vending", null)
        )
        assertEquals(1, RootAppAuditor.filterApps(apps, "", AppAuditFilter.HIGH_RISK).size)
        assertEquals(1, RootAppAuditor.filterApps(apps, "", AppAuditFilter.SUPERUSER).size)
        assertEquals(1, RootAppAuditor.filterApps(apps, "", AppAuditFilter.DEBUGGABLE).size)
        assertEquals(1, RootAppAuditor.filterApps(apps, "", AppAuditFilter.SIDELOADED).size)
        assertEquals(1, RootAppAuditor.filterApps(apps, "safe", AppAuditFilter.ALL).size)
    }
}
