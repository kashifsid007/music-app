package com.raag.music

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Night=Color(0xFF101124)
private val Panel=Color(0xFF1B1C34)
private val Lavender=Color(0xFFBBA6FF)
private val Muted=Color(0xFFB8B6CB)
private val Mint=Color(0xFF9DE3BD)

class MainActivity: ComponentActivity() {
    private var future: ListenableFuture<MediaController>?=null
    private var model: RaagModel?=null
    private fun importFirebaseConfig(uri: Uri?) {
        if (uri == null || CloudLibrary.configured) return
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val raw = checkNotNull(contentResolver.openInputStream(uri)).use { stream ->
                        val bytes = ByteArray(256 * 1024 + 1)
                        var size = 0
                        while (size < bytes.size) {
                            val read = stream.read(bytes, size, bytes.size - size)
                            if (read == -1) break
                            size += read
                        }
                        require(size < bytes.size)
                        String(bytes, 0, size, Charsets.UTF_8)
                    }
                    CloudLibrary.saveClientConfig(this@MainActivity, raw)
                }
                CloudLibrary.initialize(this@MainActivity)
                model?.stopPlayback()
                startActivity(Intent(this@MainActivity, MainActivity::class.java))
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "Choose the google-services.json file for com.raag.music.", Toast.LENGTH_LONG).show()
            }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state: RaagModel=viewModel();model=state
            val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(),::importFirebaseConfig)
            val connectFirebase={picker.launch(arrayOf("application/json","text/plain","application/octet-stream"))}
            LaunchedEffect(Unit) {
                val pending=MediaController.Builder(this@MainActivity,SessionToken(this@MainActivity,ComponentName(this@MainActivity,PlaybackService::class.java))).buildAsync()
                future=pending
                pending.addListener({try {state.attach(pending.get())}catch(_:Exception){state.clearMessage()}},ContextCompat.getMainExecutor(this@MainActivity))
            }
            RaagTheme {
                Surface(Modifier.fillMaxSize(),color=Night) {
                    if(state.authBusy && !state.unlocked)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                    else if(state.unlocked)LibraryScreen(state,connectFirebase)else SignIn(state,connectFirebase)
                }
            }
        }
    }
    override fun onDestroy() {model?.attach(null);future?.let {MediaController.releaseFuture(it)};super.onDestroy()}
}
@Composable fun RaagTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme=darkColorScheme(primary=Lavender,onPrimary=Night,secondary=Mint,background=Night,
        surface=Panel,onSurface=Color.White,onBackground=Color.White,surfaceVariant=Panel,onSurfaceVariant=Muted),content=content)
}
@Composable private fun SignIn(model: RaagModel,onConnectFirebase:()->Unit) {
    var username by rememberSaveable {mutableStateOf("")}
    var password by remember {mutableStateOf("")}
    var confirmation by remember {mutableStateOf("")}
    var create by rememberSaveable {mutableStateOf(false)}
    val creating=if(model.cloudEnabled)create else !model.accountExists
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF39305F),Night,Night)))
        .safeDrawingPadding().padding(26.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        item {Text("Raag",fontFamily=FontFamily.Serif,fontSize=42.sp,modifier=Modifier.padding(top=32.dp,bottom=38.dp))}
        item {Text(if(creating)"Your music.\nYour own space." else "Welcome\nback.",fontFamily=FontFamily.Serif,fontSize=44.sp,lineHeight=48.sp)}
        item {Text("Old favourites. New discoveries.",color=Muted)}
        item {OutlinedTextField(username,{username=it},label={Text(if(model.cloudEnabled)"Email" else "Username")},singleLine=true,
            keyboardOptions=KeyboardOptions(keyboardType=if(model.cloudEnabled)KeyboardType.Email else KeyboardType.Text),modifier=Modifier.fillMaxWidth())}
        item {OutlinedTextField(password,{password=it},label={Text("Password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())}
        if(creating)item {OutlinedTextField(confirmation,{confirmation=it},label={Text("Confirm password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())}
        item {Button(onClick={model.authenticate(username,password,confirmation,creating)},enabled=!model.authBusy,modifier=Modifier.fillMaxWidth().height(54.dp)){Text(if(creating)"Create account" else "Sign in")}}
        if(model.cloudEnabled)item {Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(onClick={create=!create}){Text(if(create)"I have an account" else "Create account")};if(!create)TextButton(onClick={model.resetPassword(username)}){Text("Forgot password?")}}}
        if(model.authError.isNotBlank())item {Text(model.authError,color=MaterialTheme.colorScheme.error)}
        item {Text("Use at least 12 characters. You’ll stay signed in on this phone until you sign out or remove the app’s data.",fontSize=12.sp,color=Muted)}
        if(!model.cloudEnabled)item {
            TextButton(onClick=onConnectFirebase){Text("Connect Firebase")}
            Text("Choose your project's google-services.json to sign in with email and sync across devices.",fontSize=12.sp,color=Muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun LibraryScreen(model: RaagModel,onConnectFirebase:()->Unit) {
    var tab by rememberSaveable {mutableIntStateOf(0)}
    var query by rememberSaveable {mutableStateOf("")}
    var libraryQuery by rememberSaveable {mutableStateOf("")}
    var filter by rememberSaveable {mutableStateOf("All")}
    var account by remember {mutableStateOf(false)}
    var expanded by remember {mutableStateOf(false)}
    var edit by remember {mutableStateOf<Track?>(null)}
    val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {if(it.isNotEmpty())model.importAudio(it)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){model.tick();delay(1500)}}}
    val snack=remember {SnackbarHostState()}
    LaunchedEffect(model.message) {if(model.message.isNotBlank()){snack.showSnackbar(model.message);model.clearMessage()}}
    fun find(value: String) {query=value;tab=1;model.search(value)}
    Scaffold(containerColor=Night,snackbarHost={SnackbarHost(snack)},bottomBar={Column(Modifier.background(Night)) {
        model.current?.let {track->MiniPlayer(model,track){expanded=true}}
        NavigationBar(containerColor=Night,tonalElevation=0.dp) {
            listOf("Home","Search","Library").forEachIndexed {index,label->
                val icon=when(index){0->Icons.Default.Home;1->Icons.Default.Search;else->Icons.Default.LibraryMusic}
                NavigationBarItem(selected=tab==index,onClick={tab=index},icon={Icon(icon,label)},label={Text(label)},
                    colors=NavigationBarItemDefaults.colors(indicatorColor=Panel,selectedIconColor=Lavender,selectedTextColor=Lavender,unselectedIconColor=Muted,unselectedTextColor=Muted))
            }
        }
    }}) {padding->
        LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
            item {Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=22.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(if(tab==0)"Raag" else if(tab==1)"Search" else "Your library",fontFamily=FontFamily.Serif,fontSize=32.sp,modifier=Modifier.weight(1f))
                IconButton(onClick={account=true},modifier=Modifier.background(Brush.linearGradient(listOf(Color(0xFF67568C),Color(0xFF383355))),CircleShape)) {
                    Text(model.name.firstOrNull()?.uppercase()?: "R",color=Color.White,fontWeight=FontWeight.Bold)
                }
            }}
            when(tab) {
                0->{
                    item {Box(Modifier.padding(horizontal=18.dp).fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp))) {
                        MoonArt(Modifier.fillMaxSize())
                        Column(Modifier.padding(22.dp)) {Text("YOUR DAILY SOUNDTRACK",color=Color.White.copy(alpha=.7f),fontSize=10.sp,letterSpacing=2.sp)
                            Text("Find your\nevening.",fontFamily=FontFamily.Serif,fontSize=38.sp,lineHeight=40.sp,modifier=Modifier.padding(top=10.dp))
                            Text("Pick up where the music left off.",color=Color.White.copy(alpha=.75f),fontSize=12.sp,modifier=Modifier.padding(top=10.dp))}
                    }}
                    item {Surface(onClick={tab=1},shape=RoundedCornerShape(28.dp),color=Panel,modifier=Modifier.padding(horizontal=20.dp).fillMaxWidth()) {
                        Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Search,null,tint=Muted);Text("Search songs, artists and more",color=Muted,fontSize=14.sp)}
                    }}
                    item {LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        items(listOf("Hindi","Punjabi","Urdu","Global","Tamil","K-pop")) {language->SuggestionChip(onClick={find(if(language=="Global")"world music" else "$language songs")},label={Text(language)})}
                    }}
                    item {Section("Recently played",onMore={tab=2;filter="All"})}
                    item {AlbumRail(model,recentTracks(model.tracks).take(12),"Play a song to start your listening history."){model.play(it,recentTracks(model.tracks))}}
                    item {Section("Your favourites",onMore={tab=2;filter="Favourites"})}
                    item {AlbumRail(model,model.tracks.filter {it.liked}.take(12),"Tap a heart to keep your favourites close."){model.play(it,model.tracks.filter {t->t.liked})}}
                    if(model.tracks.any {model.isOffline(it)}) {
                        item {Section("Saved on this phone",onMore={tab=2;filter="Offline"})}
                        item {AlbumRail(model,model.tracks.filter {model.isOffline(it)}.take(12),""){model.play(it,model.tracks.filter {t->model.isOffline(t)})}}
                    }
                    item {Section("Across the world")}
                    item {LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        items(listOf("Golden classics","Urdu ghazals","Japanese city pop","Arabic classics","Brazilian samba")){idea->Surface(onClick={find(idea)},shape=RoundedCornerShape(16.dp),color=Panel,modifier=Modifier.width(148.dp).height(86.dp)) {Box(Modifier.padding(16.dp),contentAlignment=Alignment.BottomStart){Text(idea,fontFamily=FontFamily.Serif,fontSize=20.sp)}}}
                    }}
                }
                1->{
                    item {SearchBox(query,{if(it.length<=200)query=it},"Song, artist or language",onSearch={model.search(query)})}
                    if(model.searchHistory.isNotEmpty()) {
                        item {Row(Modifier.padding(horizontal=22.dp).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Recent searches",modifier=Modifier.weight(1f),fontSize=18.sp);TextButton(onClick={model.clearSearchHistory()}){Text("Clear")}}}
                        item {LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){items(model.searchHistory){value->SuggestionChip(onClick={find(value)},label={Text(value,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.widthIn(max=170.dp))})}}}
                    }
                    if(model.searching)item {LinearProgressIndicator(Modifier.padding(horizontal=22.dp).fillMaxWidth())}
                    if(model.searchNote.isNotBlank())item {Text(model.searchNote,modifier=Modifier.padding(horizontal=22.dp),color=Muted,fontSize=12.sp)}
                    if(model.results.isEmpty() && !model.searching)item {EmptyState("What sounds good?","Search for an old favourite or discover something new.")}
                    items(model.results,key={it.url}) {track->SongRow(model,track,onPlay={model.play(model.tracks.find {it.url==track.url}?:track,model.results)},onEdit={edit=it})}
                }
                2->{
                    item {Row(Modifier.padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            listOf("All","Favourites","Offline").forEach {value->FilterChip(selected=filter==value,onClick={filter=value},label={Text(value)})}
                        }
                        IconButton(onClick={importer.launch(arrayOf("audio/*"))}){Icon(Icons.Default.Add,"Add audio from phone")}
                    }}
                    item {SearchBox(libraryQuery,{libraryQuery=it},"Find in your library",onSearch={})}
                    val visible=model.tracks.filter {t->(filter!="Favourites" || t.liked) && (filter!="Offline" || model.isOffline(t)) && (t.title+t.artist+t.collection).contains(libraryQuery,true)}.sortedByDescending {it.lastPlayedAt}
                    item {Text("${visible.size} songs",color=Muted,fontSize=12.sp,modifier=Modifier.padding(horizontal=22.dp))}
                    if(visible.isEmpty())item {EmptyState(if(filter=="Offline")"Music for offline moments" else "Make this space yours",if(filter=="Offline")"Songs appear here once their audio is fully saved. You can also add files from your phone." else "Search for music, tap a heart, or add audio using +.")}
                    items(visible,key={it.url}) {track->SongRow(model,track,onPlay={model.play(track,visible)},onEdit={edit=it})}
                }
            }
        }
    }
    if(account)AlertDialog(onDismissRequest={account=false},title={Text("Your music space")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(model.name);Text(model.syncNote,color=Lavender)
        if(!model.cloudEnabled)TextButton(onClick={account=false;onConnectFirebase()}){Text("Connect Firebase")}
        Text("Sign-in is remembered on this phone. Signing out or clearing app data requires another sign-in.",fontSize=13.sp)
        Text("Audio saves automatically while listening, up to 512 MB shared space. The oldest audio may be replaced. Only complete recordings show as saved. Imported files stay in their original folders.",fontSize=13.sp)
        Text("Raag 0.6 · Kotlin for Android\nOpen source under GPL-3.0. Use recordings you’re authorized to access.",fontSize=11.sp,color=Muted)
    }},confirmButton={TextButton(onClick={account=false}){Text("Close")}},dismissButton={TextButton(onClick={account=false;model.lock()}){Icon(Icons.AutoMirrored.Filled.Logout,null,modifier=Modifier.size(16.dp));Spacer(Modifier.width(6.dp));Text("Sign out")}})
    if(expanded && model.current!=null)FullPlayer(model){expanded=false}
    edit?.let {track->EditSong(model,track){edit=null}}
}

