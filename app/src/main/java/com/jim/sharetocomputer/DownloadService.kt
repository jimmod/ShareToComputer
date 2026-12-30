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
package com.jim.sharetocomputer

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.google.gson.Gson
import com.jim.sharetocomputer.coroutines.TestableDispatchers
import com.jim.sharetocomputer.logging.MyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.net.URL

class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + TestableDispatchers.Default)
    private val queuedIds = mutableSetOf<Long>()
    private val completeIds = mutableSetOf<Long>()
    private val onComplete = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1
            MyLog.i("A download completed: $id")
            if (id == -1L) return
            completeIds.add(id)
            if (queuedIds.size == completeIds.size) {
                MyLog.i("All download completed")
                Toast.makeText(
                    this@DownloadService,
                    R.string.info_download_completed,
                    Toast.LENGTH_LONG
                ).show()
                stopSelf()
            } else {
                updateNotification()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MyLog.i("onStartCommand")
        startForeground(NOTIFICATION_ID, createNotification().build())
        serviceScope.launch {
            onHandleIntent(intent)
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            onComplete,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onDestroy() {
        serviceScope.cancel()
        unregisterReceiver(onComplete)
        super.onDestroy()
    }

    private fun createNotification(): NotificationCompat.Builder {
        val name = getString(R.string.channel_name)
        val descriptionText = getString(R.string.channel_description)
        val importance = NotificationManager.IMPORTANCE_DEFAULT
        val channel = NotificationChannel(Application.CHANNEL_ID, name, importance).apply {
            description = descriptionText
        }
        // Register the channel with the system
        val notificationManager = NotificationManagerCompat.from(this)
        notificationManager.createNotificationChannel(channel)
        val stopIntent = ActionActivity.stopDownloadIntent(this)
        val stopPendingIntent = TaskStackBuilder.create(this).run {
            addNextIntentWithParentStack(stopIntent)
            getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, Application.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.downloading))
            .addAction(
                R.mipmap.ic_launcher, getString(R.string.stop),
                stopPendingIntent
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)!!
    }

    private fun updateNotification() {
        val notification = createNotification()
            .setContentText(
                resources.getQuantityString(
                    R.plurals.info_downloading,
                    queuedIds.size,
                    completeIds.size + 1,
                    queuedIds.size
                )
            )
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    private suspend fun onHandleIntent(intent: Intent?) = withContext(TestableDispatchers.Default) {
        intent!!.getStringExtra(EXTRA_URL)?.let { url ->
            val shareInfo = downloadInfo(url)
            if (shareInfo == null) {
                stopSelf()
            }
            val requests = getDownloadRequests(url, shareInfo!!)
            MyLog.d("Prepare to download $shareInfo")
            getSystemService(DownloadManager::class.java)?.let { downloadManager ->
                requests.forEachIndexed { index, request ->
                    val id = downloadManager.enqueue(request)
                    queuedIds.add(id)
                    MyLog.i("*enqueue[$index]: $id")
                }
                updateNotification()
            }
        }
    }

    private fun getDownloadRequests(
        url: String,
        shareInfo: ShareInfo
    ): List<DownloadManager.Request> {
        return shareInfo.files.mapIndexed { index, fileInfo ->
            val uri = "$url/$index".toUri()
            return@mapIndexed DownloadManager.Request(uri).apply {
                this.setTitle(fileInfo.filename)
                this.setDescription(getString(R.string.downloading))
                this.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                this.setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    fileInfo.filename
                )
            }
        }
    }

    private fun downloadInfo(client: String): ShareInfo? {
        return try {
            val url = URL("$client/info")
            val inputStream = InputStreamReader(url.openStream())

            Gson().fromJson(inputStream, ShareInfo::class.java)
        } catch (e: Throwable) {
            MyLog.e("Error on downloading and parsing info", e)
            null
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    companion object {

        private const val EXTRA_URL = "url"
        private const val NOTIFICATION_ID = 4519

        fun createIntent(context: Context, url: String?): Intent {
            return Intent(context, DownloadService::class.java).apply {
                putExtra(EXTRA_URL, url)
            }
        }

    }

}
