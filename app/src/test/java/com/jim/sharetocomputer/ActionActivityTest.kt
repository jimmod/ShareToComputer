package com.jim.sharetocomputer

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class ActionActivityTest {

    private val application: Context by lazy { ApplicationProvider.getApplicationContext<Application>() }

    @Test
    fun stop_share() {
        val intent = ActionActivity.stopShareIntent(application)
        val activity = Robolectric.buildActivity(ActionActivity::class.java, intent).create().get()
        val expectedIntent = Intent(application, ShareServerService::class.java)
        val serviceIntent = Shadows.shadowOf(activity).nextStoppedService
        assertThat(serviceIntent, ExtraMatchers.sameComponentAs(expectedIntent))
    }

    @Test
    fun stop_download() {
        val intent = ActionActivity.stopDownloadIntent(application)
        val activity = Robolectric.buildActivity(ActionActivity::class.java, intent).create().get()
        val expectedIntent = DownloadService.createIntent(application, null)
        val serviceIntent = Shadows.shadowOf(activity).nextStoppedService
        assertThat(serviceIntent, ExtraMatchers.sameComponentAs(expectedIntent))
    }

}