@Composable private fun MoonArt(modifier: Modifier=Modifier) {
    Canvas(modifier.background(Brush.verticalGradient(listOf(Color(0xFF635199),Color(0xFF262547),Night)))) {
        drawCircle(Color(0xFFD8C9F5),radius=size.width*.07f,center=Offset(size.width*.81f,size.height*.28f))
        val back=androidx.compose.ui.graphics.Path().apply {moveTo(0f,size.height*.8f);lineTo(size.width*.25f,size.height*.5f);lineTo(size.width*.5f,size.height*.77f);lineTo(size.width*.73f,size.height*.58f);lineTo(size.width,size.height*.8f);lineTo(size.width,size.height);lineTo(0f,size.height);close()}
        drawPath(back,Color(0xFF383653))
        val front=androidx.compose.ui.graphics.Path().apply {moveTo(0f,size.height*.93f);lineTo(size.width*.18f,size.height*.74f);lineTo(size.width*.47f,size.height*.94f);lineTo(size.width*.82f,size.height*.7f);lineTo(size.width,size.height*.87f);lineTo(size.width,size.height);lineTo(0f,size.height);close()}
        drawPath(front,Color(0xFF191C35))
    }
}
@Composable private fun Artwork(track: Track,modifier: Modifier=Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp))) {
        MoonArt(Modifier.fillMaxSize())
        if(track.artwork.isNotBlank())AsyncImage(model=track.artwork,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
        else Icon(Icons.Default.MusicNote,null,tint=Lavender.copy(alpha=.7f),modifier=Modifier.align(Alignment.Center).size(32.dp))
    }
}
@Composable private fun Section(title: String,onMore:(()->Unit)?=null) {
    Row(Modifier.fillMaxWidth().padding(horizontal=22.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,fontSize=22.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
        if(onMore!=null)TextButton(onClick=onMore,contentPadding=PaddingValues(0.dp)){Text("See all",fontSize=12.sp)}
    }
}
@Composable private fun AlbumRail(model: RaagModel,tracks: List<Track>,empty: String,onPlay:(Track)->Unit) {
    if(tracks.isEmpty()) {Text(empty,color=Muted,fontSize=13.sp,modifier=Modifier.padding(horizontal=22.dp,vertical=12.dp));return}
    LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        items(tracks,key={it.url}) {t->Column(Modifier.width(142.dp).clickable {onPlay(t)}) {
            Artwork(t,Modifier.size(142.dp));Text(t.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,modifier=Modifier.padding(top=10.dp));
            Row(verticalAlignment=Alignment.CenterVertically) {if(model.isOffline(t))Icon(Icons.Default.CheckCircle,null,tint=Mint,modifier=Modifier.size(12.dp));Text(t.artist.ifBlank {"On this phone"},maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=11.sp,color=Muted,modifier=Modifier.padding(top=3.dp,start=3.dp))}
        }}
    }
}
@Composable private fun SearchBox(value: String,onChange:(String)->Unit,hint: String,onSearch:()->Unit) {
    OutlinedTextField(value,onChange,placeholder={Text(hint,fontSize=14.sp)},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true,
        shape=RoundedCornerShape(24.dp),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={onSearch()}),
        trailingIcon={if(value.isNotBlank())IconButton(onClick=onSearch){Icon(Icons.AutoMirrored.Filled.ArrowForward,"Search")}},modifier=Modifier.padding(horizontal=20.dp).fillMaxWidth())
}
@Composable private fun EmptyState(title: String,body: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(Icons.Default.Headphones,null,tint=Lavender,modifier=Modifier.size(44.dp));Text(title,fontFamily=FontFamily.Serif,fontSize=26.sp,modifier=Modifier.padding(top=18.dp,bottom=10.dp));Text(body,color=Muted,fontSize=14.sp)
    }
}
@Composable private fun SongRow(model: RaagModel,track: Track,onPlay:()->Unit,onEdit:(Track)->Unit) {
    val saved=model.tracks.find {it.url==track.url}?:track
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp).heightIn(min=68.dp),verticalAlignment=Alignment.CenterVertically) {
        Artwork(saved,Modifier.size(56.dp).clickable(onClick=onPlay))
        Column(Modifier.weight(1f).clickable(onClick=onPlay).padding(start=12.dp,end=4.dp)) {
            Text(saved.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp,color=if(model.current?.url==track.url)Lavender else Color.White)
            Row(verticalAlignment=Alignment.CenterVertically){if(model.isOffline(track))Icon(Icons.Default.CheckCircle,null,tint=Mint,modifier=Modifier.size(12.dp));Text(saved.artist.ifBlank {"On this phone"},maxLines=1,overflow=TextOverflow.Ellipsis,color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=4.dp,start=3.dp))}
        }
        IconButton(onClick={model.favourite(saved)}){Icon(if(saved.liked)Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Favourite ${saved.title}",tint=if(saved.liked)Lavender else Muted,modifier=Modifier.size(21.dp))}
        if(model.tracks.any {it.url==track.url})IconButton(onClick={onEdit(saved)},modifier=Modifier.width(32.dp)){Icon(Icons.Default.MoreVert,"Edit ${saved.title}",tint=Muted)}
    }
}
@Composable private fun MiniPlayer(model: RaagModel,track: Track,onOpen:()->Unit) {
    Surface(onClick=onOpen,color=Color(0xFF2D2947),shape=RoundedCornerShape(14.dp),modifier=Modifier.padding(horizontal=10.dp,vertical=4.dp).fillMaxWidth()) {
        Column {
            Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
                Artwork(track,Modifier.size(46.dp));Column(Modifier.weight(1f).padding(horizontal=12.dp)) {Text(track.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp);Text(if(model.preparing)"Opening…" else track.artist,maxLines=1,fontSize=11.sp,color=Muted)}
                IconButton(onClick={model.toggle()},enabled=!model.preparing){Icon(if(model.playing)Icons.Default.Pause else Icons.Default.PlayArrow,"Play or pause",tint=Lavender)}
            }
            LinearProgressIndicator(progress={if(model.duration>0)(model.position.toFloat()/model.duration).coerceIn(0f,1f)else 0f},modifier=Modifier.fillMaxWidth().height(2.dp),trackColor=Panel)
        }
    }
}
@Composable private fun FullPlayer(model: RaagModel,onClose:()->Unit) {
    val track=model.current?:return
    val saved=model.tracks.find {it.url==track.url}?:track
    var queue by remember {mutableStateOf(false)}
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF413663),Night,Night))).safeDrawingPadding()) {
        val artSide=(maxHeight-505.dp).coerceAtLeast(128.dp).coerceAtMost((maxWidth-52.dp).coerceAtLeast(128.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=26.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onClose){Icon(Icons.Default.KeyboardArrowDown,"Close player")}
                Text("NOW PLAYING",fontSize=11.sp,letterSpacing=2.sp,modifier=Modifier.weight(1f).padding(start=16.dp))
                IconButton(onClick={queue=true}){Icon(Icons.AutoMirrored.Filled.QueueMusic,"Open queue")}
            }
            Spacer(Modifier.height(8.dp));Artwork(track,Modifier.size(artSide));Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {Text(track.title,fontFamily=FontFamily.Serif,fontSize=28.sp,maxLines=2,overflow=TextOverflow.Ellipsis);Text(track.artist,color=Muted,fontSize=15.sp,modifier=Modifier.padding(top=8.dp))}
                IconButton(onClick={model.favourite(saved)}){Icon(if(saved.liked)Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Favourite song",tint=Lavender)}
            }
            Spacer(Modifier.height(12.dp))
            var drag by remember(track.url){mutableStateOf<Float?>(null)}
            Slider(value=drag?:model.position.toFloat().coerceAtMost(model.duration.coerceAtLeast(1).toFloat()),onValueChange={drag=it},onValueChangeFinished={drag?.let {model.seek(it.toLong())};drag=null},valueRange=0f..model.duration.coerceAtLeast(1).toFloat(),enabled=model.duration>0)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(timeLabel(model.position),fontSize=12.sp,color=Muted);Text(timeLabel(model.duration),fontSize=12.sp,color=Muted)}
            Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick={model.skip(-1)},enabled=!model.preparing){Icon(Icons.Default.SkipPrevious,"Previous song",modifier=Modifier.size(34.dp))}
                FilledIconButton(onClick={model.toggle()},enabled=!model.preparing,modifier=Modifier.size(68.dp)){Icon(if(model.playing)Icons.Default.Pause else Icons.Default.PlayArrow,"Play or pause",modifier=Modifier.size(40.dp))}
                IconButton(onClick={model.skip(1)},enabled=!model.preparing){Icon(Icons.Default.SkipNext,"Next song",modifier=Modifier.size(34.dp))}
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Surface(color=Panel,shape=RoundedCornerShape(14.dp),modifier=Modifier.weight(1f)) {
                    Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Icon(if(model.isOffline(track))Icons.Default.CheckCircle else Icons.Default.CloudDownload,null,tint=if(model.isOffline(track))Mint else Lavender,modifier=Modifier.size(20.dp))
                        Text(if(track.local)"On your phone" else if(model.isOffline(track))"Saved on this phone" else if(model.playing)"Saving for replay…" else "Not fully saved",fontSize=12.sp,maxLines=2)
                    }
                }
                TextButton(onClick={queue=true}){Icon(Icons.AutoMirrored.Filled.QueueMusic,null);Spacer(Modifier.width(6.dp));Text("Queue")}
            }
            Spacer(Modifier.height(16.dp))
        }
        }
        if(queue)AlertDialog(onDismissRequest={queue=false},title={Text("Your queue")},text={LazyColumn(Modifier.heightIn(max=380.dp)) {items(model.queue,key={it.url}) {t->TextButton(onClick={model.play(t,model.queue);queue=false}){Text(t.title,maxLines=2,overflow=TextOverflow.Ellipsis)}}}},confirmButton={TextButton(onClick={queue=false}){Text("Close")}})
    }
}
@Composable private fun EditSong(model: RaagModel,track: Track,onClose:()->Unit) {
    var title by remember(track.url){mutableStateOf(track.title)}
    var collection by remember(track.url){mutableStateOf(track.collection)}
    var remove by remember {mutableStateOf(false)}
    AlertDialog(onDismissRequest=onClose,title={Text(if(remove)"Remove saved song?" else "Edit song")},text={
        if(remove)Text("This removes the library entry. Audio files you imported stay in their original folders.")
        else Column(verticalArrangement=Arrangement.spacedBy(12.dp)){OutlinedTextField(title,{if(it.length<=180)title=it},label={Text("Song title")});OutlinedTextField(collection,{if(it.length<=80)collection=it},label={Text("Collection")});TextButton(onClick={remove=true}){Text("Remove from library")}}
    },confirmButton={TextButton(onClick={if(remove)model.remove(track)else model.edit(track,title,collection);onClose()},enabled=remove || title.isNotBlank()){Text(if(remove)"Remove" else "Save")}},dismissButton={TextButton(onClick=onClose){Text("Cancel")}})
}
fun timeLabel(milliseconds: Long): String {val seconds=milliseconds.coerceAtLeast(0)/1000;return "%d:%02d".format(seconds/60,seconds%60)}
