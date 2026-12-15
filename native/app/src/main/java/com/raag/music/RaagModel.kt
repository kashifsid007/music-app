package com.raag.music

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.*
import androidx.media3.session.MediaController
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

@androidx.annotation.OptIn(markerClass=[androidx.media3.common.util.UnstableApi::class])
class RaagModel(app: Application): AndroidViewModel(app) {
    private val store=LibraryStore(app)
    private val catalog=NativeCatalog()
    private val storageLock=Mutex()
    private var playJob: Job?=null
    private var searchJob: Job?=null
    private var controller: MediaController?=null
    private var cloudListener: ListenerRegistration?=null
    private var searchListener: ListenerRegistration?=null
    private var uid: String?=null
    private var generation=0
    private var searchVersion=0
    private var playVersion=0
    private var recordedId: String?=null
    var queue by mutableStateOf<List<Track>>(emptyList());private set
    val cloudEnabled=CloudLibrary.configured
    var accountExists by mutableStateOf(store.exists());private set
    var unlocked by mutableStateOf(false);private set
    var authBusy by mutableStateOf(true);private set
    var authError by mutableStateOf("");private set
    var name by mutableStateOf("");private set
    var tracks by mutableStateOf<List<Track>>(emptyList());private set
    var searchHistory by mutableStateOf<List<String>>(emptyList());private set
    var results by mutableStateOf<List<Track>>(emptyList());private set
    var searching by mutableStateOf(false);private set
    var searchNote by mutableStateOf("");private set
    var message by mutableStateOf("");private set
    var current by mutableStateOf<Track?>(null);private set
    var playing by mutableStateOf(false);private set
    var preparing by mutableStateOf(false);private set
    var position by mutableStateOf(0L);private set
    var duration by mutableStateOf(0L);private set
    var savedUrls by mutableStateOf<Set<String>>(emptySet());private set
    var syncNote by mutableStateOf(if(cloudEnabled)"Sync ready" else "Library on this phone");private set
    private var checkingCache=false

