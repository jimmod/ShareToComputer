package com.jim.sharetocomputer.fastlane

import android.app.Instrumentation
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.appcompat.app.AppCompatActivity
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers
import androidx.test.espresso.intent.rule.IntentsTestRule
import androidx.test.espresso.matcher.ViewMatchers.*
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.permissionGrant
import com.jim.sharetocomputer.ui.main.MainActivity
import org.junit.Rule
import org.junit.Test
import java.io.File


class MainScreenTest {

    @get:Rule
    val rule = IntentsTestRule(MainActivity::class.java)

    @get:Rule
    val grant = permissionGrant()

    @Test
    fun screen_send() {
        setupDummyImageSelect()
        assertMainScreenIsDisplayed()
        Screenshot.take("screen_main")

        clickShareImage()

        assertSharingScreenIsDisplayed()

        Screenshot.take("screen_sharing")

        try {
            clickStopShare()
        } catch (e: Exception) {
            //ignore for CI
        }
    }

    @Test
    fun screen_receive() {
        clickReceiveTab()

        assertReceiveScreenIsDisplayed()
        Screenshot.take("screen_receive")
    }

    @Test
    fun screen_setting() {
        clickSettingTab()

        assertSettingScreenIsDisplayed()
        Screenshot.take("screen_setting")

        clickAbout()
        assertAboutScreenIsDisplayed()
        Screenshot.take("screen_about")
    }

    private fun setupDummyImageSelect() {
        val resultIntent = Intent().apply {
            val item = ClipData.Item(uri)
            clipData = ClipData("", emptyArray(), item)
        }
        val result = Instrumentation.ActivityResult(AppCompatActivity.RESULT_OK, resultIntent)
        val expectedAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            MediaStore.ACTION_PICK_IMAGES
        } else {
            Intent.ACTION_OPEN_DOCUMENT
        }
        Intents.intending(IntentMatchers.hasAction(expectedAction)).respondWith(result)
    }

    private fun clickShareImage() {
        onView(withId(R.id.share_media)).perform(click())
    }

    private fun clickSettingTab() {
        onView(withText(R.string.tab_title_setting)).perform(click())
    }

    private fun clickReceiveTab() {
        onView(withText(R.string.tab_title_receive)).perform(click())
    }

    private fun clickAbout() {
        onView(withText(R.string.about)).perform(click())
    }

    private fun assertAboutScreenIsDisplayed() {
        onView(withId(R.id.layout_about)).check(matches(isDisplayed()))
    }

    private fun assertMainScreenIsDisplayed() {
        onView(withText(R.string.share_image_video)).check(matches(isDisplayed()))
    }

    private fun assertSharingScreenIsDisplayed() {
        onView(withId(R.id.layout_sharing_send)).check(matches(isDisplayed()))
    }

    private fun assertSettingScreenIsDisplayed() {
        onView(withText(R.string.title_send_feedback_preference)).check(matches(isDisplayed()))
    }

    private fun assertReceiveScreenIsDisplayed() {
        onView(withText(R.string.receive_from_computer)).check(matches(isDisplayed()))
    }

    private fun clickStopShare() {
        onView(withId(R.id.stop_share)).perform(click())
    }

    companion object {
        private val uri = Uri.fromFile(File.createTempFile("temp", "del"))!!
    }
}
