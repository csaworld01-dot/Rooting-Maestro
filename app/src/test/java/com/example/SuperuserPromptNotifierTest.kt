package com.example

import com.example.ui.SuperuserPromptNotifier
import com.example.ui.SuperuserPromptReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuperuserPromptNotifierTest {

    @Test
    fun isValidRequest_acceptsValidIdsAndTokensAndRejectsMalformed() {
        val validToken = "a1b2c3d4e5f6g7h8"
        assertTrue(SuperuserPromptNotifier.isValidRequest("r_10123_456_99999", 10123, validToken))
        assertFalse(SuperuserPromptNotifier.isValidRequest("", 10123, validToken))
        assertFalse(SuperuserPromptNotifier.isValidRequest("../escape", 10123, validToken))
        assertFalse(SuperuserPromptNotifier.isValidRequest("r_123", -1, validToken))
        assertFalse(SuperuserPromptNotifier.isValidRequest("r_123", 10123, "short"))
    }

    @Test
    fun notificationIdAndRequestCodes_arePositiveAndDistinct() {
        val id1 = SuperuserPromptNotifier.notificationIdFor("r_1001_1_1")
        val id2 = SuperuserPromptNotifier.notificationIdFor("r_1002_2_2")
        assertTrue(id1 >= 10_000)
        assertTrue(id2 >= 10_000)
        assertNotEquals(id1, id2)

        val slots = (0..4).map { SuperuserPromptNotifier.pendingIntentRequestCode(id1, it) }.toSet()
        assertEquals(5, slots.size)
        assertTrue(slots.all { it > 0 })
    }

    @Test
    fun resolveActionDecision_mapsAllNotificationActions() {
        assertEquals(true to true, SuperuserPromptReceiver.resolveActionDecision(SuperuserPromptNotifier.ACTION_ALLOW_FOREVER))
        assertEquals(true to false, SuperuserPromptReceiver.resolveActionDecision(SuperuserPromptNotifier.ACTION_ALLOW_ONCE))
        assertEquals(false to false, SuperuserPromptReceiver.resolveActionDecision(SuperuserPromptNotifier.ACTION_DENY))
        assertEquals(false to false, SuperuserPromptReceiver.resolveActionDecision(SuperuserPromptNotifier.ACTION_DISMISS))
        assertNull(SuperuserPromptReceiver.resolveActionDecision("com.example.UNKNOWN"))
        assertNull(SuperuserPromptReceiver.resolveActionDecision(null))
    }
}
