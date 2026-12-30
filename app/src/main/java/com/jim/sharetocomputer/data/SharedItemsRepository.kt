package com.jim.sharetocomputer.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.jim.sharetocomputer.ext.getFileName
import com.jim.sharetocomputer.ext.getFileSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

class SharedItemsRepository(private val context: Context) {

    private val _state = MutableStateFlow(SharedItemsState())
    val state: StateFlow<SharedItemsState> = _state.asStateFlow()

    private val _receivedItems = MutableStateFlow<List<ReceivedItem>>(emptyList())
    val receivedItems: StateFlow<List<ReceivedItem>> = _receivedItems.asStateFlow()

    fun addFiles(uris: List<Uri>, fromUpload: Boolean = false) {
        if (uris.isEmpty()) return
        val newItems = uris.map { uri ->
            val name = context.getFileName(uri)
            val size = context.getFileSize(uri)
            val mimeType = context.contentResolver.getType(uri) ?: guessMimeType(name)
            ShareItem(
                id = UUID.randomUUID().toString(),
                type = ShareItemType.FILE,
                name = name,
                size = size,
                mimeType = mimeType,
                uri = uri,
                fromUpload = fromUpload
            )
        }
        _state.update { current ->
            current.copy(
                version = current.version + 1L,
                items = newItems + current.items
            )
        }
    }

    fun addFile(
        uri: Uri,
        name: String,
        size: Long,
        mimeType: String,
        fromUpload: Boolean = false
    ) {
        val item = ShareItem(
            id = UUID.randomUUID().toString(),
            type = ShareItemType.FILE,
            name = name,
            size = size,
            mimeType = mimeType,
            uri = uri,
            fromUpload = fromUpload
        )
        _state.update { current ->
            current.copy(
                version = current.version + 1L,
                items = listOf(item) + current.items
            )
        }
    }

    fun addText(text: String, fromUpload: Boolean = false) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val bytes = trimmed.toByteArray(Charsets.UTF_8)
        val previewName = trimmed.lineSequence().firstOrNull()?.take(48)?.ifBlank { "Note" } ?: "Note"
        val item = ShareItem(
            id = UUID.randomUUID().toString(),
            type = ShareItemType.TEXT,
            name = previewName,
            size = bytes.size.toLong(),
            mimeType = "text/plain; charset=utf-8",
            text = trimmed,
            fromUpload = fromUpload
        )
        _state.update { current ->
            current.copy(
                version = current.version + 1L,
                items = listOf(item) + current.items
            )
        }
    }

    fun removeItem(id: String) {
        _state.update { current ->
            val filtered = current.items.filterNot { it.id == id }
            if (filtered.size == current.items.size) current
            else current.copy(version = current.version + 1L, items = filtered)
        }
    }

    fun clearShared() {
        _state.update { current ->
            if (current.items.isEmpty()) current
            else SharedItemsState(version = current.version + 1L, items = emptyList())
        }
    }

    fun findItem(id: String): ShareItem? = _state.value.items.firstOrNull { it.id == id }

    fun addReceived(item: ReceivedItem) {
        _receivedItems.update { current ->
            listOf(item) + current
        }
    }

    fun clearReceived() {
        _receivedItems.value = emptyList()
    }

    fun snapshotDto(): SharedItemsSnapshotDto {
        val current = _state.value
        return SharedItemsSnapshotDto(
            version = current.version,
            items = current.items.map { it.toDto() }
        )
    }

    private fun guessMimeType(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }
}
