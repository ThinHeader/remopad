package dev.remopad.lab.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import dev.remopad.lab.LabPermissions
import dev.remopad.lab.hid.HidForegroundService
import dev.remopad.lab.hid.HidSession

class RemoteViewModel(app: Application) : AndroidViewModel(app) {
    internal var session by mutableStateOf<HidSession?>(null)
        private set

    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            session = (binder as HidForegroundService.LocalBinder).session()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            session = null
            bound = false
        }
    }

    fun ensureBound() {
        val app = getApplication<Application>()
        if (!LabPermissions.hasRequired(app)) return
        val intent = Intent(app, HidForegroundService::class.java)
        ContextCompat.startForegroundService(app, intent)
        if (!bound) {
            bound = app.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        }
    }

    fun refresh() {
        session?.refreshBonded()
    }

    override fun onCleared() {
        if (bound) {
            getApplication<Application>().unbindService(connection)
            bound = false
        }
    }
}