    init {viewModelScope.launch {
        try {
            if(cloudEnabled) CloudLibrary.auth.currentUser?.let {openCloud(it)}
            else withContext(Dispatchers.IO) {store.restore()}?.let {tracks=it;searchHistory=store.searches;name=store.username;unlocked=true}
        } catch(_:Exception) {authError="Sign in again to open your library."}
        finally {authBusy=false}
    }}
    private val listener=object: Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {playing=isPlaying;if(isPlaying)recordPlay()}
        override fun onPlayerError(error: PlaybackException) {message="Could not play this song. Check your connection or try another recording.";preparing=false}
        override fun onPlaybackStateChanged(state: Int) {tick();if(state==Player.STATE_ENDED && queue.size>1)skip(1)}
    }
    fun attach(player: MediaController?) {
        controller?.removeListener(listener);controller=player;player?.addListener(listener)
        player?.currentMediaItem?.let {item->current=tracks.find {it.url==item.mediaId}?:current}
        tick()
    }
    fun authenticate(username: String,password: String,confirm: String,create: Boolean=false) {
        if(authBusy)return
        if(username.isBlank() || username.length>120 || password.length !in 12..256) {authError="Enter your ${if(cloudEnabled)"email" else "username"} and a password of 12–256 characters.";return}
        if((create || (!cloudEnabled && !accountExists)) && password!=confirm) {authError="The passwords do not match.";return}
        authBusy=true;authError=""
        viewModelScope.launch {
            val chars=password.toCharArray()
            try {
                if(cloudEnabled) {
                    val result=if(create)CloudLibrary.auth.createUserWithEmailAndPassword(username.trim(),password).await()
                        else CloudLibrary.auth.signInWithEmailAndPassword(username.trim(),password).await()
                    openCloud(checkNotNull(result.user))
                } else {
                    tracks=withContext(Dispatchers.IO) {if(accountExists)store.unlock(username.trim(),chars)else {store.create(username.trim(),chars);emptyList()}}
                    name=store.username;searchHistory=store.searches;unlocked=true;accountExists=true
                }
            } catch(_:Exception) {authError=if(cloudEnabled)"Could not sign in. Check your email, password and connection. New accounts need email sign-in enabled for this app." else "Could not open the library. Check your username and password."}
            finally {chars.fill('\u0000');authBusy=false}
        }
    }
    private suspend fun openCloud(user: FirebaseUser) {
        cloudListener?.remove();searchListener?.remove()
        uid=user.uid
        tracks=withContext(Dispatchers.IO) {store.openCloud(user.uid,user.email.orEmpty())}
        name=store.username;searchHistory=store.searches;unlocked=true
        val activeUid=user.uid
        cloudListener=CloudLibrary.listen(activeUid,{remote,deleted->viewModelScope.launch {
            storageLock.withLock {
                if(uid!=activeUid || !unlocked)return@withLock
                val merged=tracks.associateBy {it.url}.toMutableMap()
                remote.forEach {t->if((merged[t.url]?.updatedAt?:-1)<=t.updatedAt)merged[t.url]=t}
                deleted.forEach {(url,time)->if((merged[url]?.updatedAt?:-1)<=time)merged.remove(url)}
                val next=merged.values.sortedByDescending {it.lastPlayedAt}
                withContext(Dispatchers.IO) {store.save(next)};tracks=next;syncNote="Library synced"
            }
        }},{syncNote="Sync paused · library available on this phone"})
        searchListener=CloudLibrary.listenSearches(activeUid) {history->viewModelScope.launch {
            storageLock.withLock {
                if(uid!=activeUid || !unlocked)return@withLock
                withContext(Dispatchers.IO) {store.save(tracks,history)};searchHistory=history
            }
        }}
    }
    private suspend fun mutate(change:(List<Track>)->List<Track>) {
        storageLock.withLock {
            check(unlocked) {"Sign in first."}
            val before=tracks;val next=change(before)
            withContext(Dispatchers.IO) {store.save(next)};tracks=next
            uid?.let {CloudLibrary.saveChanges(it,before,next){syncNote="Sync paused · changes kept on this phone"}}
        }
    }
    fun clearMessage() {message=""}
    fun resetPassword(email: String) {
        if(!cloudEnabled || email.isBlank())return
        CloudLibrary.auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener {authError="If this email has an account, a reset link will arrive shortly."}
    }
    fun clearSearchHistory() {viewModelScope.launch {
        storageLock.withLock {withContext(Dispatchers.IO){store.save(tracks,emptyList())};searchHistory=emptyList();uid?.let {CloudLibrary.saveSearches(it,emptyList())}}
    }}
    fun search(query: String) {
        if(query.isBlank() || query.length>200)return
        searchJob?.cancel();searching=true;searchNote="Searching…";results=emptyList()
        val active=generation
        val version=++searchVersion
        searchJob=viewModelScope.launch {
            try {
                storageLock.withLock {
                    if(!unlocked)return@launch
                    val history=rememberSearch(searchHistory,query)
                    withContext(Dispatchers.IO){store.save(tracks,history)};searchHistory=history
                    uid?.let {CloudLibrary.saveSearches(it,history)}
                }
                val found=withContext(Dispatchers.IO){catalog.search(query)}
                if(active==generation && version==searchVersion) {results=found;searchNote=if(found.isEmpty())"No songs found. Try another song or artist." else "${found.size} results"}
            } catch(e:CancellationException) {throw e}
            catch(_:Exception) {searchNote="Search unavailable. Check your connection and try again."}
            finally {if(active==generation && version==searchVersion)searching=false}
        }
    }
    fun play(track: Track,visibleQueue: List<Track> = tracks) {
        if(!unlocked)return
        playJob?.cancel();controller?.pause();queue=visibleQueue.ifEmpty {listOf(track)};preparing=true;current=track;recordedId=null
        val active=generation
        val version=++playVersion
        playJob=viewModelScope.launch {
            try {
                val player=checkNotNull(controller) {"The player is starting. Try again shortly."}
                val audio=withContext(Dispatchers.IO) {
                    if(track.local)ResolvedAudio(track.url,null)
                    else AudioCache.saved(getApplication(),track.url)?:catalog.resolve(track).also {AudioCache.remember(getApplication(),track.url,it)}
                }
                if(active!=generation || version!=playVersion)return@launch
                val item=MediaItem.Builder().setMediaId(track.url).setUri(audio.url).setCustomCacheKey(track.url)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.collection)
                        .apply {if(track.artwork.isNotBlank())setArtworkUri(Uri.parse(track.artwork))}.build())
                audio.mime?.let {item.setMimeType(it)}
                player.setMediaItem(item.build());player.prepare();player.play()
            } catch(e:CancellationException) {throw e}
            catch(e:Exception) {message="Could not open this song. ${e.message.orEmpty().take(120)}"}
            finally {if(active==generation && version==playVersion)preparing=false}
        }
    }
    private fun recordPlay() {
        val selected=current?:return
        if(recordedId==selected.url || !unlocked)return
        recordedId=selected.url
        viewModelScope.launch {
            try {mutate {all->
                val existing=all.find {it.url==selected.url}?:selected
                val now=System.currentTimeMillis()
                val updated=existing.copy(lastPlayedAt=now,playCount=existing.playCount+1,updatedAt=now)
                listOf(updated)+all.filterNot {it.url==selected.url}
            }} catch(_:Exception) {message="Could not save listening history."}
        }
    }
    fun toggle() {controller?.let {if(it.isPlaying)it.pause() else it.play()}}
    fun seek(ms: Long) {controller?.seekTo(ms);tick()}
    fun skip(direction: Int) {
        if(queue.isEmpty())return
        val index=queue.indexOfFirst {it.url==current?.url}
        play(queue[Math.floorMod(index+direction,queue.size)],queue)
    }
    fun tick() {
        controller?.let {position=it.currentPosition.coerceAtLeast(0);duration=it.duration.coerceAtLeast(0);playing=it.isPlaying}
        if(!checkingCache && unlocked) {
            checkingCache=true
            viewModelScope.launch {
                try {val keys=tracks.filterNot {it.local}.map {it.url};savedUrls=withContext(Dispatchers.IO) {keys.filter {AudioCache.complete(getApplication(),it)}.toSet()}}
                finally {checkingCache=false}
            }
        }
    }
    fun isOffline(track: Track)=track.local || track.url in savedUrls
    fun favourite(track: Track) {viewModelScope.launch {
        try {mutate {all->val existing=all.find {it.url==track.url}?:track;val updated=existing.copy(liked=!existing.liked,updatedAt=System.currentTimeMillis());listOf(updated)+all.filterNot {it.url==track.url}}}
        catch(_:Exception) {message="Could not save favourite."}
    }}
    fun edit(track: Track,title: String,collection: String) {viewModelScope.launch {
        try {require(title.isNotBlank() && title.length<=180 && collection.length<=80);mutate {all->all.map {if(it.url==track.url)it.copy(title=title.trim(),collection=collection.trim(),updatedAt=System.currentTimeMillis())else it}}}
        catch(_:Exception) {message="Could not update the song."}
    }}
    fun remove(track: Track) {viewModelScope.launch {
        try {mutate {all->all.filterNot {it.url==track.url}};if(current?.url==track.url){controller?.stop();current=null}}
        catch(_:Exception) {message="Could not remove the song."}
    }}
    fun importAudio(uris: List<Uri>) {viewModelScope.launch {
        try {
            val imported=withContext(Dispatchers.IO) {uris.map {uri->
                getApplication<Application>().contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title=getApplication<Application>().contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {c->if(c.moveToFirst())c.getString(0)else null}?:"Audio file"
                Track(uri.toString(),title,collection="On my phone",updatedAt=System.currentTimeMillis())
            }}
            mutate {all->all+imported.filter {t->all.none {it.url==t.url}}};message="Added ${imported.size} audio files."
        } catch(_:Exception) {message="Could not add these files. Choose audio from your Files app."}
    }}
    fun stopPlayback() {
        playJob?.cancel()
        controller?.stop()
        controller?.clearMediaItems()
    }
    fun lock() {
        if(authBusy)return
        generation++;playJob?.cancel();searchJob?.cancel();cloudListener?.remove();searchListener?.remove()
        stopPlayback()
        viewModelScope.launch {storageLock.withLock {if(cloudEnabled)CloudLibrary.auth.signOut();uid=null;store.lock();unlocked=false;name="";tracks=emptyList();results=emptyList();searchHistory=emptyList();current=null;message="";searching=false;savedUrls=emptySet()}}
    }
    override fun onCleared() {cloudListener?.remove();searchListener?.remove();controller?.removeListener(listener);super.onCleared()}
}
