package com.raag.music

import com.google.firebase.FirebaseOptions
import org.json.JSONObject

internal data class ClientConfig(val projectId: String, val appId: String, val apiKey: String) {
    fun isValid(): Boolean =
        projectId.matches(Regex("[a-z][a-z0-9-]{4,28}[a-z0-9]")) &&
            appId.matches(Regex("1:[0-9]+:android:[0-9a-fA-F]+")) &&
            apiKey.matches(Regex("AIza[0-9A-Za-z_-]{35}"))

    fun options(): FirebaseOptions = FirebaseOptions.Builder()
        .setProjectId(projectId).setApplicationId(appId).setApiKey(apiKey).build()

    fun toJson(): JSONObject = JSONObject().put("projectId", projectId).put("appId", appId).put("apiKey", apiKey)

    companion object {
        fun fromJson(json: JSONObject): ClientConfig = ClientConfig(
            json.getString("projectId"), json.getString("appId"), json.getString("apiKey")
        ).also { require(it.isValid()) }
    }
}

internal fun parseClientConfig(raw: String, packageName: String): ClientConfig {
    val json = JSONObject(raw)
    val project = json.getJSONObject("project_info")
    val clients = json.getJSONArray("client")
    for (index in 0 until clients.length()) {
        val client = clients.getJSONObject(index)
        val info = client.getJSONObject("client_info")
        if (info.optJSONObject("android_client_info")?.optString("package_name") != packageName) continue
        val config = ClientConfig(
            project.getString("project_id"),
            info.getString("mobilesdk_app_id"),
            client.getJSONArray("api_key").getJSONObject(0).getString("current_key")
        )
        require(config.isValid())
        return config
    }
    throw IllegalArgumentException("This Firebase file does not contain Raag's Android package.")
}
