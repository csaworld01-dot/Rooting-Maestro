package com.example.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.repository.AndroidApiCompatEngine
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Posts high-priority interactive Superuser request notifications compatible
 * with Android 7.1.2 (API 25, including Virtual Master VMs) through modern Android.
 *
 * Replaces the translucent modal popup on launch so root prompts never get
 * stuck or dropped when a VM or window manager blocks background overlays.
 */
object SuperuserPromptNotifier {

    const val CHANNEL_ID = "maestro_superuser_prompts"
    const val CHANNEL_NAME = "Superuser Root Prompts"

    const val EXTRA_REQ_ID = "req_id"
    const val EXTRA_CALLER_UID = "caller_uid"
    const val EXTRA_TOKEN = "token"
    const val EXTRA_SHOW_DIALOG = "show_dialog"
    const val EXTRA_APP_NAME = "app_name"

    const val ACTION_ALLOW_FOREVER = "com.example.action.SU_ALLOW_FOREVER"
    const val ACTION_ALLOW_ONCE = "com.example.action.SU_ALLOW_ONCE"
    const val ACTION_DENY = "com.example.action.SU_DENY"
    const val ACTION_DISMISS = "com.example.action.SU_DISMISS"

    private const val PROMPT_TIMEOUT_MS = 60_000L
    private const val ACCENT_COLOR_EMERALD = 0xFF10B981.toInt()
    private val SAFE_REQ_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,96}$")
    private val activeReqIds: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
    private val notifLock = Any()

    fun isRequestActive(reqId: String): Boolean = activeReqIds.contains(reqId)

    fun isValidRequest(reqId: String, callerUid: Int, token: String): Boolean =
        SAFE_REQ_ID_REGEX.matches(reqId) && token.length >= 16 && callerUid >= 0

    fun notificationIdFor(reqId: String): Int =
        10_000 + (reqId.hashCode() and 0x007FFFFF)

    fun pendingIntentRequestCode(notifId: Int, slot: Int): Int =
        (notifId * 10) + slot

    fun ensureChannel(context: Context) {
        if (AndroidApiCompatEngine.useNotificationChannels() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Interactive Allow / Deny alerts when an app requests root access via maestro-su."
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        if (AndroidApiCompatEngine.usePostNotificationsRuntime() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun postPromptNotification(
        context: Context,
        reqId: String,
        callerUid: Int,
        token: String,
        appName: String,
        packageName: String,
        commandPreview: String,
        onlyAlertOnce: Boolean = false
    ): Boolean {
        if (onlyAlertOnce) {
            synchronized(notifLock) {
                if (!activeReqIds.contains(reqId)) return false
            }
        }
        if (!canPostNotifications(context)) return false
        ensureChannel(context)
        if (!onlyAlertOnce) {
            synchronized(notifLock) { activeReqIds.add(reqId) }
        }

        val notifId = notificationIdFor(reqId)
        val safeCmd = commandPreview.trim().ifBlank { "su root command" }.take(240)
        val baseFlags = if (AndroidApiCompatEngine.useImmutablePendingIntent() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val allowForeverIntent = buildActionPendingIntent(
            context, notifId, 1, ACTION_ALLOW_FOREVER, reqId, callerUid, token, appName, baseFlags
        )
        val allowOnceIntent = buildActionPendingIntent(
            context, notifId, 2, ACTION_ALLOW_ONCE, reqId, callerUid, token, appName, baseFlags
        )
        val denyIntent = buildActionPendingIntent(
            context, notifId, 3, ACTION_DENY, reqId, callerUid, token, appName, baseFlags
        )
        val dismissIntent = buildActionPendingIntent(
            context, notifId, 4, ACTION_DISMISS, reqId, callerUid, token, appName, baseFlags
        )

        val dialogIntent = Intent(context, SuperuserPromptActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REQ_ID, reqId)
            putExtra(EXTRA_CALLER_UID, callerUid)
            putExtra(EXTRA_TOKEN, token)
            putExtra(EXTRA_SHOW_DIALOG, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            pendingIntentRequestCode(notifId, 0),
            dialogIntent,
            baseFlags
        )

        val expandedText = buildString {
            append("$appName ($packageName) • UID $callerUid\n")
            append("CMD: $safeCmd\n")
            append("Tap Allow (Remember), Once, or Deny. Tap here for full dialog.")
        }

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_su_shield)
            .setColor(ACCENT_COLOR_EMERALD)
            .setContentTitle("Superuser Request")
            .setContentText("Unlock device to review and approve root access.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_su_shield)
            .setColor(ACCENT_COLOR_EMERALD)
            .setContentTitle("Root Request: $appName")
            .setContentText("UID $callerUid • $safeCmd")
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(longArrayOf(0L, 120L, 80L, 120L))
            .setOnlyAlertOnce(onlyAlertOnce)
            .setAutoCancel(false)
            .apply {
                if (AndroidApiCompatEngine.useNotificationTimeout()) {
                    setTimeoutAfter(PROMPT_TIMEOUT_MS)
                }
            }
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(dismissIntent)
            .addAction(0, "Allow", allowForeverIntent)
            .addAction(0, "Once", allowOnceIntent)
            .addAction(0, "Deny", denyIntent)
            .build()

        return synchronized(notifLock) {
            if (onlyAlertOnce && !activeReqIds.contains(reqId)) {
                return@synchronized false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return@synchronized false
            }
            try {
                NotificationManagerCompat.from(context).notify(notifId, notification)
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }

    fun cancelPromptNotification(context: Context, reqId: String) {
        synchronized(notifLock) {
            activeReqIds.remove(reqId)
            NotificationManagerCompat.from(context).cancel(notificationIdFor(reqId))
        }
    }

    private fun buildActionPendingIntent(
        context: Context,
        notifId: Int,
        slot: Int,
        action: String,
        reqId: String,
        callerUid: Int,
        token: String,
        appName: String,
        flags: Int
    ): PendingIntent {
        val intent = Intent(context, SuperuserPromptReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_REQ_ID, reqId)
            putExtra(EXTRA_CALLER_UID, callerUid)
            putExtra(EXTRA_TOKEN, token)
            putExtra(EXTRA_APP_NAME, appName)
        }
        return PendingIntent.getBroadcast(
            context,
            pendingIntentRequestCode(notifId, slot),
            intent,
            flags
        )
    }
}
