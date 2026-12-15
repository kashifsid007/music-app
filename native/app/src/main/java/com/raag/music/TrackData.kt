package com.raag.music

import org.json.JSONObject
import java.security.MessageDigest

fun trackId(url: String): String = MessageDigest.getInstance("SHA-256")
    .digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

fun Track.toJson(): JSONObject = JSONObject().put("url",url).put("title",title)
    .put("artist",artist).put("collection",collection).put("liked",liked)
    .put("artwork",artwork).put("lastPlayedAt",lastPlayedAt).put("playCount",playCount).put("updatedAt",updatedAt)

fun trackFromJson(json: JSONObject): Track = Track(json.getString("url"),json.getString("title"),
    json.optString("artist"),json.optString("collection"),json.optBoolean("liked"),json.optString("artwork"),
    json.optLong("lastPlayedAt"),json.optLong("playCount"),json.optLong("updatedAt"))

fun recentTracks(tracks: List<Track>) = tracks.filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }
fun rememberSearch(history: List<String>, query: String) =
    (listOf(query.trim()) + history.filterNot { it.equals(query.trim(),ignoreCase=true) }).take(12)
