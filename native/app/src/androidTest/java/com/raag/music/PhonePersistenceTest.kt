package com.raag.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import android.net.Uri
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(markerClass=[androidx.media3.common.util.UnstableApi::class])
class PhonePersistenceTest {
    private val context: Context=ApplicationProvider.getApplicationContext()
    @Before fun clean() {context.getSharedPreferences("encrypted_library",Context.MODE_PRIVATE).edit().clear().commit()}
    @After fun cleanup() {clean()}
    @Test fun newStoreRestoresSessionAndSignOutRequiresPasswordAgain() {
        val password="a private test password".toCharArray()
        val first=LibraryStore(context)
        first.create("Test listener",password)
        val song=Track("https://example.test/song","Saved favourite",liked=true,lastPlayedAt=20)
        first.save(listOf(song),listOf("Hindi classics"))
        val reopened=LibraryStore(context)
        assertEquals(listOf(song),reopened.restore())
        assertEquals("Test listener",reopened.username)
        assertEquals(listOf("Hindi classics"),reopened.searches)
        reopened.lock()
        val signedOut=LibraryStore(context)
        assertNull(signedOut.restore())
        assertEquals(listOf(song),signedOut.unlock("Test listener",password))
    }
    @Test fun wrongPasswordCannotReplaceRememberedSession() {
        LibraryStore(context).create("Owner","a long good password".toCharArray())
        try {LibraryStore(context).unlock("Owner","a long wrong password".toCharArray());fail("Wrong password accepted")}
        catch(_:IllegalArgumentException) {}
        assertNotNull(LibraryStore(context).restore())
    }
    @Test fun completeCachedBytesReplayWithNoNetwork() {
        val key="https://example.test/cache-test"
        val uri=Uri.parse("https://example.test/expired-stream")
        val cache=AudioCache.get(context)
        cache.removeResource(key)
        try {
            val bytes=ByteArray(65536){(it%251).toByte()}
            val spec=DataSpec.Builder().setUri(uri).setKey(key).build()
            CacheWriter(CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory {ByteArrayDataSource(bytes)}.createDataSource(),spec,null,null).cache()
            AudioCache.remember(context,key,ResolvedAudio(uri.toString(),"audio/webm"))
            assertTrue(AudioCache.complete(context,key))
            assertNotNull(AudioCache.saved(context,key))
            val offline=CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory {
                object: DataSource {
                    override fun addTransferListener(listener: TransferListener) {}
                    override fun open(dataSpec: DataSpec): Long=throw java.io.IOException("Network unavailable")
                    override fun read(buffer: ByteArray,offset: Int,length: Int): Int=throw java.io.IOException("Network unavailable")
                    override fun getUri(): Uri?=null
                    override fun close() {}
                }
            }.createDataSource()
            val result=java.io.ByteArrayOutputStream()
            try {
                offline.open(spec)
                val buffer=ByteArray(4096)
                while(true) {val read=offline.read(buffer,0,buffer.size);if(read==-1)break;result.write(buffer,0,read)}
            } finally {offline.close()}
            assertArrayEquals(bytes,result.toByteArray())
            cache.removeResource(key)
            assertFalse(AudioCache.complete(context,key))
            assertNull(AudioCache.saved(context,key))
        } finally {cache.removeResource(key)}
    }
}
