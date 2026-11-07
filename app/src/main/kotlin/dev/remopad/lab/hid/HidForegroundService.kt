package dev.remopad.lab.hid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import dev.remopad.hid.HidMode
import dev.remopad.lab.R
import dev.remopad.lab.ui.RemoteActivity

/**
 * Keeps the HID registration alive after the activity leaves the screen.
 *
 * `BluetoothHidDevice.registerApp` unregisters the app when Android decides
 * it is not in the foreground, and while the registration is held the system
 * HID host role on this phone is turned off. A connected-device foreground
 * service, with a notification the user can see, is what stops the process
 * from being treated as a cached background app the moment the activity is
 * covered. Without it, a television or computer drops the remote as soon as
 * the user switches apps.
 *
 * The same service hosts both profiles. Switching modes unregisters and
 * registers again; the service itself stays up.
 */
class HidForegroundService : Service() {
    private lateinit var runtime: HidRuntime
    private val binder = LocalBinder()
    private var foreground = false
    private var notifiedKey: String? = null

    override fun onCreate() {
        super.onCreate()
        runtime = HidRuntime(this, ::onSnapshot)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            runtime.shutdown()
            if (foreground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
            }
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = buildNotification(runtime.state.value)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foreground = true
        } catch (error: Exception) {
            Log.e(TAG, "startForeground failed: ${error.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        runtime.start()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        runtime.shutdown()
        super.onDestroy()
    }

    private fun onSnapshot(state: HidUiState) {
        if (!foreground) return
        val key = listOf(
            state.mode,
            state.registration,
            state.connection,
            state.hostName,
            state.bluetoothOn,
            state.profile,
            state.notice,
        ).joinToString("|")
        if (key == notifiedKey) return
        notifiedKey = key
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.service_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.service_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(state: HidUiState): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, RemoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, HidForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val profile = when (state.mode) {
            HidMode.REMOTE -> getString(R.string.mode_remote)
            HidMode.KEYBOARD -> getString(R.string.mode_keyboard)
            HidMode.TRACKPAD -> getString(R.string.mode_trackpad)
        }
        val text = getString(R.string.service_text, profile, state.statusLine)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_remote)
            .setContentTitle(getString(R.string.service_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n${getString(R.string.service_why)}"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(NotificationCompat.Action(0, getString(R.string.service_stop), stop))
            .build()
    }

    inner class LocalBinder : Binder() {
        internal fun session(): HidSession = runtime.session
    }

    companion object {
        private const val TAG = "RemoPadHid"
        private const val CHANNEL_ID = "remopad_hid"
        private const val NOTIFICATION_ID = 0x524D
        const val ACTION_STOP = "dev.remopad.lab.STOP_HID"
    }
}
