package com.example.data.repository

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.view.InputDevice
import com.example.data.model.DiagnosticCheckStatus
import java.util.Locale

data class UsbDeviceSummary(
    val name: String,
    val vendorIdHex: String,
    val productIdHex: String,
    val deviceClass: Int,
    val interfaceCount: Int
)

data class InputPeripheralSummary(
    val name: String,
    val isExternal: Boolean,
    val sourcesLabel: String
)

data class AudioRouteSummary(
    val productName: String,
    val typeLabel: String,
    val isSink: Boolean
)

data class CapabilityFlag(
    val label: String,
    val supported: Boolean
)

data class UsbPeripheralReport(
    val sampledAtMs: Long,
    val accessMethod: String,
    val overallStatus: DiagnosticCheckStatus,
    val statusExplanation: String,
    val usbHostSupported: Boolean,
    val usbAccessorySupported: Boolean,
    val connectedUsbDevices: List<UsbDeviceSummary>,
    val connectedAccessoryCount: Int,
    val inputPeripherals: List<InputPeripheralSummary>,
    val audioRoutes: List<AudioRouteSummary>,
    val hardwareFlags: List<CapabilityFlag>,
    val notes: List<String>
)

/**
 * Read-only USB & Peripheral Diagnostics.
 * Never requests USB device permission prompts or Bluetooth scan permissions.
 */
object UsbPeripheralDiagnosticsEngine {

    fun inspect(context: Context): UsbPeripheralReport {
        val pm = context.packageManager
        val usbHost = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        val usbAccessory = pm.hasSystemFeature(PackageManager.FEATURE_USB_ACCESSORY)

        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val usbDevices = runCatching {
            usbManager?.deviceList?.values?.map { d ->
                UsbDeviceSummary(
                    name = d.productName?.takeIf { it.isNotBlank() } ?: d.deviceName,
                    vendorIdHex = String.format(Locale.US, "0x%04X", d.vendorId),
                    productIdHex = String.format(Locale.US, "0x%04X", d.productId),
                    deviceClass = d.deviceClass,
                    interfaceCount = d.interfaceCount
                )
            }.orEmpty()
        }.getOrDefault(emptyList())

        val accCount = runCatching { usbManager?.accessoryList?.size ?: 0 }.getOrDefault(0)

        val inputPeripherals = runCatching {
            InputDevice.getDeviceIds().toList().mapNotNull { id ->
                val dev = InputDevice.getDevice(id) ?: return@mapNotNull null
                val external = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) dev.isExternal else false
                InputPeripheralSummary(
                    name = dev.name ?: "Input Device $id",
                    isExternal = external,
                    sourcesLabel = formatInputSources(dev.sources)
                )
            }.sortedByDescending { it.isExternal }.take(24)
        }.getOrDefault(emptyList())

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val audioRoutes = runCatching {
            audioManager?.getDevices(
                AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS
            )?.map { info ->
                AudioRouteSummary(
                    productName = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Audio Endpoint",
                    typeLabel = formatAudioType(info.type),
                    isSink = info.isSink
                )
            }.orEmpty().take(20)
        }.getOrDefault(emptyList())

        val flags = listOf(
            CapabilityFlag("USB Host (OTG)", usbHost),
            CapabilityFlag("USB Accessory", usbAccessory),
            CapabilityFlag("Bluetooth", pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)),
            CapabilityFlag("Bluetooth LE", pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)),
            CapabilityFlag("NFC", pm.hasSystemFeature(PackageManager.FEATURE_NFC)),
            CapabilityFlag("Microphone", pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)),
            CapabilityFlag("Audio Output", pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_OUTPUT)),
            CapabilityFlag("Camera", pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
        )

        val notes = mutableListOf<String>()
        if (usbDevices.isEmpty()) {
            notes += if (usbHost) {
                "No USB OTG devices currently enumerated (normal when nothing is plugged in)."
            } else {
                "USB Host (OTG) feature is not declared on this device."
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            notes += "External input flag requires Android 10+ (API 29)."
        }

        return UsbPeripheralReport(
            sampledAtMs = System.currentTimeMillis(),
            accessMethod = "Standard UsbManager, InputDevice, AudioManager & PackageManager (Read-only; no root required)",
            overallStatus = DiagnosticCheckStatus.PASS,
            statusExplanation = "Peripheral inventory enumerated without requesting USB or Bluetooth runtime permissions.",
            usbHostSupported = usbHost,
            usbAccessorySupported = usbAccessory,
            connectedUsbDevices = usbDevices,
            connectedAccessoryCount = accCount,
            inputPeripherals = inputPeripherals,
            audioRoutes = audioRoutes,
            hardwareFlags = flags,
            notes = notes
        )
    }

    internal fun formatInputSources(sources: Int): String {
        val labels = mutableListOf<String>()
        if ((sources and InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN) labels += "Touch"
        if ((sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) labels += "Keyboard"
        if ((sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) labels += "Mouse"
        if ((sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) labels += "Gamepad"
        if ((sources and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS) labels += "Stylus"
        if ((sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) labels += "Joystick"
        return labels.ifEmpty { listOf("Other") }.joinToString(", ")
    }

    private fun formatAudioType(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Mic"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio Device"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony"
        else -> "Type $type"
    }
}
