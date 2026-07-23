package com.example.granularreport

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun primaryControlsAndTabsAreReachable() {
        composeRule.onNodeWithText("LOAD YOUR SAMPLE").assertIsDisplayed()
        composeRule.onNodeWithText("Play").assertIsDisplayed()
        composeRule.onNodeWithText("PARAMS").assertIsDisplayed()

        composeRule.onNodeWithText("XY PAD").performClick()
        composeRule.onNodeWithText("X MAPPING").assertIsDisplayed()

        composeRule.onNodeWithText("FX").performClick()
        composeRule.onNodeWithText("FX RACK").assertIsDisplayed()

        composeRule.onNodeWithText("JITTER").performClick()
        composeRule.onNodeWithText("UNIFORM").assertIsDisplayed()
        composeRule.onAllNodesWithText("GAUSSIAN")[0].assertIsDisplayed()
    }
}
