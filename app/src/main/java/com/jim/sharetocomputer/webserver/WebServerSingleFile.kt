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

import android.content.ClipDescription
import android.content.Context
import android.net.Uri
import com.jim.sharetocomputer.FileInfo
import com.jim.sharetocomputer.Message
import com.jim.sharetocomputer.ext.getFileName
import com.jim.sharetocomputer.ext.getFileSize
import com.jim.sharetocomputer.logging.MyLog

class WebServerSingleFile(private val context: Context, port: Int) : WebServer(port) {

    private var uri: Uri? = null

    fun setUri(value: Uri) {
        uri = value
    }

    override fun serve(session: IHTTPSession?): Response {
        MyLog.i("Incoming http request from ${session?.remoteIpAddress}(${session?.remoteHostName}) to ${session?.uri}")
        notifyAccess()
        if (uri == null || session == null) {
            MyLog.w("Empty uri($uri) or session($session)")
            return newFixedLengthResponse(
                Response.Status.NOT_FOUND,
                ClipDescription.MIMETYPE_TEXT_PLAIN,
                Message.ERROR_CONTENT_NOT_SET
            )
        } else if (session.uri == "/info") {
            return infoResponse(1, listOf(FileInfo(context.getFileName(uri!!))))
        } else if (session.uri == "/favicon.ico") {
            return faviconResponse(context)
        } else {
            val currentUri = uri!!
            val fis = try {
                context.contentResolver.openInputStream(currentUri)
            } catch (e: Exception) {
                MyLog.e("Unable to open input stream for $currentUri", e)
                null
            }
            if (fis == null) {
                MyLog.w("Input stream unavailable for $currentUri")
                return newFixedLengthResponse(
                    Response.Status.BAD_REQUEST,
                    ClipDescription.MIMETYPE_TEXT_PLAIN,
                    "Unable to read shared content"
                )
            }
            val fileSize = context.getFileSize(currentUri)
            MyLog.d("*Response:$currentUri (size=$fileSize)")
            return newFixedLengthResponse(
                Response.Status.OK,
                null,
                InputStreamNotifyWebServer(fis, this),
                fileSize
            ).apply {
                addHeader("Content-Disposition", contentDisposition(context.getFileName(currentUri)))
            }
        }
    }
}