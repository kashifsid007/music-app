package com.raag.music

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Crypto {
    fun derive(password: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password, salt, 210_000, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword() }
    }
    fun encrypt(key: SecretKey, bytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(bytes)
    }
    fun decrypt(key: SecretKey, pack: ByteArray): ByteArray {
        require(pack.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, pack.copyOfRange(0,12)))
        return cipher.doFinal(pack.copyOfRange(12,pack.size))
    }
}

class LibraryStore(context: Context) {
    private val prefs = context.getSharedPreferences("encrypted_library", Context.MODE_PRIVATE)
    private var key: SecretKey? = null
    var username: String = ""
        private set
    fun exists() = prefs.contains("payload")
    private fun decode(s: String) = Base64.decode(s, Base64.NO_WRAP)
    private fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    fun create(name: String, password: CharArray) {
        require(!exists()) { "An account already exists on this phone." }
        require(name.isNotBlank() && name.length <= 60 && password.size in 12..256) { "Use a username and a password of 12–256 characters." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val derived = Crypto.derive(password,salt)
        val data = JSONObject().put("name",name).put("tracks",JSONArray()).toString().toByteArray()
        check(prefs.edit().putString("salt",encode(salt)).putString("payload",encode(Crypto.encrypt(derived,data))).commit()) { "Could not save your account." }
        key=derived; username=name
    }
    fun unlock(name: String, password: CharArray): List<Track> {
        val derived = Crypto.derive(password,decode(prefs.getString("salt","")!!))
        val json = try { JSONObject(String(Crypto.decrypt(derived,decode(prefs.getString("payload","")!!)))) }
            catch (_: Exception) { throw IllegalArgumentException("Check your username and password.") }
        require(json.getString("name") == name) { "Check your username and password." }
        val array=json.getJSONArray("tracks")
        val tracks=(0 until array.length()).map { i -> array.getJSONObject(i).let { Track(it.getString("url"),it.getString("title"),it.optString("artist"),it.optString("collection"),it.optBoolean("liked")) } }
        key=derived; username=name
        return tracks
    }
    fun save(tracks: List<Track>) {
        val active=checkNotNull(key) { "Unlock the library first." }
        val array=JSONArray()
        tracks.forEach { array.put(JSONObject().put("url",it.url).put("title",it.title).put("artist",it.artist).put("collection",it.collection).put("liked",it.liked)) }
        val data=JSONObject().put("name",username).put("tracks",array).toString().toByteArray()
        check(prefs.edit().putString("payload",encode(Crypto.encrypt(active,data))).commit()) { "Could not save your library." }
    }
    fun lock() { key=null; username="" }
}
