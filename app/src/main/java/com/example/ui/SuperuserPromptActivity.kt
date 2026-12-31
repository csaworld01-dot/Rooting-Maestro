package com.example.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.MaestroSuEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RootingMaestroTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Entry point launched directly by `maestrod` whenever an app calls `su`.
 *
 * Posts a high-priority interactive notification (Allow / Once / Deny) and
 * immediately finishes with no window overlay so root prompts work reliably
 * on Android 7.1.2 (API 25) Virtual Master VMs where translucent background
 * activities fail to appear. Falls back to the full dialog only when the user
 * taps the notification body or notifications are disabled.
 */
class SuperuserPromptActivity : ComponentActivity() {

    companion object {
        // Shared managed scope so preview enrichment survives immediate finish() without spawning raw threads.
        private val previewScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handlePromptIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePromptIntent(intent)
    }

    private fun handlePromptIntent(incomingIntent: Intent?) {
        val reqId = incomingIntent?.getStringExtra(SuperuserPromptNotifier.EXTRA_REQ_ID).orEmpty()
        val callerUid = incomingIntent?.getIntExtra(SuperuserPromptNotifier.EXTRA_CALLER_UID, -1) ?: -1
        val token = incomingIntent?.getStringExtra(SuperuserPromptNotifier.EXTRA_TOKEN).orEmpty()
        val showDialog = incomingIntent?.getBooleanExtra(SuperuserPromptNotifier.EXTRA_SHOW_DIALOG, false) ?: false

        // Activity is exported so maestrod can launch it via `am start`; reject malformed
        // or missing extras immediately. Real authorization is enforced by maestrod via
        // SO_PEERCRED + .prompt_token (chmod 0600).
        if (!SuperuserPromptNotifier.isValidRequest(reqId, callerUid, token)) {
            finish()
            return
        }

        val appCtx = applicationContext
        val engine = MaestroSuEngine(appCtx)
        val (pkgName, appName) = engine.resolveAppIdentity(callerUid)

        if (!showDialog) {
            val posted = SuperuserPromptNotifier.postPromptNotification(
                context = appCtx,
                reqId = reqId,
                callerUid = callerUid,
                token = token,
                appName = appName,
                packageName = pkgName,
                commandPreview = "Fetching command…"
            )
            if (posted) {
                // Enrich the notification silently with the exact command preview on a managed IO scope.
                previewScope.launch {
                    val cmd = withTimeoutOrNull(10_000L) {
                        MaestroSuEngine.fetchPromptCommandOverSocket(reqId, token)
                    } ?: "su root command"
                    if (SuperuserPromptNotifier.isRequestActive(reqId)) {
                        SuperuserPromptNotifier.postPromptNotification(
                            context = appCtx,
                            reqId = reqId,
                            callerUid = callerUid,
                            token = token,
                            appName = appName,
                            packageName = pkgName,
                            commandPreview = cmd,
                            onlyAlertOnce = true
                        )
                    }
                }

                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
                finish()
                return
            }
        }

        setContent {
            RootingMaestroTheme(darkPref = com.example.data.model.MaterialDarkPref.DARK) {
                SuperuserPromptDialogContent(
                    reqId = reqId,
                    token = token,
                    callerUid = callerUid,
                    appName = appName,
                    packageName = pkgName,
                    onDecide = { allow, rememberForever ->
                        SuperuserPromptNotifier.cancelPromptNotification(appCtx, reqId)
                        withContext(Dispatchers.IO) {
                            MaestroSuEngine.sendPromptDecisionOverSocket(
                                reqId = reqId,
                                allow = allow,
                                rememberForever = rememberForever,
                                token = token
                            )
                        }
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun SuperuserPromptDialogContent(
    reqId: String,
    token: String,
    callerUid: Int,
    appName: String,
    packageName: String,
    onDecide: suspend (Boolean, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var rememberForever by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var commandPreview by remember { mutableStateOf("Loading request…") }

    LaunchedEffect(reqId, token) {
        commandPreview = withContext(Dispatchers.IO) {
            MaestroSuEngine.fetchPromptCommandOverSocket(reqId, token)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.75f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("su_prompt_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = "Superuser Request",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rooting Maestro",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF10B981)
                        )
                        Text(
                            text = "Superuser Request",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$packageName  •  UID $callerUid",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "CMD: $commandPreview",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Remember Forever",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (rememberForever) "Save decision to Maestro policies.conf" else "Ask every time this app calls su",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = rememberForever,
                        onCheckedChange = { rememberForever = it },
                        enabled = !submitting,
                        modifier = Modifier.testTag("su_prompt_remember")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!submitting) {
                                submitting = true
                                scope.launch { onDecide(false, rememberForever) }
                            }
                        },
                        enabled = !submitting,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("su_prompt_deny")
                    ) {
                        Text("Deny", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (!submitting) {
                                submitting = true
                                scope.launch { onDecide(true, rememberForever) }
                            }
                        },
                        enabled = !submitting,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color(0xFF06281E)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("su_prompt_allow")
                    ) {
                        Spacer(Modifier.width(2.dp))
                        Text("Allow", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
