package com.jim.sharetocomputer.data

import android.net.Uri
import com.google.gson.annotations.SerializedName

enum class ShareItemType {
    @SerializedName("file")
    FILE,

    @SerializedName("text")
    TEXT
}

data class ShareItem(
    val id: String,
    val type: ShareItemType,
    val name: String,
    val size: Long,
    val mimeType: String,
    val uri: Uri? = null,
    val text: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val fromUpload: Boolean = false
) {
    fun toDto(): ShareItemDto = ShareItemDto(
        id = id,
        type = if (type == ShareItemType.FILE) "file" else "text",
        name = name,
        size = size,
        mimeType = mimeType,
        text = text,
        addedAt = addedAt,
        fromUpload = fromUpload
    )
}

data class ShareItemDto(
    @SerializedName("id")
    val id: String,
    @SerializedName("type")
    val type: String,
    @SerializedName("name")
    val name: String,
    @SerializedName("size")
    val size: Long,
    @SerializedName("mimeType")
    val mimeType: String,
    @SerializedName("text")
    val text: String? = null,
    @SerializedName("addedAt")
    val addedAt: Long = 0L,
    @SerializedName("fromUpload")
    val fromUpload: Boolean = false
)

data class SharedItemsSnapshotDto(
    @SerializedName("version")
    val version: Long,
    @SerializedName("items")
    val items: List<ShareItemDto>
)

data class ReceivedItem(
    val id: String,
    val name: String,
    val size: Long,
    val mimeType: String,
    val uri: Uri,
    val receivedAt: Long = System.currentTimeMillis()
)

data class SharedItemsState(
    val version: Long = 0L,
    val items: List<ShareItem> = emptyList()
)
