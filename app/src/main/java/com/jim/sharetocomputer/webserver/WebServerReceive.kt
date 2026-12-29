/*
 *     This file is part of Share To Computer  Copyright (C) 2019  Jimmy <https://github.com/jimmod/ShareToComputer>.
 *
 *     Share To Computer is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     Share To Computer is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with Share To Computer.  If not, see <https://www.gnu.org/licenses/>.
 *
 */

package com.jim.sharetocomputer.webserver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TaskStackBuilder
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment.DIRECTORY_DOWNLOADS
import android.os.Environment.getExternalStoragePublicDirectory
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.jim.sharetocomputer.Application
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.ext.getAppName
import com.jim.sharetocomputer.logging.MyLog
import fi.iki.elonen.NanoHTTPD.Response.IStatus
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

class WebServerReceive(val context: Context, port: Int) : WebServer(port) {

    override fun serve(session: IHTTPSession?): Response {
        MyLog.i("${session?.uri}")

        if (session?.uri == "/upload") {
            if (session.method != Method.POST) return newFixedLengthResponse(
                Status.METHOD_NOT_ALLOWED,
                "text/html",
                "HTTP POST ONLY"
            )
            val files = HashMap<String, String>()
            try {
                session.parseBody(files)
            } catch (e: Exception) {
                MyLog.e("Error parsing upload body", e)
                return newFixedLengthResponse(
                    Status.INTERNAL_ERROR,
                    "text/html",
                    "Upload failed"
                )
            }

            val rawFilename = session.parameters["fileToUpload"]?.firstOrNull()
            val tmpFilePath = files["fileToUpload"]
            if (rawFilename.isNullOrBlank() || tmpFilePath.isNullOrBlank()) {
                return newFixedLengthResponse(
                    Status.BAD_REQUEST,
                    "text/html",
                    "No file uploaded"
                )
            }

            val safeFilename = File(rawFilename).name
            val src = File(tmpFilePath)
            val mimeType = resolveMimeType(safeFilename)

            val fileUri = try {
                saveUploadedFile(src, safeFilename, mimeType)
            } catch (e: FileExistsException) {
                return generateHtmlFileResponse(
                    "web/upload_failed_file_exist.html",
                    Status.BAD_REQUEST
                ) {
                    it.replace("[[title]]", context.getAppName())
                        .replace(
                            "[[error_failed_web_upload]]",
                            context.getString(R.string.error_failed_web_upload)
                        )
                        .replace(
                            "[[upload_another_file]]",
                            context.getString(R.string.upload_another_file)
                        )
                        .toByteArray()
                }
            } catch (e: IOException) {
                MyLog.e("Error saving uploaded file: $safeFilename", e)
                return newFixedLengthResponse(
                    Status.INTERNAL_ERROR,
                    "text/html",
                    "Failed to save file"
                )
            }

            createSuccessNotification(fileUri, mimeType)
            return generateHtmlFileResponse("web/upload_success.html", Status.OK) {
                it.replace("[[title]]", context.getAppName())
                    .replace(
                        "[[success_web_upload]]",
                        context.getString(R.string.success_web_upload)
                    )
                    .replace(
                        "[[upload_another_file]]",
                        context.getString(R.string.upload_another_file)
                    )
                    .toByteArray()
            }
        } else if (session?.uri == "/favicon.ico") {
            return faviconResponse(context)
        } else if (session?.uri == "/") {
            return generateHtmlFileResponse("web/receive.html", Status.OK) {
                it.replace("[[title]]", context.getAppName()).toByteArray()
            }
        }
        return super.serve(session)
    }

    private fun saveUploadedFile(src: File, filename: String, mimeType: String): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to create MediaStore entry for $filename")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(src).use { ins ->
                        ins.copyTo(out, bufferSize = 65536)
                    }
                } ?: throw IOException("Failed to open output stream for $uri")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: IOException) {
                resolver.delete(uri, null, null)
                throw e
            }
            MyLog.i("Saved uploaded file via MediaStore: $uri")
            uri
        } else {
            @Suppress("DEPRECATION")
            val dst = File(getExternalStoragePublicDirectory(DIRECTORY_DOWNLOADS), filename)
            if (dst.exists()) {
                throw FileExistsException()
            }
            FileInputStream(src).use { ins ->
                FileOutputStream(dst).use { out ->
                    ins.copyTo(out, bufferSize = 65536)
                }
            }
            MyLog.i("Saved uploaded file: ${dst.absolutePath}")
            FileProvider.getUriForFile(
                context,
                "com.jim.sharetocomputer.provider",
                File(dst.absolutePath)
            )
        }
    }

    private fun resolveMimeType(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    private fun createSuccessNotification(uri: Uri, mimeType: String) {
        val notificationManager: NotificationManagerCompat = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = context.getString(R.string.channel_name)
            val descriptionText = context.getString(R.string.channel_description)
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(Application.CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            // Register the channel with the system
            notificationManager.createNotificationChannel(channel)
        }
        val openFileIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        context.packageManager.queryIntentActivities(
            openFileIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        ).forEach {
            context.grantUriPermission(
                it.activityInfo.packageName,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val openFilePendingIntent = TaskStackBuilder.create(context).run {
            addNextIntentWithParentStack(openFileIntent)
            getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val builder = NotificationCompat.Builder(context, Application.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(context.getString(R.string.info_success_web_upload))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openFilePendingIntent)
        try {
            notificationManager.notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            MyLog.w("Missing notification permission", e)
        }
    }

    private fun generateHtmlFileResponse(
        filename: String,
        status: IStatus,
        contentModifier: (String) -> ByteArray
    ): Response {
        var content: ByteArray? = null
        context.assets.open(filename).use {
            content = contentModifier(String(it.readBytes()))
        }
        return newFixedLengthResponse(
            status,
            "text/html; charset=utf-8",
            InputStreamNotifyWebServer(ByteArrayInputStream(content), this),
            -1
        )
    }

    private class FileExistsException : IOException()

    companion object {
        private const val NOTIFICATION_ID = 5001
    }

}
