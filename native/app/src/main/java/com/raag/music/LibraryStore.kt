package com.raag.music

import android.content.Context
import android.content.SharedPreferences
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
        val spec=PBEKeySpec(password,salt,210_000,256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES") }
        finally { spec.clearPassword() }
    }
    fun encrypt(key: SecretKey, bytes: ByteArray): ByteArray {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key)
        return cipher.iv+cipher.doFinal(bytes)
    }
    fun decrypt(key: SecretKey, pack: ByteArray): ByteArray {
        require(pack.size>28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,pack.copyOfRange(0,12)))
        return cipher.doFinal(pack.copyOfRange(12,pack.size))
    }
}

class LibraryStore(private val context: Context) {
    private var prefs: SharedPreferences=context.getSharedPreferences("encrypted_library",Context.MODE_PRIVATE)
    private var key: SecretKey?=null
    var username=""; private set
    var searches: List<String> = emptyList(); private set
    fun exists()=prefs.contains("payload")
    private fun decode(s: String)=Base64.decode(s,Base64.NO_WRAP)
    private fun encode(b: ByteArray)=Base64.encodeToString(b,Base64.NO_WRAP)
    private fun read(active: SecretKey): List<Track> {
        val json=JSONObject(String(Crypto.decrypt(active,decode(prefs.getString("payload","")!!))))
        username=json.getString("name")
        searches=json.optJSONArray("searches")?.let { a -> (0 until a.length()).map {a.getString(it)} }?:emptyList()
        val array=json.getJSONArray("tracks")
        key=active
        return (0 until array.length()).map {trackFromJson(array.getJSONObject(it))}
    }
    private fun remember(active: SecretKey) {
        check(prefs.edit().putString("session",encode(Crypto.encrypt(DeviceKey.get(),active.encoded))).commit())
    }
    fun restore(): List<Track>? {
        val wrapped=prefs.getString("session",null)?:return null
        return try {read(SecretKeySpec(Crypto.decrypt(DeviceKey.get(),decode(wrapped)),"AES"))}
        catch(_:Exception) {prefs.edit().remove("session").apply();key=null;username="";null}
    }
    fun create(name: String,password: CharArray) {
        require(!exists()) {"An account already exists on this phone."}
        require(name.isNotBlank() && name.length<=60 && password.size in 12..256)
        val salt=ByteArray(16).also {SecureRandom().nextBytes(it)}
        val derived=Crypto.derive(password,salt)
        check(prefs.edit().putString("salt",encode(salt)).commit())
        key=derived;username=name;searches=emptyList()
        save(emptyList());remember(derived)
    }
    fun unlock(name: String,password: CharArray): List<Track> {
        val active=Crypto.derive(password,decode(prefs.getString("salt","")!!))
        val tracks=try {read(active)} catch(_:Exception) {throw IllegalArgumentException("Check your username and password.")}
        if(username!=name) {key=null;username="";throw IllegalArgumentException("Check your username and password.")}
        remember(active)
        return tracks
    }
    fun openCloud(uid: String,name: String): List<Track> {
        key=null;searches=emptyList()
        prefs=context.getSharedPreferences("cloud_"+trackId(uid),Context.MODE_PRIVATE)
        restore()?.let {return it}
        // Cloud profiles never use a stored password. Their local encryption key is device-wrapped.
        val wrapped=prefs.getString("profile_key",null)
        val active=if(wrapped!=null) SecretKeySpec(Crypto.decrypt(DeviceKey.get(),decode(wrapped)),"AES")
            else SecretKeySpec(ByteArray(32).also {SecureRandom().nextBytes(it)},"AES")
        if(exists())return read(active)
        key=active;username=name
        check(prefs.edit().putString("profile_key",encode(Crypto.encrypt(DeviceKey.get(),active.encoded))).commit())
        save(emptyList())
        return emptyList()
    }
    fun save(tracks: List<Track>, history: List<String> = searches) {
        val active=checkNotNull(key) {"Sign in first."}
        val json=JSONObject().put("name",username).put("tracks",JSONArray().also {a->tracks.forEach {a.put(it.toJson())}})
            .put("searches",JSONArray(history))
        check(prefs.edit().putString("payload",encode(Crypto.encrypt(active,json.toString().toByteArray()))).commit()) {"Could not save your library."}
        searches=history
    }
    fun lock() {prefs.edit().remove("session").apply();key=null;username="";searches=emptyList()}
}
