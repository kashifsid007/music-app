package com.raag.music

import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import org.json.JSONObject
import java.io.File

@androidx.annotation.OptIn(markerClass=[androidx.media3.common.util.UnstableApi::class])
object AudioCache {
    const val LIMIT_BYTES=512L*1024*1024
    @Volatile private var instance: SimpleCache?=null
    @Synchronized fun get(context: Context): SimpleCache = instance?:SimpleCache(
        File(context.filesDir,"audio-cache"),LeastRecentlyUsedCacheEvictor(LIMIT_BYTES),StandaloneDatabaseProvider(context.applicationContext)
    ).also {instance=it}
    fun factory(context: Context)=CacheDataSource.Factory().setCache(get(context))
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context,
            DefaultHttpDataSource.Factory().setUserAgent("Raag/0.6 Android").setConnectTimeoutMs(15000).setReadTimeoutMs(25000)))
        .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE or CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    fun remember(context: Context,key: String,audio: ResolvedAudio) {
        val prefs=context.getSharedPreferences("audio-sources",Context.MODE_PRIVATE)
        val uri=Uri.parse(audio.url)
        val signature=listOf(audio.mime,uri.getQueryParameter("itag"),uri.getQueryParameter("clen")).joinToString("|")
        val old=prefs.getString(trackId(key),null)?.let {JSONObject(it).optString("signature")}
        // Do not combine partial bytes from two different source encodings.
        if(old!=null && old!=signature)get(context).removeResource(key)
        prefs.edit().putString(trackId(key),JSONObject().put("uri",audio.url).put("mime",audio.mime.orEmpty()).put("signature",signature).toString()).apply()
    }
    fun complete(context: Context,key: String): Boolean {
        val cache=get(context)
        val length=ContentMetadata.getContentLength(cache.getContentMetadata(key))
        return length>0 && cache.isCached(key,0,length)
    }
    fun saved(context: Context,key: String): ResolvedAudio? {
        if(!complete(context,key))return null
        val value=context.getSharedPreferences("audio-sources",Context.MODE_PRIVATE).getString(trackId(key),null)?:return null
        return try {JSONObject(value).let {ResolvedAudio(it.getString("uri"),it.optString("mime").ifBlank {null})}}
        catch(_:Exception) {null}
    }
    fun spec(key: String,uri: Uri)=DataSpec.Builder().setUri(uri).setKey(key).build()
}
