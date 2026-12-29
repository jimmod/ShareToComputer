package com.jim.sharetocomputer.gateway

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.*
import androidx.test.espresso.intent.rule.IntentsTestRule
import com.jim.sharetocomputer.ui.DummyActivity
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.equalTo
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class ActivityHelperTest {

    @get:Rule
    val activityTestRule = IntentsTestRule(DummyActivity::class.java)

    @Test
    fun `Should send the correct intent`() = runBlocking {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        Intents.intending(anyIntent()).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, null)
        )

        val deferred = async(start = CoroutineStart.UNDISPATCHED) {
            ActivityHelper().startActivityForResult(
                activity = activityTestRule.activity,
                intent = intent
            )
        }
        ShadowLooper.idleMainLooper()
        deferred.await()

        Intents.intended(
            allOf(
                hasAction(Intent.ACTION_OPEN_DOCUMENT),
                hasCategories(setOf(Intent.CATEGORY_OPENABLE)),
                hasType("*/*"),
                hasExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            )
        )
    }

    @Test
    fun `Should return correct ActivityResult`() = runBlocking {
        val intentResult = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        Intents.intending(anyIntent()).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, intentResult)
        )

        val deferred = async(start = CoroutineStart.UNDISPATCHED) {
            ActivityHelper().startActivityForResult(
                activity = activityTestRule.activity,
                intent = Intent()
            )
        }
        ShadowLooper.idleMainLooper()
        val result = deferred.await()

        assertNotNull(result)
        assertThat(result!!.resultCode, equalTo(Activity.RESULT_OK))
        assertThat(
            result.resultData, allOf(
                hasAction(Intent.ACTION_OPEN_DOCUMENT),
                hasCategories(setOf(Intent.CATEGORY_OPENABLE)),
                hasType("*/*"),
                hasExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            )
        )
    }

}
