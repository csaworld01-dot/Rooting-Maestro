package com.example.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.example.data.repository.MaestroSuEngine

/**
 * Handles Allow (Remember Forever), Allow Once, Deny, and Dismiss actions
 * tapped directly from the Superuser request notification.
 *
 * Non-exported so only this app's PendingIntents can deliver decisions;
 * real authorization is still enforced by `maestrod` via SO_PEERCRED + .prompt_token.
 */
class SuperuserPromptReceiver : BroadcastReceiver() {

    companion object {
        fun resolveActionDecision(action: String?): Pair<Boolean, Boolean>? = when (action) {
            SuperuserPromptNotifier.ACTION_ALLOW_FOREVER -> true to true
            SuperuserPromptNotifier.ACTION_ALLOW_ONCE -> true to false
            SuperuserPromptNotifier.ACTION_DENY -> false to false
            SuperuserPromptNotifier.ACTION_DISMISS -> false to false
            else -> null
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val decision = resolveActionDecision(intent.action) ?: return
        val reqId = intent.getStringExtra(SuperuserPromptNotifier.EXTRA_REQ_ID).orEmpty()
        val callerUid = intent.getIntExtra(SuperuserPromptNotifier.EXTRA_CALLER_UID, -1)
        val token = intent.getStringExtra(SuperuserPromptNotifier.EXTRA_TOKEN).orEmpty()
        val appName = intent.getStringExtra(SuperuserPromptNotifier.EXTRA_APP_NAME)
            .orEmpty()
            .ifBlank { "UID $callerUid" }

        if (!SuperuserPromptNotifier.isValidRequest(reqId, callerUid, token)) return

        val appCtx = context.applicationContext
        SuperuserPromptNotifier.cancelPromptNotification(appCtx, reqId)

        val (allow, rememberForever) = decision
        val showToast = intent.action != SuperuserPromptNotifier.ACTION_DISMISS
        val pendingResult = goAsync()

        Thread({
            try {
                val (ok, _) = MaestroSuEngine.sendPromptDecisionOverSocket(
                    reqId = reqId,
                    allow = allow,
                    rememberForever = rememberForever,
                    token = token
                )
                if (showToast) {
                    val label = when {
                        !ok -> "Failed to reach maestrod for $appName"
                        allow && rememberForever -> "Granted root forever: $appName"
                        allow -> "Granted root once: $appName"
                        else -> "Denied root: $appName"
                    }
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(appCtx, label, Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }, "maestro-su-notify-reply").start()
    }
}
