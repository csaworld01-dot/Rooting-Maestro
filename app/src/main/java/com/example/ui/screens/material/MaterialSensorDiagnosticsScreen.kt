package com.example.ui.screens.material

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.repository.SensorDiagnosticsEngine
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun MaterialSensorDiagnosticsScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sensorManager = remember {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val inventory = remember { SensorDiagnosticsEngine.inspectInventory(context) }

    var activeSensorType by remember { mutableStateOf<Int?>(null) }
    var activeSensorName by remember { mutableStateOf<String?>(null) }
    var liveValues by remember { mutableStateOf<FloatArray?>(null) }
    var liveAccuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_NO_CONTACT) }

    // Cleanly register/unregister sensor listener and stop when leaving screen or pausing app
    DisposableEffect(activeSensorType, lifecycleOwner) {
        val type = activeSensorType
        val sensor = if (type != null) sensorManager?.getDefaultSensor(type) else null
        var registered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event?.values != null) {
                    liveValues = event.values.copyOf()
                    liveAccuracy = event.accuracy
                }
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {
                liveAccuracy = accuracy
            }
        }

        fun register() {
            if (sensor != null && !registered && sensorManager != null) {
                registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        fun unregister() {
            if (registered && sensorManager != null) {
                runCatching { sensorManager.unregisterListener(listener) }
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sensor Diagnostics", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${inventory.totalCount} hardware/virtual sensor(s) reported by SensorManager. Listeners stop automatically when inactive.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            activeSensorType?.let {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("sensor_live_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Live: ${activeSensorName ?: "Sensor"}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                OutlinedButton(
                                    onClick = {
                                        activeSensorType = null
                                        activeSensorName = null
                                        liveValues = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("sensor_stop_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = "Stop sensor test", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                            Text(
                                text = SensorDiagnosticsEngine.formatReadings(liveValues),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Accuracy: ${SensorDiagnosticsEngine.accuracyLabel(liveAccuracy)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Text("Core Hardware Sensors", style = MaterialTheme.typography.titleMedium) }
            items(inventory.coreSlots, key = { it.keyName }) { slot ->
                val isTesting = activeSensorType == slot.sensorType
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.dp,
                        if (isTesting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Sensors,
                                contentDescription = null,
                                tint = if (slot.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(slot.keyName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (slot.available) "${slot.sensorName} • ${slot.vendor}"
                                    else "Unsupported / not present on this device",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (slot.available) {
                            Button(
                                onClick = {
                                    if (isTesting) {
                                        activeSensorType = null
                                        activeSensorName = null
                                        liveValues = null
                                    } else {
                                        liveValues = null
                                        liveAccuracy = SensorManager.SENSOR_STATUS_NO_CONTACT
                                        activeSensorType = slot.sensorType
                                        activeSensorName = slot.keyName
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("sensor_test_${slot.sensorType}")
                            ) {
                                Text(if (isTesting) "Stop" else "Test")
                            }
                        } else {
                            Text(
                                "N/A",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (inventory.allSensors.isNotEmpty()) {
                item { Text("Full Sensor Inventory (${inventory.allSensors.size})", style = MaterialTheme.typography.titleMedium) }
                items(inventory.allSensors) { entry ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${entry.typeLabel} — ${entry.name}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Vendor: ${entry.vendor} • ${entry.reportingModeLabel} • WakeUp: ${if (entry.isWakeUp) "Yes" else "No"} • Range: ${entry.maxRange} • Res: ${entry.resolution} • ${entry.powerMa} mA • MinDelay: ${entry.minDelayUs} µs",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
