package com.raag.music

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryMusic
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var controllerFuture:ListenableFuture<MediaController>?=null
    private var model:RaagModel?=null
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state:RaagModel=viewModel();model=state
            LaunchedEffect(Unit) {connect(state)}
            RaagTheme {Surface(Modifier.fillMaxSize(),color=Paper){if(state.unlocked)LibraryScreen(state)else SignIn(state)}}
        }
    }
    private fun connect(state:RaagModel) {
        val token=SessionToken(this,ComponentName(this,PlaybackService::class.java))
        val future=MediaController.Builder(this,token).buildAsync();controllerFuture=future
        future.addListener({try {state.attach(future.get())}catch(_:Exception){state.clearMessage()}},ContextCompat.getMainExecutor(this))
    }
    override fun onDestroy() {
        model?.attach(null)
        controllerFuture?.let {MediaController.releaseFuture(it)}
        super.onDestroy()
    }
}
private val Green=Color(0xFF123D33)
private val Paper=Color(0xFFF5F3EB)
private val Orange=Color(0xFFF0774D)
@Composable fun RaagTheme(content:@Composable()->Unit) {
    MaterialTheme(colorScheme=lightColorScheme(primary=Green,secondary=Orange,background=Paper,surface=Paper),content=content)
}
@Composable private fun SignIn(model:RaagModel) {
    var username by rememberSaveable {mutableStateOf("")}
    var password by remember {mutableStateOf("")}
    var confirmation by remember {mutableStateOf("")}
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item {Text("◉ raag",fontSize=40.sp,fontFamily=FontFamily.Serif,color=Green,modifier=Modifier.padding(top=28.dp,bottom=36.dp))}
        item {Text(if(model.accountExists)"Your music awaits."else"Welcome to your rhythm.",fontSize=40.sp,fontFamily=FontFamily.Serif)}
        item {Text("A personal music library on your phone.",color=Green.copy(alpha=.65f))}
        item {OutlinedTextField(username,{username=it},label={Text("Username")},singleLine=true,modifier=Modifier.fillMaxWidth())}
        item {OutlinedTextField(password,{password=it},label={Text("Password")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth())}
        if(!model.accountExists)item {OutlinedTextField(confirmation,{confirmation=it},label={Text("Confirm password")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth())}
        item {Button(onClick={model.authenticate(username,password,confirmation)},enabled=!model.authBusy,modifier=Modifier.fillMaxWidth().height(52.dp)){Text(if(model.authBusy)"Opening…"else if(model.accountExists)"Unlock library"else"Create my library")}}
        if(model.authError.isNotBlank())item {Text(model.authError,color=MaterialTheme.colorScheme.error)}
        item {Text("Use a unique password of at least 12 characters. Library details are encrypted on this phone. There is no cloud sync or password recovery.",fontSize=12.sp,color=Green.copy(alpha=.65f))}
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun LibraryScreen(model:RaagModel) {
    var tab by rememberSaveable {mutableIntStateOf(0)}
    var query by rememberSaveable {mutableStateOf("")}
    var libraryQuery by rememberSaveable {mutableStateOf("")}
    var about by remember {mutableStateOf(false)}
    var playerExpanded by remember {mutableStateOf(false)}
    var editTrack by remember {mutableStateOf<Track?>(null)}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.isNotEmpty())model.importAudio(uris)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){model.tick();delay(1000)}}}
    val snacks=remember {SnackbarHostState()}
    LaunchedEffect(model.message) {if(model.message.isNotBlank())snacks.showSnackbar(model.message)}
    Scaffold(
        containerColor=Paper,
        snackbarHost={SnackbarHost(snacks)},
        topBar={TopAppBar(title={Text("◉ raag",fontFamily=FontFamily.Serif,fontSize=32.sp)},actions={
            IconButton(onClick={about=true}){Icon(Icons.Default.Info,"About and privacy")}
            IconButton(onClick={model.lock()}){Icon(Icons.AutoMirrored.Filled.Logout,"Lock library")}
        },colors=TopAppBarDefaults.topAppBarColors(containerColor=Paper))},
        bottomBar={Column {
            model.current?.let {track->
                Surface(color=Green,shape=RoundedCornerShape(16.dp),modifier=Modifier.padding(horizontal=12.dp,vertical=6.dp).fillMaxWidth().clickable {playerExpanded=true}){
                    Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(Icons.Default.Album,null,tint=Orange,modifier=Modifier.size(42.dp))
                        Column(Modifier.weight(1f).padding(horizontal=10.dp)){Text(track.title,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis);Text(if(model.preparing)"Opening audio…"else track.artist,color=Color.White.copy(alpha=.7f),fontSize=11.sp,maxLines=1)}
                        IconButton(onClick={model.toggle()},enabled=!model.preparing){Icon(if(model.playing)Icons.Default.Pause else Icons.Default.PlayArrow,"Play or pause",tint=Color.White)}
                    }
                }
            }
            NavigationBar(containerColor=Paper){
                val icons=listOf(Icons.Default.Home,Icons.Default.Search,Icons.AutoMirrored.Filled.LibraryMusic,Icons.Default.FavoriteBorder)
                listOf("Home","Discover","Library","Favourites").forEachIndexed {index,label->NavigationBarItem(selected=tab==index,onClick={tab=index},icon={Icon(icons[index],label)},label={Text(label,fontSize=10.sp)})}
            }
        }}
    ) {padding->
        val visible=when(tab){0->model.tracks.take(8);1->model.results;2->model.tracks.filter {(it.title+it.artist+it.collection).contains(libraryQuery,true)};else->model.tracks.filter {it.liked}}
        LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            when(tab) {
                0->{
                    item {Surface(color=Color(0xFFF4D294),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(26.dp)){Text("A WORLD OF MUSIC",fontSize=10.sp,letterSpacing=2.sp);Text("Find your\nnext feeling.",fontSize=46.sp,lineHeight=48.sp,fontFamily=FontFamily.Serif,modifier=Modifier.padding(vertical=15.dp));Text("Old favourites. New discoveries.");Button(onClick={tab=1},modifier=Modifier.padding(top=16.dp)){Text("Explore music")}}
                    }}
                    item {Text("Across the world",fontSize=26.sp,fontFamily=FontFamily.Serif)}
                    item {Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        listOf("Hindi classics","Urdu ghazals","Punjabi songs","West African music","Japanese city pop","Arabic classics","Brazilian samba").forEach {idea->AssistChip(onClick={query=idea;tab=1;model.search(idea)},label={Text(idea)})}
                    }}
                    item {Text("Recently added",fontSize=26.sp,fontFamily=FontFamily.Serif)}
                }
                1->{
                    item {Text("A world to discover.",fontSize=36.sp,fontFamily=FontFamily.Serif)}
                    item {OutlinedTextField(query,{if(it.length<=200)query=it},label={Text("Song, artist or language")},singleLine=true,trailingIcon={IconButton(onClick={model.search(query)},enabled=!model.searching){Icon(Icons.Default.Search,"Search recordings")}},keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={model.search(query)}),modifier=Modifier.fillMaxWidth())}
                    if(model.searching)item {LinearProgressIndicator(modifier=Modifier.fillMaxWidth())}
                    if(model.searchNote.isNotBlank())item {Text(model.searchNote,fontSize=13.sp)}
                    item {Text("Results come from an independent source extractor. Availability can change.",fontSize=12.sp,color=Green.copy(alpha=.6f))}
                }
                2->{
                    item {Row(verticalAlignment=Alignment.CenterVertically){Text("My library",fontSize=36.sp,fontFamily=FontFamily.Serif,modifier=Modifier.weight(1f));FilledTonalButton(onClick={import.launch(arrayOf("audio/*"))}){Text("＋ Audio")}}}
                    item {OutlinedTextField(libraryQuery,{libraryQuery=it},label={Text("Search your library")},singleLine=true,modifier=Modifier.fillMaxWidth())}
                }
                else->item {Text("Favourites",fontSize=36.sp,fontFamily=FontFamily.Serif)}
            }
            if(visible.isEmpty() && !model.searching)item {Text(when(tab){1->"Search for a song or artist to begin.";3->"Tap a heart beside a song to keep it here.";else->"Your library starts here. Search online or add audio from your phone."},modifier=Modifier.padding(vertical=24.dp),color=Green.copy(alpha=.65f))}
            items(visible,key={it.url}) {track->
                val saved=model.tracks.find {it.url==track.url}
                Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()) {
                    IconButton(onClick={model.play(saved?:track,visible)}){Icon(Icons.Default.PlayCircle,"Play ${track.title}",tint=Green,modifier=Modifier.size(38.dp))}
                    Column(Modifier.weight(1f).clickable {model.play(saved?:track,visible)}.padding(horizontal=8.dp)){
                        Text(saved?.title?:track.title,maxLines=2,fontSize=15.sp)
                        Text(listOf(track.artist,if(track.local)"On my phone"else"Online audio").filter {it.isNotBlank()}.joinToString(" · "),fontSize=11.sp,color=Green.copy(alpha=.65f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    IconButton(onClick={model.favourite(saved?:track)}){Icon(if(saved?.liked==true)Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Favourite ${track.title}",tint=if(saved?.liked==true)Orange else Green)}
                    if(saved!=null)IconButton(onClick={editTrack=saved}){Icon(Icons.Default.MoreVert,"Edit ${track.title}")}
                }
                HorizontalDivider(color=Green.copy(alpha=.1f))
            }
        }
    }
    if(about)AlertDialog(onDismissRequest={about=false},title={Text("Your music space")},text={Text("Signed in as ${model.name}\n\nRaag is a native Kotlin Android app. Processing runs inside the app. Playback uses Android's media service.\n\nLibrary details are encrypted on this phone. Imported files stay in their original locations. No cloud account or password recovery is provided.\n\nOnline requests go to the music source. Extraction may stop working when that source changes. Use recordings you are authorized to access.\n\nOpen-source components include NewPipeExtractor (GPL-3.0), Media3 and Jetpack Compose. Source and licenses are included with the project.")},confirmButton={TextButton(onClick={about=false}){Text("Close")}})
    if(playerExpanded && model.current!=null)ModalBottomSheet(onDismissRequest={playerExpanded=false},containerColor=Paper){
        val track=model.current!!
        Column(Modifier.fillMaxWidth().padding(26.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Icon(Icons.Default.Album,null,tint=Green,modifier=Modifier.size(150.dp).padding(15.dp))
            Text(track.title,fontSize=28.sp,fontFamily=FontFamily.Serif);Text(track.artist,modifier=Modifier.padding(top=8.dp))
            if(model.preparing) {LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=20.dp));Text("Opening audio…")}
            var drag by remember {mutableStateOf<Float?>(null)}
            Slider(value=drag?:model.position.toFloat().coerceAtMost(model.duration.coerceAtLeast(1).toFloat()),onValueChange={drag=it},onValueChangeFinished={drag?.let {model.seek(it.toLong())};drag=null},valueRange=0f..model.duration.coerceAtLeast(1).toFloat(),enabled=model.duration>0)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(timeLabel(model.position),fontSize=12.sp);Text(timeLabel(model.duration),fontSize=12.sp)}
            Row(Modifier.fillMaxWidth().padding(vertical=20.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick={model.skip(-1)},enabled=!model.preparing){Icon(Icons.Default.SkipPrevious,"Previous song")}
                FilledIconButton(onClick={model.toggle()},enabled=!model.preparing,modifier=Modifier.size(62.dp)){Icon(if(model.playing)Icons.Default.Pause else Icons.Default.PlayArrow,"Play or pause")}
                IconButton(onClick={model.skip(1)},enabled=!model.preparing){Icon(Icons.Default.SkipNext,"Next song")}
            }
        }
    }
    editTrack?.let {track->
        var title by remember(track.url){mutableStateOf(track.title)}
        var collection by remember(track.url){mutableStateOf(track.collection)}
        var confirmRemove by remember(track.url){mutableStateOf(false)}
        AlertDialog(onDismissRequest={editTrack=null},title={Text(if(confirmRemove)"Remove saved song?"else"Edit song")},text={
            if(confirmRemove)Text("This removes the library entry. Your original audio file stays on your phone.")
            else Column {OutlinedTextField(title,{if(it.length<=180)title=it},label={Text("Song title")});OutlinedTextField(collection,{if(it.length<=80)collection=it},label={Text("Collection")});TextButton(onClick={confirmRemove=true}){Text("Remove from library")}}
        },confirmButton={TextButton(onClick={if(confirmRemove)model.remove(track)else model.edit(track,title,collection);editTrack=null},enabled=confirmRemove||title.isNotBlank()){Text(if(confirmRemove)"Remove"else"Save")}},dismissButton={TextButton(onClick={editTrack=null}){Text("Cancel")}})
    }
}
fun timeLabel(milliseconds:Long):String {val seconds=milliseconds.coerceAtLeast(0)/1000;return "%d:%02d".format(seconds/60,seconds%60)}
