package com.example

import com.example.data.model.RootPhase
import com.example.data.repository.BootloopStage
import com.example.data.repository.BootloopStopperConfig
import com.example.data.repository.BootloopStopperManager
import com.example.data.repository.GuideContentRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BootloopStopperAndFastbootGuideTest {

    @Test
    fun evaluateStage_follows4_8_12Escalation() {
        val cfg = BootloopStopperConfig()
        assertEquals(BootloopStage.HEALTHY, BootloopStopperManager.evaluateStage(0, cfg))
        assertEquals(BootloopStage.HEALTHY, BootloopStopperManager.evaluateStage(3, cfg))
        assertEquals(BootloopStage.DISABLE_MODULES, BootloopStopperManager.evaluateStage(4, cfg))
        assertEquals(BootloopStage.DISABLE_MODULES, BootloopStopperManager.evaluateStage(7, cfg))
        assertEquals(BootloopStage.DISABLE_MODIFICATIONS, BootloopStopperManager.evaluateStage(8, cfg))
        assertEquals(BootloopStage.DISABLE_MODIFICATIONS, BootloopStopperManager.evaluateStage(11, cfg))
        assertEquals(BootloopStage.REBOOT_FASTBOOT, BootloopStopperManager.evaluateStage(12, cfg))
        assertEquals(BootloopStage.REBOOT_FASTBOOT, BootloopStopperManager.evaluateStage(20, cfg))
    }

    @Test
    fun generateScripts_containAllStagesAndProtectSelf() {
        val cfg = BootloopStopperConfig(disableModulesAfter = 4, disableModsAfter = 8, fastbootAfter = 12, healthyBootSettleSec = 30)
        val postFs = BootloopStopperManager.generatePostFsDataScript(cfg)
        assertTrue(postFs.contains("S1=4"))
        assertTrue(postFs.contains("S2=8"))
        assertTrue(postFs.contains("S3=12"))
        assertTrue(postFs.contains("05-maestro-bootloop-stopper.sh"))
        assertTrue(postFs.contains("reboot bootloader"))
        assertTrue(postFs.contains("/data/adb/modules"))
        assertTrue(postFs.contains("/data/adb/maestro/modules"))

        val reset = BootloopStopperManager.generateBootResetScript(cfg)
        assertTrue(reset.contains("sys.boot_completed"))
        assertTrue(reset.contains("SETTLE_SEC=30"))
        assertTrue(reset.contains("echo \"0\""))
    }

    @Test
    fun fastbootGuide_presentInGuideTabRepository() {
        val fbSteps = GuideContentRepository.guideSteps.filter { it.phase == RootPhase.FASTBOOT }
        assertEquals(4, fbSteps.size)
        assertTrue(fbSteps.any { it.id == "step_fb_enter" })
        assertTrue(fbSteps.any { it.id == "step_fb_diagnose" })
        assertTrue(fbSteps.any { it.id == "step_fb_recover" })
        assertTrue(fbSteps.any { it.id == "step_fb_slots" })

        val tailored = GuideContentRepository.fastbootGuideSteps("Pixel 8", "init_boot.img", "Power + Volume Down")
        assertTrue(tailored.any { it.summary.contains("Pixel 8") })
        assertTrue(tailored.any { step -> step.commands.any { it.command.contains("fastboot flash init_boot init_boot.img") } })
    }
}
