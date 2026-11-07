package dev.remopad.lab

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Runtime permissions for the HID lab.
 *
 * Android 12 (API 31) and newer split Bluetooth into connect, scan, and
 * advertise. Connect publishes the HID profile and sends reports. Advertise
 * lets the host see this phone while it is discoverable. Scan is requested
 * with the platform's nearby-device group; the app does not scan for
 * location (`neverForLocation` is set on the manifest permission).
 * Notifications keep the foreground-service notice visible on API 33+.
 *
 * Connect and advertise are required. Scan and notifications are requested
 * in the same dialog; the pad still runs if the user declines those two,
 * with a banner explaining the cost.
 */
object LabPermissions {
    fun required(): List<String> = if (Build.VERSION.SDK_INT >= 31) {
        listOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
    } else {
        emptyList()
    }

    fun optional(): List<String> {
        val items = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            items += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= 33) {
            items += Manifest.permission.POST_NOTIFICATIONS
        }
        return items
    }

    fun requestSet(): Array<String> = (required() + optional()).toTypedArray()

    fun hasRequired(context: Context): Boolean = required().all { granted(context, it) }

    fun hasScan(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return granted(context, Manifest.permission.BLUETOOTH_SCAN)
    }

    fun hasNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return granted(context, Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun granted(context: Context, permission: String): Boolean {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }
}
