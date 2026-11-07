package dev.remopad.lab

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat

/**
 * Microphone permission as the user actually set it.
 *
 * On some HyperOS builds [ContextCompat.checkSelfPermission] stays denied
 * after the user turns the microphone on, while AppOps already says allowed.
 * The reverse also happens: the runtime permission is granted and AppOps is
 * still ignored. Either source saying "allowed" is enough to try listening.
 */
internal object MicAccess {
    fun allowed(context: Context): Boolean {
        val runtime = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        return runtime || appOpsAllows(context)
    }

    private fun appOpsAllows(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_RECORD_AUDIO,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_RECORD_AUDIO,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED ||
            mode == AppOpsManager.MODE_DEFAULT ||
            mode == AppOpsManager.MODE_FOREGROUND
    }
}
