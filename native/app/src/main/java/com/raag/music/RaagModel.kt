package com.raag.music

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RaagModel(app: Application) : AndroidViewModel(app) {
    private val store=LibraryStore(app)
    private val catalog=NativeCatalog()
    private val storageLock=Mutex()
    private var playJob: Job?=null
    private var searchJob: Job?=null
    private var controller: MediaController?=null
    private var queue: List<Track> = emptyList()
    var accountExists by mutableStateOf(store.exists()); private set
    var unlocked by mutableStateOf(false); private set
    var authBusy by mutableStateOf(false); private set
    var authError by mutableStateOf(""); private set
    var name by mutableStateOf(""); private set
    var tracks by mutableStateOf<List<Track>>(emptyList()); private set
    var results by mutableStateOf<List<Track>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchNote by mutableStateOf(""); private set
    var message by mutableStateOf(""); private set
    var current by mutableStateOf<Track?>(null); private set
    var playing by mutableStateOf(false); private set
    var preparing by mutableStateOf(false); private set
    var position by mutableStateOf(0L); private set
    var duration by mutableStateOf(0L); private set
    private val listener=object: Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing=isPlaying }
        override fun onPlayerError(error: PlaybackException) {
            message="Playback failed. The recording may be unavailable or its connection may have expired. Select it again to retry."
            preparing=false
        }
        override fun onPlaybackStateChanged(playbackState: Int) { tick() }
    }
    fun attach(player: MediaController?) {
        controller?.removeListener(listener)
        controller=player
        player?.addListener(listener)
        tick()
    }
    fun authenticate(username: String,password: String,confirm: String) {
        if(authBusy)return
        if(username.isBlank() || username.length>60 || password.length !in 12..256) { authError="Enter a username and a password of 12–256 characters.";return }
        if(!accountExists && password!=confirm) { authError="The passwords do not match.";return }
        authBusy=true;authError=""
        viewModelScope.launch {
            val chars=password.toCharArray()
            try {
                val existing=accountExists
                tracks=withContext(Dispatchers.IO) {
                    if(existing)store.unlock(username.trim(),chars)
                    else {store.create(username.trim(),chars);emptyList()}
                }
                name=store.username;unlocked=true;accountExists=true
            } catch(e:Exception) {authError=e.message?:"Could not unlock the library."}
            finally {chars.fill('\u0000');authBusy=false}
        }
    }
    private suspend fun mutate(change:(List<Track>)->List<Track>) {
        storageLock.withLock {
            check(unlocked) {"Unlock your library first."}
            val next=change(tracks)
            withContext(Dispatchers.IO) {store.save(next)}
            tracks=next
        }
    }
    fun clearMessage() {message=""}
    fun search(query: String) {
        if(query.isBlank() || searching)return
        searching=true;searchNote="Searching…";results=emptyList()
        searchJob=viewModelScope.launch {
            try {results=withContext(Dispatchers.IO){catalog.search(query)};searchNote=if(results.isEmpty())"No recordings found. Try another song or artist." else "${results.size} recordings found"}
            catch(e:kotlinx.coroutines.CancellationException) {throw e}
            catch(e:Exception) {searchNote="Search is unavailable. Check your connection or try later. ${e.message.orEmpty().take(140)}"}
            finally {searching=false}
        }
    }
    fun play(track:Track,visibleQueue:List<Track> = tracks) {
        playJob?.cancel();queue=visibleQueue;preparing=true;current=track;message="Opening audio…"
        playJob=viewModelScope.launch {
            try {
                val player=checkNotNull(controller) {"The player is still starting. Try again shortly."}
                mutate { all->if(all.any {it.url==track.url})all else listOf(track)+all }
                val audio=withContext(Dispatchers.IO){catalog.resolve(track)}
                val item=MediaItem.Builder().setMediaId(track.url).setUri(audio.url)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.collection).build())
                audio.mime?.let {item.setMimeType(it)}
                player.setMediaItem(item.build());player.prepare();player.play();message=""
            } catch(e:kotlinx.coroutines.CancellationException) {throw e}
            catch(e:Exception) {message="Could not open this recording. ${e.message.orEmpty().take(180)}"}
            finally {preparing=false}
        }
    }
    fun toggle() {controller?.let {if(it.isPlaying)it.pause() else it.play()}}
    fun seek(ms:Long) {controller?.seekTo(ms);tick()}
    fun skip(direction:Int) {
        if(queue.isEmpty())return
        val index=queue.indexOfFirst {it.url==current?.url}
        play(queue[Math.floorMod(index+direction,queue.size)],queue)
    }
    fun tick() {controller?.let {position=it.currentPosition.coerceAtLeast(0);duration=it.duration.coerceAtLeast(0);playing=it.isPlaying}}
    fun favourite(track:Track) { viewModelScope.launch {
        try {mutate {all-> val existing=all.find {it.url==track.url};if(existing==null)listOf(track.copy(liked=true))+all else all.map {if(it.url==track.url)it.copy(liked=!it.liked)else it}}}
        catch(e:Exception){message=e.message?:"Could not save favourite."}
    }}
    fun edit(track:Track,title:String,collection:String) {viewModelScope.launch {
        try {require(title.isNotBlank() && title.length<=180 && collection.length<=80);mutate {all->all.map {if(it.url==track.url)it.copy(title=title.trim(),collection=collection.trim())else it}}}
        catch(e:Exception){message="Could not update the song. Check the title and collection."}
    }}
    fun remove(track:Track) {viewModelScope.launch {
        try {mutate {all->all.filterNot {it.url==track.url}};if(current?.url==track.url){controller?.stop();current=null}}
        catch(e:Exception){message="Could not remove the song."}
    }}
    fun importAudio(uris:List<Uri>) {viewModelScope.launch {
        try {
            val imported=withContext(Dispatchers.IO) {uris.map {uri->
                getApplication<Application>().contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title=getApplication<Application>().contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {cursor->if(cursor.moveToFirst())cursor.getString(0)else null}?:"Audio file"
                Track(uri.toString(),title,collection="On my phone")
            }}
            mutate {all->(imported+all).distinctBy {it.url}};message="Added ${imported.size} audio files."
        } catch(e:Exception) {message="Could not add these files. Choose audio from your Files app."}
    }}
    fun lock() {
        if(authBusy)return
        playJob?.cancel();searchJob?.cancel();controller?.stop();controller?.clearMediaItems()
        viewModelScope.launch {storageLock.withLock {store.lock();unlocked=false;name="";tracks=emptyList();results=emptyList();current=null;message=""}}
    }
}
