package com.example.granularreport

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class MainActivityTest {
    /** The first start shows the introduction; these tests are about the main screen. */
    @get:Rule(order = 0)
    val skipOnboarding = object : ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().targetContext
                .getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                .edit().putBoolean("onboarding_complete", true).commit()
        }
    }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun text(@StringRes id: Int) = composeRule.activity.getString(id)

    @Test
    fun primaryControlsAndTabsAreReachable() {
        composeRule.onNodeWithContentDescription(text(R.string.btn_play)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.btn_rec_wav)).assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.tab_grain)).performClick()
        composeRule.onNodeWithText(text(R.string.xy_x_mapping)).assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.tab_fx)).performClick()
        composeRule.onNodeWithText(text(R.string.fx_add_effect)).assertIsDisplayed()

        composeRule.onNodeWithText(text(R.string.tab_data)).performClick()
        composeRule.onNodeWithText(text(R.string.lib_add_sound)).assertIsDisplayed()
    }
}
