package com.jim.sharetocomputer.data

import android.app.Application
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedItemsRepositoryTest {

    private lateinit var repository: SharedItemsRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        repository = SharedItemsRepository(context)
    }

    @Test
    fun initial_state_is_empty() {
        val state = repository.state.value
        assertEquals(0L, state.version)
        assertTrue(state.items.isEmpty())
        assertTrue(repository.receivedItems.value.isEmpty())
    }

    @Test
    fun add_files_and_remove_updates_version() {
        val uri1 = Uri.parse("file:///tmp/first.txt")
        val uri2 = Uri.parse("file:///tmp/second.jpg")

        repository.addFiles(listOf(uri1, uri2))
        val afterAdd = repository.state.value
        assertEquals(1L, afterAdd.version)
        assertEquals(2, afterAdd.items.size)
        assertEquals("first.txt", afterAdd.items[0].name)
        assertEquals("second.jpg", afterAdd.items[1].name)
        assertEquals(ShareItemType.FILE, afterAdd.items[0].type)

        val firstId = afterAdd.items[0].id
        assertNotNull(repository.findItem(firstId))
        assertNull(repository.findItem("non-existent"))

        repository.removeItem("non-existent")
        assertEquals(1L, repository.state.value.version)

        repository.removeItem(firstId)
        val afterRemove = repository.state.value
        assertEquals(2L, afterRemove.version)
        assertEquals(1, afterRemove.items.size)
        assertNull(repository.findItem(firstId))
    }

    @Test
    fun add_empty_file_list_does_not_bump_version() {
        repository.addFiles(emptyList())
        assertEquals(0L, repository.state.value.version)
    }

    @Test
    fun add_text_trims_and_ignores_blank() {
        repository.addText("   \n\t  ")
        assertEquals(0L, repository.state.value.version)
        assertTrue(repository.state.value.items.isEmpty())

        repository.addText("  Hello UTF-8 世界\nSecond line  ")
        val state = repository.state.value
        assertEquals(1L, state.version)
        assertEquals(1, state.items.size)

        val item = state.items[0]
        assertEquals(ShareItemType.TEXT, item.type)
        assertEquals("Hello UTF-8 世界\nSecond line", item.text)
        assertEquals("Hello UTF-8 世界", item.name)
        assertEquals("Hello UTF-8 世界\nSecond line".toByteArray(Charsets.UTF_8).size.toLong(), item.size)
    }

    @Test
    fun clear_shared_only_bumps_when_non_empty() {
        repository.clearShared()
        assertEquals(0L, repository.state.value.version)

        repository.addText("Note")
        assertEquals(1L, repository.state.value.version)

        repository.clearShared()
        assertEquals(2L, repository.state.value.version)
        assertTrue(repository.state.value.items.isEmpty())
    }

    @Test
    fun received_items_add_and_clear() {
        val uri = Uri.parse(MediaStore.Downloads.EXTERNAL_CONTENT_URI.toString() + "/1")
        val received = ReceivedItem(
            id = "rec-1",
            name = "photo.jpg",
            size = 1024L,
            mimeType = "image/jpeg",
            uri = uri
        )
        repository.addReceived(received)
        assertEquals(1, repository.receivedItems.value.size)
        assertEquals("photo.jpg", repository.receivedItems.value[0].name)

        repository.clearReceived()
        assertTrue(repository.receivedItems.value.isEmpty())
    }

    @Test
    fun snapshot_dto_matches_state() {
        repository.addText("Quick note")
        val dto = repository.snapshotDto()
        assertEquals(1L, dto.version)
        assertEquals(1, dto.items.size)
        assertEquals("text", dto.items[0].type)
        assertEquals("Quick note", dto.items[0].text)
        assertFalse(dto.items[0].fromUpload)
    }

    @Test
    fun from_upload_flag_is_preserved_in_state_and_dto() {
        val uri = Uri.parse("file:///tmp/uploaded.bin")
        repository.addText("From browser", fromUpload = true)
        repository.addFiles(listOf(uri), fromUpload = true)

        val state = repository.state.value
        assertEquals(2, state.items.size)
        assertTrue(state.items[0].fromUpload)
        assertTrue(state.items[1].fromUpload)

        val dto = repository.snapshotDto()
        assertTrue(dto.items[0].fromUpload)
        assertTrue(dto.items[1].fromUpload)
    }
}
