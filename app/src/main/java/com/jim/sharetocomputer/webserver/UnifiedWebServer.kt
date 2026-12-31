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
package com.jim.sharetocomputer.webserver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TaskStackBuilder
import android.content.ClipDescription
import android.content.ContentResolver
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
import com.google.gson.Gson
import com.jim.sharetocomputer.Application
import com.jim.sharetocomputer.FileInfo
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.data.AppPreferences
import com.jim.sharetocomputer.data.ReceivedItem
import com.jim.sharetocomputer.data.ShareItem
import com.jim.sharetocomputer.data.ShareItemType
import com.jim.sharetocomputer.data.SharedItemsRepository
import com.jim.sharetocomputer.ext.getAppName
import com.jim.sharetocomputer.logging.MyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UnifiedWebServer(
    private val context: Context,
    private val repository: SharedItemsRepository,
    port: Int,
    private val appPreferences: AppPreferences? = null
) : WebServer(port) {

    private val gson = Gson()
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionTokens = ConcurrentHashMap.newKeySet<String>()
    private val secureRandom = SecureRandom()
    private var lastPasscodeState: Pair<Boolean, String>? = null

    override fun stop() {
        sessionTokens.clear()
        serverScope.cancel()
        super.stop()
    }

    override fun serve(session: IHTTPSession?): Response {
        if (session == null) {
            return newFixedLengthResponse(
                Response.Status.BAD_REQUEST,
                ClipDescription.MIMETYPE_TEXT_PLAIN,
                "Bad request"
            )
        }
        val uri = session.uri ?: "/"
        MyLog.i("Incoming http request from ${session.remoteIpAddress}(${session.remoteHostName}) to ${session.method} $uri")
        notifyAccess()

        // Public endpoints (needed before passcode unlock)
        if (uri == "/" || uri == "/index.html") {
            return indexResponse()
        }
        if (uri == "/favicon.ico") {
            return faviconResponse(context)
        }
        if (uri == "/logo.png") {
            return logoResponse()
        }
        if (uri == "/api/auth/status") {
            return authStatusResponse(session)
        }
        if (uri == "/api/auth") {
            return handleAuth(session)
        }

        // Protected endpoints
        if (!isAuthenticated(session)) {
            return jsonResponse(
                Response.Status.UNAUTHORIZED,
                mapOf("error" to "Passcode required")
            ).apply {
                if (session.method == Method.POST || session.method == Method.PUT) {
                    addHeader("Connection", "close")
                }
            }
        }

        if (uri == "/api/items") {
            return itemsApiResponse()
        }
        if (uri == "/api/zip") {
            return zipResponse()
        }
        if (uri == "/api/upload") {
            return handleUpload(session)
        }
        if (uri == "/api/text") {
            return handleTextUpload(session)
        }
        val inline = session.parameters["inline"]?.firstOrNull() == "1"
        ITEM_ID_REGEX.matchEntire(uri)?.let { match ->
            val rawId = match.groupValues[1]
            val id = decodePathSegment(rawId)
            return downloadByIdResponse(id, inline)
        }
        ITEM_DOWNLOAD_REGEX.matchEntire(uri)?.let { match ->
            val rawId = match.groupValues[1]
            val id = decodePathSegment(rawId)
            return downloadByIdResponse(id, inline)
        }
        if (uri == "/info") {
            val items = repository.state.value.items
            return infoResponse(items.size, items.map { FileInfo(it.name) })
        }
        if (uri.matches(INDEX_REGEX)) {
            val index = uri.substring(1).toIntOrNull()
            val items = repository.state.value.items
            if (index == null || index < 0 || index >= items.size) {
                return notFoundResponse()
            }
            return downloadItemResponse(items[index], inline)
        }

        return notFoundResponse()
    }

    private fun decodePathSegment(raw: String): String {
        return try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            raw
        }
    }

    private fun isAuthRequired(): Boolean {
        synchronized(sessionTokens) {
            val enabled = appPreferences?.passcodeEnabled?.value == true
            val code = appPreferences?.passcode?.value.orEmpty()
            val required = enabled && code.isNotEmpty()
            val currentState = required to code
            if (lastPasscodeState != currentState) {
                sessionTokens.clear()
                lastPasscodeState = currentState
            }
            return required
        }
    }

    private fun isAuthenticated(session: IHTTPSession): Boolean {
        if (!isAuthRequired()) return true
        val token = session.cookies.read(SESSION_COOKIE_NAME) ?: return false
        return sessionTokens.contains(token)
    }

    private fun authStatusResponse(session: IHTTPSession): Response {
        val required = isAuthRequired()
        val authenticated = if (required) isAuthenticated(session) else true
        return jsonResponse(
            Response.Status.OK,
            mapOf("required" to required, "authenticated" to authenticated)
        )
    }

    private fun handleAuth(session: IHTTPSession): Response {
        if (session.method != Method.POST) {
            return jsonResponse(
                Response.Status.METHOD_NOT_ALLOWED,
                mapOf("error" to "HTTP POST ONLY")
            )
        }
        if (!isAuthRequired()) {
            return jsonResponse(Response.Status.OK, mapOf("ok" to true))
        }

        val files = HashMap<String, String>()
        try {
            session.parseBody(files)
        } catch (e: Exception) {
            MyLog.e("Error parsing auth body", e)
            return jsonResponse(
                Response.Status.BAD_REQUEST,
                mapOf("ok" to false, "error" to "Invalid request body")
            )
        }

        val submittedCode = extractBodyField(files, session.parameters, "code") ?: ""
        val expectedCode = appPreferences?.passcode?.value.orEmpty()
        val matched = MessageDigest.isEqual(
            submittedCode.toByteArray(Charsets.UTF_8),
            expectedCode.toByteArray(Charsets.UTF_8)
        )

        if (!matched) {
            return jsonResponse(
                Response.Status.UNAUTHORIZED,
                mapOf("ok" to false, "error" to "Invalid passcode")
            )
        }

        val token = generateSessionToken()
        sessionTokens.add(token)
        return jsonResponse(Response.Status.OK, mapOf("ok" to true)).apply {
            addHeader("Set-Cookie", "$SESSION_COOKIE_NAME=$token; HttpOnly; SameSite=Strict; Path=/")
        }
    }

    private fun handleTextUpload(session: IHTTPSession): Response {
        if (session.method != Method.POST) {
            return jsonResponse(
                Response.Status.METHOD_NOT_ALLOWED,
                mapOf("error" to "HTTP POST ONLY")
            )
        }

        val files = HashMap<String, String>()
        try {
            session.parseBody(files)
        } catch (e: Exception) {
            MyLog.e("Error parsing text upload body", e)
            return jsonResponse(
                Response.Status.BAD_REQUEST,
                mapOf("error" to "Invalid request body")
            )
        }

        val rawText = extractBodyField(files, session.parameters, "text")
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return jsonResponse(
                Response.Status.BAD_REQUEST,
                mapOf("error" to "Text is required")
            )
        }
        if (trimmed.length > MAX_TEXT_LENGTH) {
            return jsonResponse(
                Response.Status.BAD_REQUEST,
                mapOf("error" to "Text exceeds maximum length")
            )
        }

        repository.addText(trimmed, fromUpload = true)
        return jsonResponse(Response.Status.OK, mapOf("ok" to true))
    }

    private fun extractBodyField(
        files: Map<String, String>,
        params: Map<String, List<String>>,
        field: String
    ): String? {
        val postData = files["postData"]?.trim()
        if (!postData.isNullOrEmpty() && postData.startsWith("{")) {
            try {
                @Suppress("UNCHECKED_CAST")
                val map = gson.fromJson(postData, Map::class.java) as? Map<String, Any?>
                val value = map?.get(field)
                if (value is String) return value
            } catch (e: Exception) {
                MyLog.w("Failed to parse JSON body for field $field", e)
            }
        }
        return params[field]?.firstOrNull()
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    private fun logoResponse(): Response {
        return try {
            val bytes = context.assets.open("web/logo.png").use { it.readBytes() }
            newFixedLengthResponse(
                Response.Status.OK,
                "image/png",
                InputStreamNotifyWebServer(ByteArrayInputStream(bytes), this),
                bytes.size.toLong()
            )
        } catch (e: IOException) {
            MyLog.w("web/logo.png not found", e)
            notFoundResponse()
        }
    }

    private fun indexResponse(): Response {
        return try {
            val bytes = context.assets.open("web/index.html").use { it.readBytes() }
            newFixedLengthResponse(
                Response.Status.OK,
                "text/html; charset=utf-8",
                InputStreamNotifyWebServer(ByteArrayInputStream(bytes), this),
                bytes.size.toLong()
            )
        } catch (e: IOException) {
            MyLog.w("web/index.html not found", e)
            notFoundResponse()
        }
    }

    private fun itemsApiResponse(): Response {
        val bytes = gson.toJson(repository.snapshotDto()).toByteArray(Charsets.UTF_8)
        return newFixedLengthResponse(
            Response.Status.OK,
            "application/json; charset=utf-8",
            InputStreamNotifyWebServer(ByteArrayInputStream(bytes), this),
            bytes.size.toLong()
        )
    }

    private fun downloadByIdResponse(id: String, inline: Boolean = false): Response {
        val item = repository.findItem(id) ?: return notFoundResponse()
        return downloadItemResponse(item, inline)
    }

    private fun downloadItemResponse(item: ShareItem, inline: Boolean = false): Response {
        return when (item.type) {
            ShareItemType.TEXT -> {
                val bytes = (item.text ?: "").toByteArray(Charsets.UTF_8)
                newFixedLengthResponse(
                    Response.Status.OK,
                    "text/plain; charset=utf-8",
                    InputStreamNotifyWebServer(ByteArrayInputStream(bytes), this),
                    bytes.size.toLong()
                ).apply {
                    addHeader("Content-Disposition", contentDispositionHeader("${item.name}.txt", inline))
                }
            }

            ShareItemType.FILE -> {
                val uri = item.uri ?: return newFixedLengthResponse(
                    Response.Status.BAD_REQUEST,
                    ClipDescription.MIMETYPE_TEXT_PLAIN,
                    "Unable to read shared content"
                )
                val fis = try {
                    context.contentResolver.openInputStream(uri)
                } catch (e: Exception) {
                    MyLog.e("Unable to open input stream for $uri", e)
                    null
                }
                if (fis == null) {
                    return newFixedLengthResponse(
                        Response.Status.BAD_REQUEST,
                        ClipDescription.MIMETYPE_TEXT_PLAIN,
                        "Unable to read shared content"
                    )
                }
                val contentLength = if (item.size >= 0L) item.size else -1L
                newFixedLengthResponse(
                    Response.Status.OK,
                    item.mimeType,
                    InputStreamNotifyWebServer(fis, this),
                    contentLength
                ).apply {
                    addHeader("Content-Disposition", contentDispositionHeader(item.name, inline))
                }
            }
        }
    }

    private fun contentDispositionHeader(filename: String, inline: Boolean = false): String {
        val disposition = if (inline) "inline" else "attachment"
        val safeAscii = filename.replace(Regex("[^\\x20-\\x7E]"), "_").replace("\"", "_")
        val encoded = URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
        return "$disposition; filename=\"$safeAscii\"; filename*=UTF-8''$encoded"
    }

    private fun zipResponse(): Response {
        val items = repository.state.value.items.filter { it.type == ShareItemType.FILE }
        val outputStream = PipedOutputStream()
        val inputStream = PipedInputStream(outputStream)

        return newFixedLengthResponse(
            Response.Status.OK,
            "application/zip",
            InputStreamNotifyWebServer(inputStream, this),
            -1L
        ).apply {
            addHeader("Content-Disposition", contentDisposition("${context.getAppName()}.zip"))
        }.also {
            serverScope.launch {
                writeZip(items, outputStream)
            }
        }
    }

    private fun writeZip(items: List<ShareItem>, outputStream: OutputStream) {
        val usedNames = HashSet<String>()
        val buffer = ByteArray(ZIP_BUFFER_SIZE)
        try {
            ZipOutputStream(outputStream).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION)
                items.forEach { item ->
                    val uri = item.uri ?: return@forEach
                    val inputStream = try {
                        context.contentResolver.openInputStream(uri)
                    } catch (e: Exception) {
                        MyLog.e("Skipping unreadable URI in zip: $uri", e)
                        null
                    } ?: return@forEach

                    val entryName = deduplicateName(item.name.ifBlank { "file" }, usedNames)
                    usedNames.add(entryName)

                    inputStream.use { stream ->
                        zip.putNextEntry(ZipEntry(entryName))
                        var read: Int
                        while (stream.read(buffer).also { read = it } >= 0) {
                            if (read > 0) {
                                zip.write(buffer, 0, read)
                            }
                        }
                        zip.closeEntry()
                    }
                }
                MyLog.i("Streaming zip file done (${usedNames.size} entries)")
            }
        } catch (e: Exception) {
            MyLog.e("Error on streaming zip", e)
        } finally {
            try {
                outputStream.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun handleUpload(session: IHTTPSession): Response {
        if (session.method != Method.POST) {
            return jsonResponse(
                Response.Status.METHOD_NOT_ALLOWED,
                mapOf("error" to "HTTP POST ONLY")
            )
        }

        val files = HashMap<String, String>()
        try {
            session.parseBody(files)
        } catch (e: Exception) {
            MyLog.e("Error parsing upload body", e)
            return jsonResponse(
                Response.Status.INTERNAL_ERROR,
                mapOf("error" to "Upload failed")
            )
        }

        val fileEntries = files.entries.filter { (key, path) ->
            key != "postData" && path.isNotBlank()
        }
        if (fileEntries.isEmpty()) {
            return jsonResponse(
                Response.Status.BAD_REQUEST,
                mapOf("error" to "No file uploaded")
            )
        }

        val savedList = mutableListOf<Map<String, Any>>()
        val params = session.parameters

        for ((key, tmpPath) in fileEntries) {
            val src = File(tmpPath)
            if (!src.exists() || !src.isFile) continue

            val rawFilename = resolveOriginalFilename(key, params)
            val safeFilename = File(rawFilename).name.ifBlank { "upload" }
            val mimeType = resolveMimeType(safeFilename)

            val savedResult = try {
                saveUploadedFile(src, safeFilename, mimeType)
            } catch (e: IOException) {
                MyLog.e("Error saving uploaded file: $safeFilename", e)
                return jsonResponse(
                    Response.Status.INTERNAL_ERROR,
                    mapOf("error" to "Failed to save file: $safeFilename")
                )
            }

            val receivedItem = ReceivedItem(
                id = UUID.randomUUID().toString(),
                name = savedResult.displayName,
                size = src.length(),
                mimeType = mimeType,
                uri = savedResult.uri
            )
            repository.addReceived(receivedItem)
            if (appPreferences?.autoShareUploads?.value == true) {
                repository.addFile(
                    uri = savedResult.uri,
                    name = savedResult.displayName,
                    size = receivedItem.size,
                    mimeType = mimeType,
                    fromUpload = true
                )
            }
            postReceivedNotification(receivedItem)

            savedList.add(
                mapOf(
                    "id" to receivedItem.id,
                    "name" to receivedItem.name,
                    "size" to receivedItem.size
                )
            )
        }

        if (savedList.isEmpty()) {
            return jsonResponse(
                Response.Status.BAD_REQUEST,
                mapOf("error" to "No valid file uploaded")
            )
        }

        return jsonResponse(Response.Status.OK, mapOf("saved" to savedList))
    }

    private fun resolveOriginalFilename(
        key: String,
        params: Map<String, List<String>>
    ): String {
        val direct = params[key]?.firstOrNull()
        if (!direct.isNullOrBlank()) return direct

        val match = TRAILING_DIGITS_REGEX.matchEntire(key)
        if (match != null) {
            val baseKey = match.groupValues[1]
            val suffixIndex = match.groupValues[2].toIntOrNull()
            val baseList = params[baseKey]
            if (!baseList.isNullOrEmpty()) {
                if (suffixIndex != null && suffixIndex < baseList.size) {
                    val value = baseList[suffixIndex]
                    if (value.isNotBlank()) return value
                }
                val first = baseList.firstOrNull { it.isNotBlank() }
                if (!first.isNullOrBlank()) return first
            }
        }

        return key.ifBlank { "upload" }
    }

    private data class SavedFile(val uri: Uri, val displayName: String)

    private fun saveUploadedFile(src: File, filename: String, mimeType: String): SavedFile {
        val resolver = context.contentResolver
        val uniqueName = findUniqueMediaStoreName(resolver, filename)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Failed to create MediaStore entry for $uniqueName")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(src).use { ins ->
                    ins.copyTo(out, bufferSize = COPY_BUFFER_SIZE)
                }
            } ?: throw IOException("Failed to open output stream for $uri")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        MyLog.i("Saved uploaded file via MediaStore: $uniqueName ($uri)")
        return SavedFile(uri, uniqueName)
    }

    private fun findUniqueMediaStoreName(resolver: ContentResolver, filename: String): String {
        val (base, ext) = splitBaseAndExt(filename)
        var attempt = 0
        while (true) {
            val candidate = if (attempt == 0) filename else "$base ($attempt)$ext"
            if (!mediaStoreDisplayNameExists(resolver, candidate)) {
                return candidate
            }
            attempt++
        }
    }

    private fun mediaStoreDisplayNameExists(resolver: ContentResolver, displayName: String): Boolean {
        return try {
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                arrayOf(displayName),
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (e: Exception) {
            MyLog.w("Failed to query MediaStore for existing file $displayName", e)
            false
        }
    }

    private fun deduplicateName(filename: String, usedNames: Set<String>): String {
        val (base, ext) = splitBaseAndExt(filename)
        var attempt = 0
        while (true) {
            val candidate = if (attempt == 0) filename else "$base ($attempt)$ext"
            if (!usedNames.contains(candidate)) {
                return candidate
            }
            attempt++
        }
    }

    private fun splitBaseAndExt(filename: String): Pair<String, String> {
        val dotIndex = filename.lastIndexOf('.')
        return if (dotIndex > 0) {
            filename.substring(0, dotIndex) to filename.substring(dotIndex)
        } else {
            filename to ""
        }
    }

    private fun resolveMimeType(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    private fun postReceivedNotification(item: ReceivedItem) {
        val notificationManager = NotificationManagerCompat.from(context)
        val name = context.getString(R.string.channel_name)
        val descriptionText = context.getString(R.string.channel_description)
        val importance = NotificationManager.IMPORTANCE_DEFAULT
        val channel = NotificationChannel(Application.CHANNEL_ID, name, importance).apply {
            description = descriptionText
        }
        notificationManager.createNotificationChannel(channel)

        val notifId = notificationIdGenerator.incrementAndGet()
        val openFileIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, item.mimeType)
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        try {
            context.packageManager.queryIntentActivities(
                openFileIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            ).forEach {
                context.grantUriPermission(
                    it.activityInfo.packageName,
                    item.uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        } catch (e: Exception) {
            MyLog.w("Unable to grant URI permission for ${item.uri}", e)
        }

        val openFilePendingIntent = TaskStackBuilder.create(context).run {
            addNextIntentWithParentStack(openFileIntent)
            getPendingIntent(
                notifId,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = NotificationCompat.Builder(context, Application.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(item.name)
            .setContentText(context.getString(R.string.info_success_web_upload))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openFilePendingIntent)

        try {
            notificationManager.notify(notifId, builder.build())
        } catch (e: SecurityException) {
            MyLog.w("Missing notification permission", e)
        }
    }

    private fun jsonResponse(status: Response.Status, body: Any): Response {
        val bytes = gson.toJson(body).toByteArray(Charsets.UTF_8)
        return newFixedLengthResponse(
            status,
            "application/json; charset=utf-8",
            InputStreamNotifyWebServer(ByteArrayInputStream(bytes), this),
            bytes.size.toLong()
        )
    }

    private fun notFoundResponse(): Response {
        val bytes = "Not Found".toByteArray(Charsets.UTF_8)
        return newFixedLengthResponse(
            Response.Status.NOT_FOUND,
            ClipDescription.MIMETYPE_TEXT_PLAIN,
            ByteArrayInputStream(bytes),
            bytes.size.toLong()
        )
    }

    companion object {
        private val ITEM_ID_REGEX = Regex("^/item/([^/]+)$")
        private val ITEM_DOWNLOAD_REGEX = Regex("^/api/items/([^/]+)/download$")
        private val INDEX_REGEX = Regex("^/[0-9]+$")
        private val TRAILING_DIGITS_REGEX = Regex("^(.+?)([0-9]+)$")
        private const val COPY_BUFFER_SIZE = 65536
        private const val ZIP_BUFFER_SIZE = 65536
        private const val MAX_TEXT_LENGTH = 65536
        private const val SESSION_COOKIE_NAME = "stc_session"
        private val notificationIdGenerator = AtomicInteger(5000)
    }
}
