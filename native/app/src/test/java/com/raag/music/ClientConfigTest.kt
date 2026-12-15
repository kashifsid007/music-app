package com.raag.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ClientConfigTest {
    @Test fun choosesTheAndroidClientThatMatchesRaag() {
        val other = client("example.other", "1:123:android:aa")
        val raag = client("com.raag.music", "1:123:android:bb")
        val config = parseClientConfig(project("$other,$raag"), "com.raag.music")
        assertEquals("demo-raag", config.projectId)
        assertEquals("1:123:android:bb", config.appId)
        assertEquals(config, ClientConfig.fromJson(config.toJson()))
    }

    @Test fun rejectsAnotherAndroidAppsConfig() {
        assertThrows(IllegalArgumentException::class.java) {
            parseClientConfig(project(client("example.other", "1:123:android:aa")), "com.raag.music")
        }
    }

    private fun project(clients: String) =
        """{"project_info":{"project_id":"demo-raag"},"client":[$clients]}"""

    private fun client(name: String, appId: String) =
        """{"client_info":{"mobilesdk_app_id":"$appId","android_client_info":{"package_name":"$name"}},"api_key":[{"current_key":"AIza${"A".repeat(35)}"}]}"""
}
