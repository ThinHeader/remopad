package dev.remopad.lab.hid

import android.bluetooth.BluetoothHidDevice
import android.os.Build
import dev.remopad.hid.HidMode

/**
 * SDP fields the public API actually accepts: name, description, provider,
 * subclass, and the report descriptor.
 *
 * [BluetoothHidDeviceAppSdpSettings](https://developer.android.com/reference/android/bluetooth/BluetoothHidDeviceAppSdpSettings)
 * has no vendor-id or product-id parameter. These constants do not set one.
 * Names stay free of Xiaomi trademarks. The host family is Xiaomi / Redmi
 * with the exact model left TBD; see [dev.remopad.lab.LabDefaults].
 * Change [REMOTE_SDP_NAME] or [KEYBOARD_SDP_NAME] and rebuild to publish
 * a different label. Do not put a brand name here unless a pairing
 * experiment specifically needs it.
 */
object HidIdentity {
    const val SDP_NAME = "RemoPad"
    const val REMOTE_SDP_NAME = SDP_NAME
    const val KEYBOARD_SDP_NAME = SDP_NAME
    const val TRACKPAD_SDP_NAME = SDP_NAME
    const val SDP_PROVIDER = "RemoPad"

    private const val DESCRIPTION = "Keyboard, mouse, and consumer control"

    fun sdpName(mode: HidMode): String = SDP_NAME

    fun description(mode: HidMode): String = DESCRIPTION

    /**
     * Remote mode is [BluetoothHidDevice.SUBCLASS2_REMOTE_CONTROL] alone.
     * That constant is 0x03, which is subclass-1 "none" (0x00) combined with
     * the remote-control minor class. Subclass-1 "keyboard" is not set: the
     * remote descriptor uses report ids and is not a boot keyboard.
     *
     * Keyboard mode is [BluetoothHidDevice.SUBCLASS1_KEYBOARD] (0x40).
     * Trackpad mode is [BluetoothHidDevice.SUBCLASS1_MOUSE] (0x80): a
     * standard mouse for a television, set-top box, or computer.
     */
    /**
     * Keyboard+mouse combo, with the remote-control minor class.
     * One subclass for the single SDP record. Mode switches do not change it.
     */
    fun subclass(mode: HidMode): Byte {
        val combo = BluetoothHidDevice.SUBCLASS1_COMBO.toInt() and 0xFF
        val remote = BluetoothHidDevice.SUBCLASS2_REMOTE_CONTROL.toInt() and 0xFF
        return (combo or remote).toByte()
    }

    fun descriptor(mode: HidMode): ByteArray = dev.remopad.hid.CompositeReportDescriptor.BYTES
}

/**
 * Xiaomi, Redmi, and POCO phones share the HyperOS Bluetooth stack.
 * Many of those builds remove the HID Device profile. Builds that still
 * register it often refuse [android.bluetooth.BluetoothAdapter.setName]
 * or drop discoverable mode when the name changes.
 */
internal object OemBluetooth {
    fun isXiaomiFamily(): Boolean {
        val blob = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.DEVICE} ${Build.MODEL}".lowercase()
        return blob.contains("xiaomi") || blob.contains("redmi") || blob.contains("poco")
    }
}
