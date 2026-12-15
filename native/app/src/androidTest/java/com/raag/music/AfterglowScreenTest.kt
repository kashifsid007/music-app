package com.raag.music

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.*

class AfterglowScreenTest {
    @get:Rule val compose=createEmptyComposeRule()
    @Test fun rememberedListenerCanNavigateWithoutEnteringCredentials() {
        Assume.assumeTrue(!CloudLibrary.configured)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
        compose.waitUntil(15000) {compose.onAllNodesWithText("Username").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Username").performTextInput("Screen listener")
        compose.onNodeWithText("Password",useUnmergedTree=true).performTextInput("a long screen password")
        compose.onNodeWithText("Confirm password").performScrollTo().performTextInput("a long screen password")
        compose.onNodeWithText("Create account").performScrollTo().performClick()
        compose.waitUntil(15000) {compose.onAllNodesWithText("Find your\nevening.").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Library",useUnmergedTree=true).performClick()
        compose.onNodeWithText("Your library").assertIsDisplayed()
        scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("Your library").assertIsDisplayed()
        compose.onNodeWithText("Search",useUnmergedTree=true).performClick()
        compose.onNodeWithText("Song, artist or language").assertIsDisplayed()
        compose.onAllNodesWithText("Username").assertCountEquals(0)
        }
    }
    @Before fun clean() {ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("encrypted_library",Context.MODE_PRIVATE).edit().clear().commit()}
}
