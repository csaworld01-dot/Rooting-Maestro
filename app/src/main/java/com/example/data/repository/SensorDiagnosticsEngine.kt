package com.example.data.repository

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import java.util.Locale

data class CoreSensorSlot(
    val keyName: String,
    val sensorType: Int,
    val available: Boolean,
    val sensorName: String?,
    val vendor: String?,
    val maxRange: Float?,
    val resolution: Float?,
    val powerMa: Float?
)

data class SensorInventoryEntry(
    val sensorType: Int,
    val typeLabel: String,
    val name: String,
    val vendor: String,
    val maxRange: Float,
    val resolution: Float,
    val powerMa: Float,
    val minDelayUs: Int = 0,
    val isWakeUp: Boolean = false,
    val reportingModeLabel: String = "Continuous"
)

data class SensorInventoryReport(
    val coreSlots: List<CoreSensorSlot>,
    val allSensors: List<SensorInventoryEntry>,
    val totalCount: Int
)

/**
 * Hardware Sensor Inventory & formatting helpers using Android [SensorManager].
 * Live listeners are registered/unregistered in UI via DisposableEffect/lifecycle.
 */
object SensorDiagnosticsEngine {

    private val CORE_SENSORS = listOf(
        "Accelerometer" to Sensor.TYPE_ACCELEROMETER,
        "Gyroscope" to Sensor.TYPE_GYROSCOPE,
        "Proximity" to Sensor.TYPE_PROXIMITY,
        "Ambient Light" to Sensor.TYPE_LIGHT,
        "Magnetometer" to Sensor.TYPE_MAGNETIC_FIELD,
        "Barometer" to Sensor.TYPE_PRESSURE
    )

    fun inspectInventory(context: Context): SensorInventoryReport {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return SensorInventoryReport(
                coreSlots = CORE_SENSORS.map { (name, type) ->
                    CoreSensorSlot(name, type, false, null, null, null, null, null)
                },
                allSensors = emptyList(),
                totalCount = 0
            )

        val coreSlots = CORE_SENSORS.map { (label, type) ->
            val s = runCatching { sm.getDefaultSensor(type) }.getOrNull()
            CoreSensorSlot(
                keyName = label,
                sensorType = type,
                available = s != null,
                sensorName = s?.name,
                vendor = s?.vendor,
                maxRange = s?.maximumRange,
                resolution = s?.resolution,
                powerMa = s?.power
            )
        }

        val all = runCatching { sm.getSensorList(Sensor.TYPE_ALL) }.getOrDefault(emptyList())
            .map { s ->
                SensorInventoryEntry(
                    sensorType = s.type,
                    typeLabel = sensorTypeLabel(s.type, s.stringType),
                    name = s.name ?: "Unnamed Sensor",
                    vendor = s.vendor ?: "Unknown Vendor",
                    maxRange = s.maximumRange,
                    resolution = s.resolution,
                    powerMa = s.power,
                    minDelayUs = s.minDelay,
                    isWakeUp = s.isWakeUpSensor,
                    reportingModeLabel = when (s.reportingMode) {
                        Sensor.REPORTING_MODE_CONTINUOUS -> "Continuous"
                        Sensor.REPORTING_MODE_ON_CHANGE -> "On-Change"
                        Sensor.REPORTING_MODE_ONE_SHOT -> "One-Shot"
                        Sensor.REPORTING_MODE_SPECIAL_TRIGGER -> "Special Trigger"
                        else -> "Unknown"
                    }
                )
            }.sortedBy { it.typeLabel.lowercase(Locale.US) }

        return SensorInventoryReport(
            coreSlots = coreSlots,
            allSensors = all,
            totalCount = all.size
        )
    }

    fun accuracyLabel(accuracy: Int): String = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High"
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium"
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Low"
        SensorManager.SENSOR_STATUS_UNRELIABLE -> "Unreliable"
        SensorManager.SENSOR_STATUS_NO_CONTACT -> "No Contact"
        else -> "Unknown"
    }

    fun formatReadings(values: FloatArray?): String {
        if (values == null || values.isEmpty()) return "Waiting for sensor event..."
        return values.take(4).mapIndexed { i, v ->
            val axis = when (i) {
                0 -> "x"
                1 -> "y"
                2 -> "z"
                else -> "v$i"
            }
            String.format(Locale.US, "%s=%.3f", axis, v)
        }.joinToString("  •  ")
    }

    private fun sensorTypeLabel(type: Int, fallback: String?): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_LIGHT -> "Ambient Light"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Accel"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Ambient Temp"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Humidity"
        else -> fallback?.substringAfterLast('.')?.replace('_', ' ')
            ?.replaceFirstChar { it.titlecase(Locale.US) } ?: "Sensor Type $type"
    }
}
