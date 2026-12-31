/*
    This file is part of Share To Computer  Copyright (C) 2019  Jimmy <https://github.com/jimmod/ShareToComputer>.

    Share To Computer is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Share To Computer is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with Share To Computer.  If not, see <https://www.gnu.org/licenses/>.
*/
@file:Suppress("DEPRECATION")

package com.jim.sharetocomputer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.TaskStackBuilder
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.NetworkInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jim.sharetocomputer.data.AppPreferences
import com.jim.sharetocomputer.data.SharedItemsRepository
import com.jim.sharetocomputer.ext.getIp
import com.jim.sharetocomputer.ext.isOnWifi
import com.jim.sharetocomputer.logging.MyLog
import com.jim.sharetocomputer.webserver.UnifiedWebServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.android.ext.android.inject
import java.io.IOException
import java.net.ServerSocket

class ShareServerService : Service() {

    private val repository: SharedItemsRepository by inject()
    private val appPreferences: AppPreferences by inject()
    private var webServer: UnifiedWebServer? = null

    private val wifiListener = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val info = intent?.getParcelableExtra<NetworkInfo>(WifiManager.EXTRA_NETWORK_INFO)
            if ((info == null || !info.isConnected) && !isOnWifi()) {
                MyLog.i("Stopping ShareServerService because network disconnected")
                stopSelf()
                return
            }
            val currentIp = this@ShareServerService.getIp()
            if (currentIp != _ipAddress.value) {
                _ipAddress.value = currentIp
                updateNotification()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        _ipAddress.value = getIp()
        val filter = IntentFilter(WifiManager.NETWORK_STATE_CHANGED_ACTION)
        ContextCompat.registerReceiver(this, wifiListener, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MyLog.i("ShareServerService onStartCommand")
        if (webServer == null) {
            try {
                val requestedCustomPort = appPreferences.customPort.value
                val validCustomPort = requestedCustomPort in AppPreferences.MIN_CUSTOM_PORT..AppPreferences.MAX_CUSTOM_PORT
                val candidatePort = selectPort(if (validCustomPort) requestedCustomPort else 0)
                val server = UnifiedWebServer(this, repository, candidatePort, appPreferences).also {
                    it.start()
                }
                val boundPort = server.listeningPort
                webServer = server
                _port.value = boundPort
                _portFallbackMessage.value = if (validCustomPort && boundPort != requestedCustomPort) {
                    "Port $requestedCustomPort is in use — using $boundPort instead"
                } else {
                    null
                }
                _ipAddress.value = getIp()
            } catch (e: IOException) {
                MyLog.e("Failed to start UnifiedWebServer", e)
                _portFallbackMessage.value = null
                startForeground(NOTIFICATION_ID, createNotification())
                stopSelf()
                return START_NOT_STICKY
            }
        } else {
            _ipAddress.value = getIp()
        }
        startForeground(NOTIFICATION_ID, createNotification())
        return START_STICKY
    }

    private fun selectPort(customPort: Int): Int {
        if (customPort in AppPreferences.MIN_CUSTOM_PORT..AppPreferences.MAX_CUSTOM_PORT) {
            if (isPortAvailable(customPort)) {
                MyLog.i("Using custom port: $customPort")
                return customPort
            }
            MyLog.w("Custom port $customPort is in use; falling back to automatic port")
        }
        return findFreePort()
    }

    private fun isPortAvailable(port: Int): Boolean {
        var socket: ServerSocket? = null
        return try {
            socket = ServerSocket(port)
            true
        } catch (_: IOException) {
            false
        } finally {
            try {
                socket?.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun findFreePort(): Int {
        for (candidate in 8080..8100) {
            if (isPortAvailable(candidate)) {
                MyLog.i("free port: $candidate")
                return candidate
            }
        }
        MyLog.w("No free port in 8080..8100; using ephemeral port")
        return 0
    }

    private fun updateNotification() {
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, createNotification())
        } catch (e: SecurityException) {
            MyLog.w("Missing notification permission", e)
        }
    }

    private fun createNotification(): Notification {
        val name = getString(R.string.channel_name)
        val descriptionText = getString(R.string.channel_description)
        val importance = NotificationManager.IMPORTANCE_DEFAULT
        val channel = NotificationChannel(Application.CHANNEL_ID, name, importance).apply {
            description = descriptionText
        }
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
        val stopIntent = ActionActivity.stopShareIntent(this)
        val stopPendingIntent = TaskStackBuilder.create(this).run {
            addNextIntentWithParentStack(stopIntent)
            getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val url = "http://${_ipAddress.value}:${_port.value}"
        return NotificationCompat.Builder(this, Application.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(url)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(
                R.mipmap.ic_launcher,
                getString(R.string.stop),
                stopPendingIntent
            )
            .build()
    }

    override fun onDestroy() {
        MyLog.i("ShareServerService onDestroy")
        try {
            unregisterReceiver(wifiListener)
        } catch (_: IllegalArgumentException) {
        }
        webServer?.stop()
        webServer = null
        _isRunning.value = false
        _portFallbackMessage.value = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1947

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _port = MutableStateFlow(8080)
        val port: StateFlow<Int> = _port.asStateFlow()

        private val _ipAddress = MutableStateFlow("0.0.0.0")
        val ipAddress: StateFlow<String> = _ipAddress.asStateFlow()

        private val _portFallbackMessage = MutableStateFlow<String?>(null)
        val portFallbackMessage: StateFlow<String?> = _portFallbackMessage.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ShareServerService::class.java)
            )
        }

        fun stop(context: Context) {
            val intent = Intent(context, ShareServerService::class.java)
            context.stopService(intent)
        }
    }
}
