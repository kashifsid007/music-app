package com.raag.music

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.*

@androidx.annotation.OptIn(markerClass=[androidx.media3.common.util.UnstableApi::class])
class PlaybackService : MediaSessionService() {
    private var session: MediaSession?=null
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private var cacheJob: Job?=null
    private var writer: CacheWriter?=null
    private var cachingId: String?=null
    override fun onCreate() {
        super.onCreate()
        val player=ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(AudioCache.factory(this)))
            .setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(),true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        player.addListener(object: Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?,reason: Int) {
                writer?.cancel();cacheJob?.cancel();cachingId=null
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val item=player.currentMediaItem?:return
                val uri=item.localConfiguration?.uri?:return
                if(!isPlaying || uri.scheme!="https" || cachingId==item.mediaId)return
                cachingId=item.mediaId
                cacheJob=scope.launch {
                    try {
                        runInterruptible(Dispatchers.IO) {
                            val cacheWriter=CacheWriter(AudioCache.factory(this@PlaybackService).createDataSource(),AudioCache.spec(item.mediaId,uri),null) {_,bytes,_ ->
                                // Keep individual recordings below the shared cache budget.
                                if(bytes>128L*1024*1024)throw java.io.IOException("Recording exceeds the automatic cache limit")
                            }
                            writer=cacheWriter
                            cacheWriter.cache()
                        }
                    } catch(_:Exception) { /* Streaming remains available when a cache fill fails. */ }
                }
            }
        })
        val intent=android.app.PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        session=MediaSession.Builder(this,player).setSessionActivity(intent).build()
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession?=session
    override fun onTaskRemoved(rootIntent: Intent?) {
        if(session?.player?.playWhenReady!=true)stopSelf()
    }
    override fun onDestroy() {
        writer?.cancel();scope.cancel()
        session?.let {it.player.release();it.release()};session=null
        super.onDestroy()
    }
}
