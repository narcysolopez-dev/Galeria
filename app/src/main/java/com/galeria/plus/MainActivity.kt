@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.galeria.plus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.datastore.preferences.core.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

private val blue = Color(0xFF2979FF)
fun themeMode(value: String?): String = when(value) {
    "dark", "Oscuro" -> "dark"
    "light", "Claro" -> "light"
    else -> "system"
}
fun themeLabel(value: String?): String = when(themeMode(value)) {
    "dark" -> "Oscuro"
    "light" -> "Claro"
    else -> "Automático"
}

class MainActivity : ComponentActivity() {
    var viewerActive by mutableStateOf(false)
        private set

    fun updateViewerVisibility(active: Boolean) { viewerActive = active }

    @Suppress("DEPRECATION")
    fun applySystemBars(dark: Boolean, immersive: Boolean = false) {
        val color = if(dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        if(Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = color
            window.navigationBarColor = color
        }
        if(Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if(immersive) hide(WindowInsetsCompat.Type.systemBars())
            else show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val cachedTheme = getSharedPreferences("appearance", MODE_PRIVATE).getString("tema", "system")
        val startupDark = when(themeMode(cachedTheme)) { "dark" -> true; "light" -> false; else -> systemDark }
        window.setBackgroundDrawable(ColorDrawable(if(startupDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE))
        applySystemBars(startupDark)
        setContent {
            val prefState by this.prefs.data.collectAsState(initial = null)
            val systemIsDark = isSystemInDarkTheme()
            val mode = themeMode(prefState?.get(Pref.theme) ?: if(prefState == null) cachedTheme else "system")
            val dark = when(mode) { "dark" -> true; "light" -> false; else -> systemIsDark }
            val preferences = prefState
            SideEffect {
                window.setBackgroundDrawable(ColorDrawable(if(dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE))
                if(!viewerActive) applySystemBars(dark)
            }
            LaunchedEffect(preferences != null, preferences?.get(Pref.theme)) {
                if(preferences != null) {
                    val canonical = themeMode(preferences[Pref.theme])
                    getSharedPreferences("appearance", MODE_PRIVATE).edit().putString("tema", canonical).apply()
                    if(preferences[Pref.theme] != canonical) this@MainActivity.prefs.edit { it[Pref.theme] = canonical }
                }
            }
            val scheme = if(dark) darkColorScheme(primary=blue,onPrimary=Color.White,background=Color.Black,surface=Color(0xFF252728),surfaceVariant=Color(0xFF1F1F1F),onBackground=Color.White,onSurface=Color.White,onSurfaceVariant=Color(0xFF9E9E9E)) else lightColorScheme(primary=blue,onPrimary=Color.White,background=Color.White,surface=Color(0xFFF2F2F2),surfaceVariant=Color(0xFFF2F2F2),onBackground=Color.Black,onSurface=Color.Black,onSurfaceVariant=Color(0xFF616161))
            MaterialTheme(colorScheme=scheme) {
                // Esperar la primera lectura real de DataStore antes de mostrar la galería.
                if(preferences != null) Gallery(preferences)
                else Box(Modifier.fillMaxSize().background(scheme.background))
            }
        }
    }
}
private fun permissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO)
    Build.VERSION.SDK_INT <= 28 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE,Manifest.permission.WRITE_EXTERNAL_STORAGE)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}
private data class Album(val name: String,val media: List<Medium>,val video: Boolean=false)
private data class Viewing(val items: List<Medium>,val index: Int)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable private fun Gallery(settings: Preferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current
    var refresh by remember { mutableIntStateOf(0) }
    val allowed = remember(refresh) { permissions().any { ContextCompat.checkSelfPermission(context,it)==PackageManager.PERMISSION_GRANTED && it!=Manifest.permission.WRITE_EXTERNAL_STORAGE } }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _,event -> if(event == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    var requested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if(!allowed && !requested) { requested=true; request.launch(permissions()) } }
    val all by remember(allowed,refresh) {
        if(allowed) mediaChanges(context).mapLatest { readMedia(context) }.catch { emit(emptyList()) }
        else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial=emptyList())
    val loader = remember { ImageLoader.Builder(context.applicationContext).components { add(VideoFrameDecoder.Factory()) }.build() }
    DisposableEffect(loader) { onDispose { loader.shutdown() } }
    val pages = rememberPagerState { 2 }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var camera by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var albumName by remember { mutableStateOf("") }
    var albumOpen by remember { mutableStateOf<Album?>(null) }
    var viewing by remember { mutableStateOf<Viewing?>(null) }
    var action by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<android.net.Uri>()) }
    var busy by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val sorted = if(settings[Pref.order] != false) all else all.reversed()
    val found = sorted.filter { it.name.contains(query,true) || dayLabel(it.day).contains(query,true) || it.day.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")).contains(query,true) }
    val photos = if(camera) found.filter { it.camera } else found
    val cols = settings[Pref.columns] ?: 4
    val custom = settings[Pref.albums].orEmpty()
    val groups = found.groupBy { it.bucket }
    val main = listOf(Album("Todas las fotos", found),Album("Cámara",found.filter { it.camera }),Album("Videos",found.filter { it.video },true),Album("Captura de pantalla y grabaciones",found.filter { it.screenshot }))
    val mine = custom.sorted().map { name -> Album(name,found.filter { it.bucket==name }) }
    val more = groups.filter { (name,items) -> name !in custom && items.any { !it.camera && !it.screenshot } }.map { Album(it.key,it.value) }.sortedBy { it.name.lowercase(Locale.ROOT) }
    val currentAlbum = albumOpen?.let { old -> (main+mine+more).firstOrNull{it.name==old.name} ?: old.copy(media=emptyList()) }
    fun <T> update(key: Preferences.Key<T>, value:T) { scope.launch { context.prefs.edit { it[key]=value } } }
    fun open(items: List<Medium>, item: Medium) { viewing=Viewing(items,items.indexOf(item).coerceAtLeast(0)) }
    fun startAction(name:String) { action=name; selected=emptySet() }
    fun report(message:String) { scope.launch { snackbar.showSnackbar(message) } }
    fun saveSelection() {
        val chosen=sorted.filter { it.uri in selected }
        val mode=action ?: return
        if(chosen.isEmpty()) return
        if(Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(context,Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED) { request.launch(permissions()); report("Autoriza el acceso para guardar archivos"); return }
        busy=true
        scope.launch {
            try {
                when(mode) {
                    "Collage" -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { collage(context,chosen) }
                    "Clip" -> createClip(context,chosen,settings[Pref.seconds] ?: 3)
                    else -> { chosen.forEach { copyToAlbum(context,it,albumName) }; context.prefs.edit { it[Pref.albums]=it[Pref.albums].orEmpty()+albumName } }
                }
                action=null; selected=emptySet(); refresh++; report("Guardado en la galería")
            } catch(e:Exception) { if(e is kotlinx.coroutines.CancellationException) throw e; report("No se pudo guardar el archivo") }
            finally { busy=false }
        }
    }
    BackHandler(viewing==null && (settingsOpen || albumOpen!=null || searching || action!=null)) {
        when { action!=null -> { action=null; selected=emptySet() }; settingsOpen -> settingsOpen=false; albumOpen!=null -> albumOpen=null; else -> { searching=false; query="" } }
    }
    Surface(color=MaterialTheme.colorScheme.background,modifier=Modifier.fillMaxSize()) {
        if(viewing!=null) {
            val v=viewing!!
            Viewer(v.items,v.index,settings,loader) { viewing=null }
        } else if(settingsOpen) {
            SettingsScreen(settings,{settingsOpen=false})
        } else {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    if(action!=null) {
                        TopAppBar(title={Text("${action} · ${selected.size}")},navigationIcon={ IconButton({action=null;selected=emptySet()},enabled=!busy){Icon(Icons.Default.ArrowBack,"Volver")} },actions={if(settings[Pref.best]==true && action in listOf("Collage","Clip")) IconButton({
                            val best=sorted.filter{!it.video}.groupBy{it.date/3000}.values.mapNotNull{batch->batch.maxByOrNull{it.width.toLong()*it.height}}
                            selected=best.take(if(action=="Collage")9 else 30).map{it.uri}.toSet()
                        },enabled=!busy){Icon(Icons.Default.AutoAwesome,"Seleccionar mejores fotos")}
                        TextButton(::saveSelection,enabled=selected.isNotEmpty()&&!busy&&(action!="Collage"||selected.size>=2)){Text("Guardar")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
                        val choices=if(action=="Collage"||action=="Clip") sorted.filter { !it.video } else sorted
                        PhotoGrid(choices,cols,loader,selected=selected,selecting=true,onClick={item ->
                            if(!busy) { if(item.uri in selected) selected=selected-item.uri else if(selected.size < (if(action=="Collage") 9 else if(action=="Clip") 30 else Int.MAX_VALUE)) selected=selected+item.uri }
                        })
                    } else if(currentAlbum!=null) {
                        TopAppBar(title={Text(currentAlbum.name,maxLines=1,overflow=TextOverflow.Ellipsis)},navigationIcon={IconButton({albumOpen=null}){Icon(Icons.Default.ArrowBack,"Volver")}},actions={if(currentAlbum.name in custom) IconButton({albumName=currentAlbum.name;startAction("Añadir al álbum")}){Icon(Icons.Default.Add,"Añadir elementos")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
                        PhotoGrid(currentAlbum.media,cols,loader,onClick={open(currentAlbum.media,it)})
                    } else {
                        Row(Modifier.fillMaxWidth().height(60.dp),verticalAlignment=Alignment.CenterVertically) {
                            IconButton({ searching=!searching; if(!searching) query="" }) { Icon(if(searching) Icons.Default.Close else Icons.Default.Search,if(searching)"Cerrar búsqueda" else "Buscar") }
                            Row(Modifier.weight(1f),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                                listOf("Fotos","Álbumes").forEachIndexed { i,title ->
                                    Column(Modifier.clickable { scope.launch { pages.animateScrollToPage(i) } }.padding(horizontal=14.dp,vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                        Text(title,fontSize=19.sp,fontWeight=if(pages.currentPage==i) FontWeight.SemiBold else FontWeight.Normal,color=if(pages.currentPage==i) blue else MaterialTheme.colorScheme.onBackground)
                                        Spacer(Modifier.height(5.dp))
                                        Box(Modifier.width(25.dp).height(3.dp).clip(CircleShape).background(if(pages.currentPage==i) blue else Color.Transparent))
                                    }
                                }
                            }
                            Box {
                                IconButton({menu=true}) { Icon(Icons.Default.MoreVert,"Más opciones") }
                                DropdownMenu(expanded=menu,onDismissRequest={menu=false},shape=RoundedCornerShape(18.dp),containerColor=MaterialTheme.colorScheme.surface) {
                                    listOf("Collage","Clip","Ordenar y ver","Crear un álbum","Ajustes").forEach { name ->
                                        DropdownMenuItem(text={Text(name)},onClick={menu=false; when(name) { "Ajustes" -> settingsOpen=true; "Collage","Clip" -> startAction(name); "Crear un álbum" -> {albumName="";dialog=name}; else -> dialog=name }})
                                    }
                                }
                            }
                        }
                        if(searching) OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),placeholder={Text("Nombre o fecha (dd/mm/aaaa)")},singleLine=true,shape=RoundedCornerShape(24.dp))
                        if(!allowed) {
                            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { Column(horizontalAlignment=Alignment.CenterHorizontally) { Text("Permite el acceso a tus fotos y vídeos"); Button({request.launch(permissions())}){Text("Conceder acceso")} } }
                        } else {
                            if(Build.VERSION.SDK_INT >= 34 && (ContextCompat.checkSelfPermission(context,Manifest.permission.READ_MEDIA_IMAGES)!=PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context,Manifest.permission.READ_MEDIA_VIDEO)!=PackageManager.PERMISSION_GRANTED)) {
                                TextButton({request.launch(permissions())},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text("Gestionar acceso a fotos y vídeos") }
                            }
                            HorizontalPager(pages,modifier=Modifier.weight(1f)) { page ->
                                if(page==0) Box(Modifier.fillMaxSize()) {
                                    Column {
                                        Text("${photos.count{!it.video}} fotos y ${photos.count{it.video}} vídeos",modifier=Modifier.align(Alignment.CenterHorizontally).padding(10.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)
                                        PhotoGrid(photos,cols,loader,bottom=86,onClick={open(photos,it)})
                                    }
                                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom=18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha=.94f)).padding(5.dp),verticalAlignment=Alignment.CenterVertically) {
                                        listOf("Todo","Cámara").forEachIndexed { i,label -> Box(Modifier.clip(CircleShape).background(if(camera==(i==1)) blue else Color.Transparent).clickable { camera=i==1 }.padding(horizontal=25.dp,vertical=10.dp)) { Text(label,color=if(camera==(i==1))Color.White else MaterialTheme.colorScheme.onSurface,fontWeight=FontWeight.Medium) } }
                                    }
                                } else Box(Modifier.fillMaxSize()) {
                                    LazyVerticalGrid(GridCells.Fixed(3),contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=92.dp,top=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                                        items(main) { AlbumCard(it,loader){albumOpen=it} }
                                        item(span={GridItemSpan(maxLineSpan)}) { Text("Mis álbumes",fontWeight=FontWeight.SemiBold,fontSize=19.sp,modifier=Modifier.padding(top=12.dp)) }
                                        if(mine.isEmpty()) item(span={GridItemSpan(maxLineSpan)}){Text("Aún no hay álbumes creados",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)}
                                        items(mine) { AlbumCard(it,loader){albumOpen=it} }
                                        item(span={GridItemSpan(maxLineSpan)}) { Text("Más álbumes",fontWeight=FontWeight.SemiBold,fontSize=19.sp,modifier=Modifier.padding(top=12.dp)) }
                                        items(more) { AlbumCard(it,loader){albumOpen=it} }
                                    }
                                    FloatingActionButton({albumName="";dialog="Crear un álbum"},modifier=Modifier.align(Alignment.BottomEnd).padding(20.dp),shape=CircleShape,containerColor=blue,contentColor=Color.White){Icon(Icons.Default.Add,"Crear un álbum")}
                                }
                            }
                        }
                    }
                }
                SnackbarHost(snackbar,modifier=Modifier.align(Alignment.BottomCenter))
                if(busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.5f)).clickable(enabled=true){},contentAlignment=Alignment.Center){CircularProgressIndicator()}
            }
        }
    }
    when(dialog) {
        "Crear un álbum" -> AlertDialog(onDismissRequest={dialog=null},title={Text("Crear un álbum")},text={OutlinedTextField(albumName,{albumName=it},label={Text("Nombre del álbum")},singleLine=true,isError=albumName.any{it in "/\\:"})},confirmButton={TextButton(enabled=albumName.isNotBlank()&&albumName.none{it in "/\\:"}&&albumName.trim() !in listOf(".",".."),onClick={
            albumName=albumName.trim(); dialog=null
            scope.launch { context.prefs.edit { it[Pref.albums]=it[Pref.albums].orEmpty()+albumName } }
            startAction("Añadir al álbum")
        }){Text("Crear")}},dismissButton={TextButton({dialog=null}){Text("Cancelar")}})
        "Ordenar y ver" -> AlertDialog(onDismissRequest={dialog=null},title={Text("Ordenar y ver")},text={Column {
            listOf(true to "Más recientes primero",false to "Más antiguas primero").forEach { (v,label) -> Row(Modifier.fillMaxWidth().clickable{update(Pref.order,v)},verticalAlignment=Alignment.CenterVertically){RadioButton((settings[Pref.order]!=false)==v,{update(Pref.order,v)});Text(label)} }
            Text("Columnas",modifier=Modifier.padding(top=12.dp))
            Row { (3..5).forEach { n -> TextButton({update(Pref.columns,n)}){Text(n.toString(),fontWeight=if(cols==n)FontWeight.Bold else FontWeight.Normal)} } }
        }},confirmButton={TextButton({dialog=null}){Text("Listo")}})
    }
}
@Composable private fun PhotoGrid(items: List<Medium>,cols:Int,loader:ImageLoader,bottom:Int=12,selected:Set<android.net.Uri> = emptySet(),selecting:Boolean=false,onClick:(Medium)->Unit) {
    if(items.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text("No hay elementos",color=MaterialTheme.colorScheme.onSurfaceVariant)}
    else LazyVerticalGrid(GridCells.Fixed(cols),contentPadding=PaddingValues(bottom=bottom.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        items.groupBy { it.day }.forEach { (day,media) ->
            item(span={GridItemSpan(maxLineSpan)}) { Text(dayLabel(day),modifier=Modifier.padding(start=12.dp,top=14.dp,bottom=8.dp),fontWeight=FontWeight.SemiBold,fontSize=15.sp) }
            items(media,key={it.uri.toString()}) { item ->
                Box(Modifier.aspectRatio(1f).clickable{onClick(item)}) {
                    Thumbnail(item,loader,Modifier.fillMaxSize())
                    if(selecting) Checkbox(item.uri in selected,{onClick(item)},modifier=Modifier.align(Alignment.TopEnd))
                }
            }
        }
    }
}
@Composable private fun Thumbnail(item:Medium,loader:ImageLoader,modifier:Modifier=Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surface)) {
        AsyncImage(model=ImageRequest.Builder(LocalContext.current).data(item.uri).crossfade(false).build(),imageLoader=loader,contentDescription=item.name,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
        if(item.video) Row(Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha=.65f)).padding(horizontal=4.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.PlayArrow,null,tint=Color.White,modifier=Modifier.size(13.dp)); Text(durationLabel(item.duration),color=Color.White,fontSize=10.sp,maxLines=1) }
    }
}
@Composable private fun AlbumCard(album:Album,loader:ImageLoader,onClick:()->Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick=onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),contentAlignment=Alignment.Center) {
            album.media.firstOrNull()?.let{Thumbnail(it,loader,Modifier.fillMaxSize())} ?: Icon(Icons.Default.PhotoLibrary,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(36.dp))
            if(album.video) Icon(Icons.Default.Videocam,null,tint=Color.White,modifier=Modifier.align(Alignment.BottomStart).padding(7.dp).background(Color.Black.copy(alpha=.6f),CircleShape).padding(4.dp))
        }
        Text(album.name,modifier=Modifier.padding(top=5.dp),maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Medium,fontSize=13.sp)
        Text(album.media.size.toString(),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
    }
}
