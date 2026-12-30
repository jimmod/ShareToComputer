package com.jim.sharetocomputer.webserver

import android.app.Application
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.jim.sharetocomputer.ShareInfo
import com.jim.sharetocomputer.data.SharedItemsRepository
import com.jim.sharetocomputer.data.SharedItemsSnapshotDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class UnifiedWebServerTest {

    private lateinit var application: Application
    private lateinit var repository: SharedItemsRepository
    private lateinit var webServer: UnifiedWebServer

    private val baseUrl: String
        get() = "http://localhost:${webServer.listeningPort}"

    @Before
    fun setup() {
        application = ApplicationProvider.getApplicationContext()
        repository = SharedItemsRepository(application)
        webServer = UnifiedWebServer(application, repository, 0)
        webServer.start()
    }

    @After
    fun teardown() {
        webServer.stop()
    }

    @Test
    fun api_items_reflects_add_and_remove_version() {
        val (code0, body0) = httpGet("$baseUrl/api/items")
        assertEquals(200, code0)
        val snap0 = Gson().fromJson(String(body0!!, Charsets.UTF_8), SharedItemsSnapshotDto::class.java)
        assertEquals(0L, snap0.version)
        assertTrue(snap0.items.isEmpty())

        repository.addText("Hello API")
        val (code1, body1) = httpGet("$baseUrl/api/items")
        assertEquals(200, code1)
        val snap1 = Gson().fromJson(String(body1!!, Charsets.UTF_8), SharedItemsSnapshotDto::class.java)
        assertEquals(1L, snap1.version)
        assertEquals(1, snap1.items.size)
        assertEquals("text", snap1.items[0].type)

        val itemId = snap1.items[0].id
        repository.removeItem(itemId)
        val (code2, body2) = httpGet("$baseUrl/api/items")
        assertEquals(200, code2)
        val snap2 = Gson().fromJson(String(body2!!, Charsets.UTF_8), SharedItemsSnapshotDto::class.java)
        assertEquals(2L, snap2.version)
        assertTrue(snap2.items.isEmpty())
    }

    @Test
    fun download_text_item() {
        val sampleText = "Hello UTF-8 世界!"
        repository.addText(sampleText)
        val item = repository.state.value.items.first()

        val con = openGet("$baseUrl/api/items/${item.id}/download")
        assertEquals(200, con.responseCode)
        assertTrue(con.contentType?.startsWith("text/plain") == true)
        assertTrue(con.getHeaderField("Content-Disposition")?.contains(".txt") == true)
        val expectedBytes = sampleText.toByteArray(Charsets.UTF_8)
        assertEquals(expectedBytes.size, con.contentLength)
        val actualBytes = BufferedInputStream(con.inputStream).use { it.readBytes() }
        assertEquals(sampleText, String(actualBytes, Charsets.UTF_8))
    }

    @Test
    fun download_file_item_and_missing_item() {
        val uri = Uri.parse(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString() + "/101")
        val sampleBytes = "Binary-ish file content 123".toByteArray(Charsets.UTF_8)
        Shadows.shadowOf(application.contentResolver)
            .registerInputStream(uri, ByteArrayInputStream(sampleBytes))

        repository.addFiles(listOf(uri))
        val item = repository.state.value.items.first()

        val con = openGet("$baseUrl/api/items/${item.id}/download")
        assertEquals(200, con.responseCode)
        assertTrue(con.getHeaderField("Content-Disposition")?.contains(item.name) == true)
        val actualBytes = BufferedInputStream(con.inputStream).use { it.readBytes() }
        assertEquals(String(sampleBytes, Charsets.UTF_8), String(actualBytes, Charsets.UTF_8))

        val (missingCode, _) = httpGet("$baseUrl/api/items/does-not-exist/download")
        assertEquals(404, missingCode)
    }

    @Test
    fun api_zip_streams_only_readable_file_items() {
        val shadowResolver = Shadows.shadowOf(application.contentResolver)
        val uri1 = Uri.parse(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString() + "/21")
        val uri2 = Uri.parse(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString() + "/22")
        val data1 = "First file payload".toByteArray(Charsets.UTF_8)
        val data2 = "Second file payload longer".toByteArray(Charsets.UTF_8)

        shadowResolver.registerInputStream(uri1, ByteArrayInputStream(data1))
        shadowResolver.registerInputStream(uri2, ByteArrayInputStream(data2))

        repository.addText("Text should not be in zip")
        repository.addFiles(listOf(uri1, uri2))

        val (code, zipTempFile) = httpGetFile("$baseUrl/api/zip")
        assertEquals(200, code)
        assertNotNull(zipTempFile)

        ZipFile(zipTempFile).use { zip ->
            val entries = zip.entries().toList()
            assertEquals(2, entries.size)
            val totalUncompressed = entries.sumOf { it.size }
            assertEquals((data1.size + data2.size).toLong(), totalUncompressed)
        }
        zipTempFile?.delete()
    }

    @Test
    fun backward_compat_info_and_index_endpoints() {
        val uri = Uri.parse(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString() + "/55")
        val data = "Legacy index download".toByteArray(Charsets.UTF_8)
        Shadows.shadowOf(application.contentResolver)
            .registerInputStream(uri, ByteArrayInputStream(data))

        repository.addFiles(listOf(uri))

        val (infoCode, infoBytes) = httpGet("$baseUrl/info")
        assertEquals(200, infoCode)
        val shareInfo = Gson().fromJson(String(infoBytes!!, Charsets.UTF_8), ShareInfo::class.java)
        assertEquals(1, shareInfo.total)
        assertEquals(1, shareInfo.files.size)
        assertEquals("55", shareInfo.files[0].filename)

        val (idxCode, idxBytes) = httpGet("$baseUrl/0")
        assertEquals(200, idxCode)
        assertEquals("Legacy index download", String(idxBytes!!, Charsets.UTF_8))

        val (oobCode, _) = httpGet("$baseUrl/9")
        assertEquals(404, oobCode)
    }

    @Test
    fun api_upload_rejects_get_with_405() {
        val (code, _) = httpGet("$baseUrl/api/upload")
        assertEquals(405, code)
    }

    private fun openGet(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
        }
    }

    private fun httpGet(url: String): Pair<Int, ByteArray?> {
        val con = openGet(url)
        val code = con.responseCode
        val content = try {
            BufferedInputStream(con.inputStream).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
        return code to content
    }

    private fun httpGetFile(url: String): Pair<Int, File?> {
        val con = openGet(url)
        val code = con.responseCode
        val file = File.createTempFile("unified_test_", ".zip")
        try {
            val content = BufferedInputStream(con.inputStream).use { it.readBytes() }
            BufferedOutputStream(FileOutputStream(file)).use { it.write(content) }
        } catch (_: Exception) {
            return code to null
        }
        return code to file
    }
}
