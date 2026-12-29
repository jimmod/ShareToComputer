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

import android.app.Application
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.jim.sharetocomputer.ShareInfo
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
class WebServerSingleFileTest {

    private val webServer by lazy {
        WebServerSingleFile(application, 0)
    }
    private val testUrl: String
        get() = "http://localhost:${webServer.listeningPort}"
    private val testUrlInfo: String
        get() = "$testUrl/info"
    private val application by lazy {
        ApplicationProvider.getApplicationContext<Application>()
    }
    private val contentResolver by lazy {
        application.contentResolver
    }
    private val shadowContentResolver by lazy {
        Shadows.shadowOf(contentResolver)
    }

    @Before
    fun setup() {
        webServer.start()
        shadowContentResolver.registerInputStream(
            uri,
            ByteArrayInputStream(SAMPLE_TEXT.toByteArray(Charsets.UTF_8))
        )
    }

    @After
    fun end() {
        webServer.stop()
    }

    @Test
    fun default_content() {
        val (code, _) = httpGet(testUrl)
        Assert.assertEquals(404, code)
    }

    @Test
    fun check_response_body() {
        webServer.setUri(uri)

        val (code, content) = httpGet(testUrl)

        Assert.assertEquals(200, code)
        Assert.assertNotNull(content)
        Assert.assertEquals(SAMPLE_TEXT, String(content!!))
    }

    @Test
    fun get_content_info() {
        webServer.setUri(uri)

        val (code, content) = httpGet(testUrlInfo)
        Assert.assertEquals(200, code)
        val shareInfo = Gson().fromJson(String(content!!), ShareInfo::class.java)
        Assert.assertEquals(1, shareInfo.total)
        Assert.assertEquals(1, shareInfo.files.size)
        Assert.assertEquals("21", shareInfo.files[0].filename)
    }

    @Test
    fun unreadable_uri_returns_bad_request_instead_of_crashing() {
        webServer.setUri(Uri.parse("file:///nonexistent/path/contact.vcf"))

        val (code, _) = httpGet(testUrl)
        Assert.assertEquals(400, code)
    }

    @Test
    fun response_includes_content_length_and_attachment_disposition() {
        val tempFile = java.io.File.createTempFile("sample", ".txt").apply {
            writeText(SAMPLE_TEXT)
            deleteOnExit()
        }
        val fileUri = Uri.fromFile(tempFile)
        shadowContentResolver.registerInputStream(
            fileUri,
            ByteArrayInputStream(SAMPLE_TEXT.toByteArray(Charsets.UTF_8))
        )
        webServer.setUri(fileUri)

        val con = URL(testUrl).openConnection() as HttpURLConnection
        con.requestMethod = "GET"
        Assert.assertEquals(200, con.responseCode)
        Assert.assertEquals(SAMPLE_TEXT.toByteArray(Charsets.UTF_8).size, con.contentLength)
        val disposition = con.getHeaderField("Content-Disposition")
        Assert.assertTrue(
            "Expected attachment disposition, got: $disposition",
            disposition != null && disposition.startsWith("attachment; filename=\"${tempFile.name}\"")
        )
    }

    private fun httpGet(url: String): Pair<Int, ByteArray?> {
        val obj = URL(url)
        val con = obj.openConnection() as HttpURLConnection
        con.requestMethod = "GET"
        val code = con.responseCode
        var content: ByteArray? = null
        try {
            BufferedInputStream(con.inputStream).use {
                content = it.readBytes()
            }
        } catch (e: Exception) {
        }
        return Pair(code, content)
    }

    companion object {
        private const val SAMPLE_TEXT = "Hello World"

        private val uri = Uri.parse(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString() + "/21")
    }
}

