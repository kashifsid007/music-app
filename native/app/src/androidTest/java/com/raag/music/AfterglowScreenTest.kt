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
        val context=ApplicationProvider.getApplicationContext<Context>()
        LibraryStore(context).create("Screen listener","a long screen password".toCharArray())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(15000) {compose.onAllNodesWithText("Find your\nevening.").fetchSemanticsNodes().isNotEmpty()}
            compose.waitForIdle()
            val screenshot=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            val output=java.io.File(ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir(null),"afterglow-home.png")
            output.outputStream().use {screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
            screenshot.recycle()
            compose.onNodeWithText("Library").performClick()
            compose.onNodeWithText("Your library").assertIsDisplayed()
            scenario.recreate()
            compose.waitForIdle()
            compose.onNodeWithText("Your library").assertIsDisplayed()
            compose.onNodeWithText("Search").performClick()
            compose.onNodeWithText("Song, artist or language").assertIsDisplayed()
            compose.onAllNodesWithText("Username").assertCountEquals(0)
        }
    }
    @Before fun clean() {ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("encrypted_library",Context.MODE_PRIVATE).edit().clear().commit()}
}
