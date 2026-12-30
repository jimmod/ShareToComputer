package com.jim.sharetocomputer.ui.hub

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.jim.sharetocomputer.ShareServerService
import com.jim.sharetocomputer.data.ReceivedItem
import com.jim.sharetocomputer.data.SharedItemsRepository
import com.jim.sharetocomputer.data.SharedItemsState
import com.jim.sharetocomputer.ext.isHotspotEnabled
import com.jim.sharetocomputer.ext.isOnWifi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HubViewModel(
    context: Context,
    private val repository: SharedItemsRepository
) : ViewModel() {

    private val appContext: Context = context.applicationContext

    val isRunning: StateFlow<Boolean> = ShareServerService.isRunning
    val port: StateFlow<Int> = ShareServerService.port
    val ipAddress: StateFlow<String> = ShareServerService.ipAddress
    val sharedState: StateFlow<SharedItemsState> = repository.state
    val receivedItems: StateFlow<List<ReceivedItem>> = repository.receivedItems

    private val _isNetworkAvailable = MutableStateFlow(appContext.isOnWifi())
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _isHotspot = MutableStateFlow(appContext.isHotspotEnabled())
    val isHotspot: StateFlow<Boolean> = _isHotspot.asStateFlow()

    fun startServer(): Boolean {
        refreshNetworkState()
        return if (appContext.isOnWifi()) {
            ShareServerService.start(appContext)
            true
        } else {
            false
        }
    }

    fun stopServer() {
        ShareServerService.stop(appContext)
    }

    fun toggleServer(): Boolean {
        return if (isRunning.value) {
            stopServer()
            true
        } else {
            startServer()
        }
    }

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        repository.addFiles(uris)
        refreshNetworkState()
        if (!isRunning.value && _isNetworkAvailable.value) {
            ShareServerService.start(appContext)
        }
    }

    fun addText(text: String) {
        if (text.isBlank()) return
        repository.addText(text)
        refreshNetworkState()
        if (!isRunning.value && _isNetworkAvailable.value) {
            ShareServerService.start(appContext)
        }
    }

    fun removeSharedItem(id: String) {
        repository.removeItem(id)
    }

    fun clearShared() {
        repository.clearShared()
    }

    fun clearReceived() {
        repository.clearReceived()
    }

    fun refreshNetworkState() {
        _isHotspot.value = appContext.isHotspotEnabled()
        _isNetworkAvailable.value = appContext.isOnWifi()
    }

    companion object {
        fun factory(
            context: Context,
            repository: SharedItemsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HubViewModel(context.applicationContext, repository) as T
            }
        }
    }
}
