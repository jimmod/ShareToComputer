package com.jim.sharetocomputer.fastlane

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.permissionGrant
import com.jim.sharetocomputer.ui.main.MainActivity
import org.junit.Rule
import org.junit.Test

class MainScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val grant = permissionGrant()

    @Test
    fun screen_hub_and_settings() {
        val context = composeRule.activity
        composeRule.onNodeWithText(context.getString(R.string.app_name)).assertIsDisplayed()
        Screenshot.take("screen_main")

        composeRule.onNodeWithContentDescription("Settings").performClick()
        composeRule.waitForIdle()
        Screenshot.take("screen_setting")

        composeRule.onNodeWithText(context.getString(R.string.about)).performClick()
        composeRule.waitForIdle()
        Screenshot.take("screen_about")
    }
}
