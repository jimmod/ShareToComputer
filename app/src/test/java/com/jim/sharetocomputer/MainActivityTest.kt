package com.jim.sharetocomputer

import android.app.Application
import android.content.ClipDescription
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.rule.IntentsTestRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jim.sharetocomputer.data.ShareItemType
import com.jim.sharetocomputer.data.SharedItemsRepository
import com.jim.sharetocomputer.ui.main.MainActivity
import org.hamcrest.Matchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.test.KoinTest
import org.koin.test.inject
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowLooper
import java.io.File

@Suppress("DEPRECATION")
@RunWith(AndroidJUnit4::class)
class MainActivityTest : KoinTest {

    @get:Rule
    val uiRule = IntentsTestRule(MainActivity::class.java, false, false)

    private val activity by lazy { uiRule.activity }
    private val application by lazy { ApplicationProvider.getApplicationContext<Application>() }
    private val repository: SharedItemsRepository by inject()

    @Before
    fun before() {
        ShadowLooper.pauseMainLooper()
        stopKoin()
        startKoin {
            androidContext(application)
            modules(com.jim.sharetocomputer.applicationModule)
        }
    }

    @After
    fun after() {
        stopKoin()
        uiRule.finishActivity()
    }

    @Test
    fun open_launcher_should_not_start_service() {
        launchActivity()

        assertServiceNotStarted()
    }

    @Test
    fun share_text_should_add_item_and_start_share_server_service() {
        launchActivity(intentShareText)

        val expectedIntent = Intent(application, ShareServerService::class.java)
        assertServiceStarted(expectedIntent)
        val items = repository.state.value.items
        assertEquals(1, items.size)
        assertEquals(ShareItemType.TEXT, items[0].type)
        assertEquals(text, items[0].text)
    }

    @Test
    fun share_text_no_wifi_should_not_start_service() {
        application.setupNoConnection()

        launchActivity(intentShareText)

        assertServiceNotStarted()
        assertEquals(1, repository.state.value.items.size)
    }

    @Test
    fun share_single_file_should_add_item_and_start_share_server_service() {
        launchActivity(intentShareUri)

        val expectedIntent = Intent(application, ShareServerService::class.java)
        assertServiceStarted(expectedIntent)
        val items = repository.state.value.items
        assertEquals(1, items.size)
        assertEquals(ShareItemType.FILE, items[0].type)
        assertEquals(uri, items[0].uri)
    }

    @Test
    fun share_multiple_file_should_add_items_and_start_share_server_service() {
        launchActivity(intentShareUris)

        val expectedIntent = Intent(application, ShareServerService::class.java)
        assertServiceStarted(expectedIntent)
        val items = repository.state.value.items
        assertEquals(uris.size, items.size)
        assertEquals(uris.toSet(), items.mapNotNull { it.uri }.toSet())
    }

    private fun launchActivity(intent: Intent? = null) {
        uiRule.launchActivity(intent)
    }

    private fun assertServiceStarted(expectedIntent: Intent) {
        val serviceIntent = Shadows.shadowOf(activity).nextStartedService
        assertNotNull(serviceIntent)
        assertThat(serviceIntent, ExtraMatchers.sameComponentAs(expectedIntent))
    }

    private fun assertServiceNotStarted() {
        val serviceIntent = Shadows.shadowOf(activity).nextStartedService
        assertThat(serviceIntent, Matchers.nullValue())
    }

    companion object {
        private const val text = "Hello World"
        private val intentShareText = Intent().apply {
            action = Intent.ACTION_SEND
            type = ClipDescription.MIMETYPE_TEXT_PLAIN
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val uri = Uri.fromFile(File.createTempFile("temp", "del"))!!
        val intentShareUri = Intent().apply {
            action = Intent.ACTION_SEND
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
        }
        val uris = arrayListOf(
            Uri.fromFile(File.createTempFile("temp", "del")),
            Uri.fromFile(File.createTempFile("temp2", "del"))
        )
        val intentShareUris = Intent().apply {
            action = Intent.ACTION_SEND_MULTIPLE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    }
}
