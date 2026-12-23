@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.galeria.plus

import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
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
    fun applySystemBars(dark: Boolean, immersive: Boolean = false, navigationDark: Boolean = dark) {
        val color = if(dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        if(Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = color
            window.navigationBarColor = if(navigationDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        if(Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !navigationDark
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if(immersive) hide(WindowInsetsCompat.Type.systemBars())
            else show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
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
            MaterialTheme(colorScheme=scheme,typography=GalleryTypography) {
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
@Immutable
private data class Album(val name: String,val media: List<Medium>,val video: Boolean=false,val subtitle:String?=null)
@Immutable
private data class AlbumReview(val name:String,val path:String,val media:List<Medium>,val reason:String) {
    val key get() = "$name|$path|$reason"
}
private fun albumKey(name:String) = name.trim().lowercase(Locale.ROOT)
private fun curatedAlbums(media:List<Medium>,custom:Set<String>):List<Album> {
    val customNames=custom.map(::albumKey).toSet()
    val available=media.filter { !it.camera && !it.screenshot && albumKey(it.bucket) !in customNames }
    val groups=listOf(
        Triple("Facebook_24",setOf("facebook_24"),null),
        Triple("Pictures",setOf("pictures"),null),
        Triple("Descargas",setOf("download","downloads","descargas"),null),
        Triple("Otros álbumes",setOf("facebook"),"Facebook")
    )
    return groups.mapNotNull { (label,aliases,subtitle) ->
        val contents=available.filter { albumKey(it.bucket) in aliases }
        if(contents.isEmpty()) null else Album(label,contents,subtitle=subtitle)
    }
}
private fun redundantAlbums(media:List<Medium>,custom:Set<String>):List<AlbumReview> {
    val names=media.groupBy { albumKey(it.bucket) }
    val results=mutableListOf<AlbumReview>()
    for((_,contents) in names) {
        val folders=contents.filter{it.albumRoute().isNotBlank()}.groupBy{it.albumRoute()}
        if(folders.size>1) for((path,items) in folders) {
            results+=AlbumReview(items.first().bucket,path,items,"Nombre repetido en otra ruta")
        }
    }
    for(name in custom.sorted()) if(media.none{albumKey(it.bucket)==albumKey(name)}) {
        results+=AlbumReview(name,"",emptyList(),"Álbum vacío")
    }
    return results.sortedWith(compareBy({albumKey(it.name)},{it.path}))
}
@Immutable
private data class Viewing(val items: List<Medium>,val index: Int)
@Immutable
private data class AlbumCatalog(val main:List<Album> = emptyList(),val mine:List<Album> = emptyList(),val more:List<Album> = emptyList())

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
    var manageDecisionMade by rememberSaveable { mutableStateOf(false) }
    val managesMedia=remember(refresh,allowed){hasMediaManagement(context)}
    val showManagePrompt=allowed && Build.VERSION.SDK_INT>=31 && !managesMedia &&
        !manageDecisionMade && settings[Pref.managePrompted]!=true
    fun decideMediaManagement(grant:Boolean) {
        manageDecisionMade=true
        scope.launch {
            try { context.prefs.edit { it[Pref.managePrompted]=true } }
            catch(_:java.io.IOException) {
                android.widget.Toast.makeText(context,"No se pudo guardar la preferencia.",android.widget.Toast.LENGTH_SHORT).show()
            }
            if(grant && !openMediaManagement(context)) {
                android.widget.Toast.makeText(context,"No se pudieron abrir los ajustes de gestión multimedia.",android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(Unit) { if(!allowed && !requested) { requested=true; request.launch(permissions()) } }
    val all by remember(allowed,refresh) {
        if(allowed) mediaChanges(context).mapLatest { readMedia(context) }.catch { emit(emptyList()) }
        else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial=emptyList())
    val loader = remember(context.applicationContext) { GalleryImages.get(context) }
    val pages = rememberPagerState { 3 }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var camera by rememberSaveable { mutableStateOf(false) }
    var videoCamera by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var albumName by remember { mutableStateOf("") }
    var albumOpen by remember { mutableStateOf<Album?>(null) }
    var organizer by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewKey by rememberSaveable { mutableStateOf<String?>(null) }
    val trash by remember(allowed,refresh,organizer) {
        if(allowed && organizer=="Elementos eliminados") mediaChanges(context).mapLatest { readMedia(context,trashed=true) }.catch { emit(emptyList()) }
        else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial=emptyList())
    var viewing by remember { mutableStateOf<Viewing?>(null) }
    val thumbBounds = remember { ThumbBounds() }
    var multiSource by remember { mutableStateOf<List<Medium>?>(null) }
    var multiInitial by remember { mutableStateOf<android.net.Uri?>(null) }
    var action by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<android.net.Uri>()) }
    var busy by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val order=settings[Pref.order]!=false
    val sorted by rememberComputedState(emptyList<Medium>(),all,order) {
        withContext(Dispatchers.IO){if(order)all else all.asReversed()}
    }
    val found by rememberComputedState(emptyList<Medium>(),sorted,query) {
        withContext(Dispatchers.IO) {
            if(query.isBlank())sorted else {
                val format=DateTimeFormatter.ofPattern("dd/MM/yyyy")
                sorted.filter { it.name.contains(query,true) || dayLabel(it.day).contains(query,true) || it.day.format(format).contains(query,true) }
            }
        }
    }
    val photoSet by rememberComputedState(emptyList<Medium>() to 0,found,camera) {
        withContext(Dispatchers.IO){
            val filtered=if(camera)found.filter{it.camera} else found
            filtered to filtered.count{!it.video}
        }
    }
    val (photos,photoCount)=photoSet
    val videoCatalog by rememberComputedState(emptyList<Medium>() to 0,found,all,videoCamera) {
        withContext(Dispatchers.IO) {
            found.filter{it.video && (!videoCamera || it.camera)} to all.count{it.video}
        }
    }
    val (videos,totalVideos)=videoCatalog
    val cols = settings[Pref.columns] ?: 4
    val custom = settings[Pref.albums].orEmpty()
    val catalog by rememberComputedState(AlbumCatalog(),found,custom) {
        withContext(Dispatchers.IO) {
            val buckets=found.groupBy{it.bucket}
            AlbumCatalog(
                listOf(Album("Todas las fotos",found),Album("Cámara",found.filter{it.camera}),Album("Videos",found.filter{it.video},true),Album("Captura de pantalla y grabaciones",found.filter{it.screenshot})),
                custom.sorted().map{name->Album(name,buckets[name].orEmpty())},
                curatedAlbums(found,custom)
            )
        }
    }
    val main=catalog.main
    val mine=catalog.mine
    val more=catalog.more
    val redundant by rememberComputedState(emptyList<AlbumReview>(),all,custom) { withContext(Dispatchers.IO){redundantAlbums(all,custom)} }
    val review=remember(redundant,reviewKey){redundant.firstOrNull{it.key==reviewKey}}
    val currentAlbum = remember(albumOpen,catalog) { albumOpen?.let { old -> (main+mine+more).firstOrNull{it.name==old.name} ?: old.copy(media=emptyList()) } }
    fun <T> update(key: Preferences.Key<T>, value:T) { scope.launch { context.prefs.edit { it[key]=value } } }
    fun open(items: List<Medium>, item: Medium) { viewing=Viewing(items,items.indexOf(item).coerceAtLeast(0)) }
    fun openMulti(items:List<Medium>,item:Medium) { multiInitial=item.uri;multiSource=items.distinctBy{it.uri} }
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
                    "Clip" -> createClip(context,chosen,settings[Pref.seconds] ?: 3)
                    else -> { chosen.forEach { copyToAlbum(context,it,albumName) }; context.prefs.edit { it[Pref.albums]=it[Pref.albums].orEmpty()+albumName } }
                }
                action=null; selected=emptySet(); refresh++; report("Guardado en la galería")
            } catch(e:Exception) { if(e is kotlinx.coroutines.CancellationException) throw e; report("No se pudo guardar el archivo") }
            finally { busy=false }
        }
    }
    BackHandler(viewing==null && multiSource==null && (settingsOpen || albumOpen!=null || organizer!=null || searching || action!=null)) {
        when { action!=null -> { action=null; selected=emptySet() }; settingsOpen -> settingsOpen=false; albumOpen!=null -> albumOpen=null; reviewKey!=null -> reviewKey=null; organizer!=null -> organizer=null; else -> { searching=false; query="" } }
    }
    Surface(color=MaterialTheme.colorScheme.background,modifier=Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
        // Mantener la cuadrícula compuesta detrás del visor conserva su scroll.
        Box(Modifier.fillMaxSize().then(if(viewing!=null)Modifier.clearAndSetSemantics{} else Modifier)) {
        if(multiSource!=null) {
            MultiSelectionScreen(multiSource.orEmpty(),multiInitial,cols,loader,settings,onClose={multiSource=null;multiInitial=null},onChanged={multiSource=null;multiInitial=null;refresh++},collageSource=sorted)
        } else if(action=="Collage") {
            CollageFlow(sorted,cols,loader,onClose={action=null;selected=emptySet()},onSaved={action=null;selected=emptySet();refresh++})
        } else if(settingsOpen) {
            SettingsScreen(settings,{settingsOpen=false})
        } else {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    if(action!=null) {
                        TopAppBar(title={Text("${action} · ${selected.size}")},navigationIcon={ IconButton({action=null;selected=emptySet()},enabled=!busy){Icon(Icons.Default.ArrowBack,"Volver")} },actions={if(settings[Pref.best]==true && action=="Clip") IconButton({
                            val best=sorted.filter{!it.video}.groupBy{it.date/3000}.values.mapNotNull{batch->batch.maxByOrNull{it.width.toLong()*it.height}}
                            selected=best.take(30).map{it.uri}.toSet()
                        },enabled=!busy){Icon(Icons.Default.AutoAwesome,"Seleccionar mejores fotos")}
                        TextButton(::saveSelection,enabled=selected.isNotEmpty()&&!busy){Text("Guardar")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
                        val choices by rememberComputedState(emptyList<Medium>(),action,sorted) { withContext(Dispatchers.IO){if(action=="Clip") sorted.filter{!it.video} else sorted} }
                        PhotoGrid(choices,cols,loader,selected=selected,selecting=true,onClick={item ->
                            if(!busy) { if(item.uri in selected) selected=selected-item.uri else if(selected.size < (if(action=="Clip") 30 else Int.MAX_VALUE)) selected=selected+item.uri }
                        })
                    } else if(organizer!=null) {
                        val section=organizer!!
                        TopAppBar(title={Text(review?.name ?: section,maxLines=1,overflow=TextOverflow.Ellipsis)},navigationIcon={IconButton({if(reviewKey!=null)reviewKey=null else organizer=null}){Icon(Icons.Default.ArrowBack,"Volver")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
                        if(section=="Álbumes redundantes" && reviewKey==null) {
                            if(redundant.isEmpty()) EmptyAlbumMessage("No hay álbumes redundantes")
                            else LazyColumn(Modifier.fillMaxSize()) {
                                items(redundant,key={it.key},contentType={"redundant-album"}) { entry ->
                                    Column(Modifier.fillMaxWidth().clickable(enabled=entry.media.isNotEmpty()){reviewKey=entry.key}.padding(horizontal=20.dp,vertical=14.dp)) {
                                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                            Icon(Icons.Default.Folder,null,tint=blue,modifier=Modifier.size(28.dp))
                                            Column(Modifier.weight(1f).padding(start=14.dp)) {
                                                Text(entry.name,fontWeight=FontWeight.Medium,fontSize=15.sp)
                                                if(entry.path.isNotBlank()) Text(entry.path,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                                                Text("${entry.reason} · ${entry.media.size} elementos",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)
                                            }
                                            if(entry.media.isNotEmpty()) Icon(Icons.Default.KeyboardArrowRight,null,tint=Color(0xFF8E8E93))
                                        }
                                    }
                                    HorizontalDivider(thickness=0.5.dp,color=albumDivider())
                                }
                            }
                        } else {
                            val filtered by rememberComputedState(emptyList<Medium>(),section,sorted,trash,review) {
                                withContext(Dispatchers.IO){
                                    when(section) {
                                        "Retrato" -> sorted.filter { it.isPortrait() }
                                        "Selfies" -> sorted.filter { it.isSelfie() }
                                        "Elementos eliminados" -> trash
                                        else -> review?.media.orEmpty()
                                    }
                                }
                            }
                            val empty=when(section) {
                                "Retrato" -> "No hay retratos"
                                "Selfies" -> "No hay selfies"
                                "Elementos eliminados" -> "No hay elementos eliminados"
                                else -> "No hay elementos"
                            }
                            PhotoGrid(filtered,cols,loader,emptyMessage=empty,onLongClick={openMulti(filtered,it)},bounds=thumbBounds,onClick={open(filtered,it)})
                        }
                    } else if(currentAlbum!=null) {
                        TopAppBar(title={Text(currentAlbum.name,maxLines=1,overflow=TextOverflow.Ellipsis)},navigationIcon={IconButton({albumOpen=null}){Icon(Icons.Default.ArrowBack,"Volver")}},actions={if(currentAlbum.name in custom) IconButton({albumName=currentAlbum.name;startAction("Añadir al álbum")}){Icon(Icons.Default.Add,"Añadir elementos")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
                        PhotoGrid(currentAlbum.media,cols,loader,onLongClick={openMulti(currentAlbum.media,it)},bounds=thumbBounds,onClick={open(currentAlbum.media,it)})
                    } else {
                        Row(Modifier.fillMaxWidth().height(60.dp),verticalAlignment=Alignment.CenterVertically) {
                            IconButton({ searching=!searching; if(!searching) query="" }) { Icon(if(searching) Icons.Default.Close else Icons.Default.Search,if(searching)"Cerrar búsqueda" else "Buscar") }
                            Row(Modifier.weight(1f).selectableGroup(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                                listOf("Fotos","Álbumes","Vídeos").forEachIndexed { i,title ->
                                    Column(Modifier.weight(1f).height(52.dp).selectable(selected=pages.currentPage==i,role=Role.Tab,onClick={scope.launch { pages.animateScrollToPage(i) }}),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                        Text(title,fontSize=19.sp,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=if(pages.currentPage==i) FontWeight.SemiBold else FontWeight.Medium,color=if(pages.currentPage==i) blue else MaterialTheme.colorScheme.onBackground)
                                        Spacer(Modifier.height(5.dp))
                                        Box(Modifier.width(25.dp).height(3.dp).clip(CircleShape).background(if(pages.currentPage==i) blue else Color.Transparent))
                                    }
                                }
                            }
                            Box {
                                IconButton({menu=true}) { Icon(Icons.Default.MoreVert,"Más opciones") }
                                DropdownMenu(expanded=menu,onDismissRequest={menu=false},shape=RoundedCornerShape(18.dp),containerColor=MaterialTheme.colorScheme.surface) {
                                    listOf("Collage","Clip","Ordenar y ver","Crear un álbum","Ajustes").forEach { name ->
                                        DropdownMenuItem(text={Text(name,fontSize=15.sp,fontWeight=FontWeight.Normal)},onClick={menu=false; when(name) { "Ajustes" -> settingsOpen=true; "Collage","Clip" -> startAction(name); "Crear un álbum" -> {albumName="";dialog=name}; else -> dialog=name }})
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
                                    val gridState=rememberLazyGridState()
                                    var showFilter by remember { mutableStateOf(true) }
                                    LaunchedEffect(gridState,camera,query) {
                                        showFilter=true
                                        var previousIndex=gridState.firstVisibleItemIndex
                                        var previousOffset=gridState.firstVisibleItemScrollOffset
                                        snapshotFlow {
                                            Triple(gridState.firstVisibleItemIndex,gridState.firstVisibleItemScrollOffset,gridState.canScrollBackward)
                                        }.collect { (index,offset,canGoBack) ->
                                            // Comparar primero el índice: el offset vuelve a cero al cambiar de fila.
                                            if(!canGoBack || (index==0 && offset==0)) showFilter=true
                                            else if(index!=previousIndex) showFilter=index<previousIndex
                                            else if(offset!=previousOffset) showFilter=offset<previousOffset
                                            previousIndex=index
                                            previousOffset=offset
                                        }
                                    }
                                    Column {
                                        Text("${photoCount} fotos y ${photos.size-photoCount} vídeos",modifier=Modifier.align(Alignment.CenterHorizontally).padding(10.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)
                                        PhotoGrid(photos,cols,loader,bottom=86,onLongClick={openMulti(photos,it)},bounds=thumbBounds,gridState=gridState,onClick={open(photos,it)})
                                    }
                                    AnimatedPhotoFilterPill(
                                        visible=showFilter || !gridState.canScrollBackward || photos.isEmpty(),
                                        camera=camera,onCameraChange={camera=it},
                                        modifier=Modifier.align(Alignment.BottomCenter)
                                    )
                                } else if(page==1) Box(Modifier.fillMaxSize()) {
                                    LazyVerticalGrid(GridCells.Fixed(3),contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=92.dp,top=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                                        items(main,key={"main:${it.name}"},contentType={"album"}) { AlbumCard(it,loader){albumOpen=it} }
                                        item(key="mine-heading",contentType="heading",span={GridItemSpan(maxLineSpan)}) { Text("Mis álbumes",fontWeight=FontWeight.Medium,fontSize=17.sp,modifier=Modifier.padding(top=12.dp)) }
                                        if(mine.isEmpty()) item(key="mine-empty",contentType="empty",span={GridItemSpan(maxLineSpan)}){Text("Aún no hay álbumes creados",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)}
                                        items(mine,key={"mine:${it.name}"},contentType={"album"}) { AlbumCard(it,loader){albumOpen=it} }
                                        item(key="more-heading",contentType="heading",span={GridItemSpan(maxLineSpan)}) { Text("Más álbumes",fontWeight=FontWeight.Medium,fontSize=17.sp,modifier=Modifier.padding(top=12.dp)) }
                                        items(more,key={"more:${it.name}"},contentType={"album"}) { AlbumCard(it,loader){albumOpen=it} }
                                        item(key="organize",contentType="organize",span={GridItemSpan(maxLineSpan)}) {
                                            Column(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=4.dp)) {
                                                HorizontalDivider(thickness=0.5.dp,color=albumDivider())
                                                AlbumSectionHeading("Tipos de media")
                                                AlbumSectionRow("Retrato",Icons.Default.Person){organizer="Retrato"}
                                                HorizontalDivider(thickness=0.5.dp,color=albumDivider())
                                                AlbumSectionRow("Selfies",Icons.Default.Face){organizer="Selfies"}
                                                HorizontalDivider(thickness=0.5.dp,color=albumDivider())
                                                AlbumSectionHeading("Organizar fotos")
                                                AlbumSectionRow("Elementos eliminados",Icons.Default.DeleteOutline){organizer="Elementos eliminados"}
                                                HorizontalDivider(thickness=0.5.dp,color=albumDivider())
                                                AlbumSectionRow("Álbumes redundantes",Icons.Default.Folder){organizer="Álbumes redundantes"}
                                            }
                                        }
                                    }
                                    FloatingActionButton({albumName="";dialog="Crear un álbum"},modifier=Modifier.align(Alignment.BottomEnd).padding(20.dp),shape=CircleShape,containerColor=blue,contentColor=Color.White){Icon(Icons.Default.Add,"Crear un álbum")}
                                } else {
                                    VideosScreen(items=videos,totalCount=totalVideos,columns=cols,loader=loader,
                                        camera=videoCamera,onCameraChange={videoCamera=it},listMode=settings[Pref.videoListMode]==true,
                                        onListModeChange={update(Pref.videoListMode,it)},query=query,bounds=thumbBounds,
                                        onLongClick={openMulti(videos,it)},onClick={open(videos,it)})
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
        viewing?.let { v -> Viewer(v.items,v.index,settings,loader,thumbBounds) { viewing=null } }
        }
    }
    if(showManagePrompt) MediaManagementPrompt(onAllow={decideMediaManagement(true)},onDecline={decideMediaManagement(false)})
    when(dialog) {
        "Crear un álbum" -> AlertDialog(onDismissRequest={dialog=null},title={Text("Crear un álbum")},text={OutlinedTextField(albumName,{albumName=it},label={Text("Nombre del álbum")},singleLine=true,isError=albumName.any{it in "/\\:"})},confirmButton={TextButton(enabled=albumName.isNotBlank()&&albumName.none{it in "/\\:"}&&albumName.trim() !in listOf(".",".."),onClick={
            albumName=albumName.trim(); dialog=null
            scope.launch { context.prefs.edit { it[Pref.albums]=it[Pref.albums].orEmpty()+albumName } }
            startAction("Añadir al álbum")
        }){Text("Crear")}},dismissButton={TextButton({dialog=null}){Text("Cancelar")}})
        "Ordenar y ver" -> AlertDialog(onDismissRequest={dialog=null},title={Text("Ordenar y ver")},text={Column {
            listOf(true to "Más recientes primero",false to "Más antiguas primero").forEach { (v,label) -> Row(Modifier.fillMaxWidth().clickable{update(Pref.order,v)},verticalAlignment=Alignment.CenterVertically){RadioButton((settings[Pref.order]!=false)==v,{update(Pref.order,v)});Text(label)} }
            Text("Columnas",modifier=Modifier.padding(top=12.dp))
            Row { (3..5).forEach { n -> TextButton({update(Pref.columns,n)}){Text(n.toString(),fontWeight=if(cols==n)FontWeight.Medium else FontWeight.Normal)} } }
        }},confirmButton={TextButton({dialog=null}){Text("Listo")}})
    }
}
@Composable internal fun AnimatedPhotoFilterPill(visible:Boolean,camera:Boolean,onCameraChange:(Boolean)->Unit,modifier:Modifier=Modifier) {
    AnimatedVisibility(
        visible=visible,modifier=modifier,
        enter=slideInVertically(tween(180)){it}+fadeIn(tween(180)),
        exit=slideOutVertically(tween(180)){it}+fadeOut(tween(180))
    ) {
        PhotoFilterPill(camera,onCameraChange,modifier=Modifier.navigationBarsPadding().padding(bottom=16.dp))
    }
}

@Composable private fun PhotoFilterPill(camera:Boolean,onCameraChange:(Boolean)->Unit,modifier:Modifier=Modifier) {
    val dark=MaterialTheme.colorScheme.background==Color.Black
    val shape=RoundedCornerShape(50)
    Row(
        modifier.width(208.dp).height(48.dp).clip(shape)
            .background(if(dark)Color(0xE61C1C1E) else Color(0xE6F2F2F2))
            .padding(4.dp).selectableGroup(),
        verticalAlignment=Alignment.CenterVertically
    ) {
        listOf("Todo","Cámara").forEachIndexed { i,label ->
            val selected=camera==(i==1)
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(shape)
                    .background(if(!selected)Color.Transparent else if(dark)Color(0xFF3A3A3C) else Color(0xFFE0E0E0))
                    .selectable(selected=selected,role=Role.Tab,onClick={onCameraChange(i==1)}),
                contentAlignment=Alignment.Center
            ) {
                Text(label,fontSize=14.sp,fontWeight=if(selected)FontWeight.Medium else FontWeight.Normal,
                    color=if(dark) {if(selected)Color.White else Color(0xFFD1D1D6)} else {if(selected)Color.Black else Color(0xFF616161)})
            }
        }
    }
}

@Composable internal fun PhotoGrid(items: List<Medium>,cols:Int,loader:ImageLoader,bottom:Int=12,selected:Set<android.net.Uri> = emptySet(),selecting:Boolean=false,emptyMessage:String="No hay elementos",modifier:Modifier=Modifier,onLongClick:((Medium)->Unit)?=null,onDayToggle:((List<Medium>)->Unit)?=null,bounds:ThumbBounds?=null,gridState:LazyGridState=rememberLazyGridState(),onClick:(Medium)->Unit) {
    val grouped by rememberComputedState(emptyMap<java.time.LocalDate,List<Medium>>(),items) { withContext(Dispatchers.IO){items.groupBy{it.day}} }
    if(items.isEmpty()) Box(modifier.fillMaxSize()) { EmptyAlbumMessage(emptyMessage) }
    else LazyVerticalGrid(GridCells.Fixed(cols),modifier=modifier,state=gridState,contentPadding=PaddingValues(bottom=bottom.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        grouped.forEach { (day,media) ->
            item(key="day:$day",contentType="day-header",span={GridItemSpan(maxLineSpan)}) {
                Row(Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,top=12.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(dayLabel(day),modifier=Modifier.weight(1f),fontWeight=FontWeight.Medium,fontSize=15.sp)
                    if(selecting && onDayToggle!=null) {
                        val allSelected=media.all{it.uri in selected}
                        Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface).clickable{onDayToggle(media)}.padding(horizontal=13.dp,vertical=7.dp)) {
                            Text(if(allSelected)"Deseleccionar todo" else "Seleccionar todo",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            items(media,key={it.id},contentType={if(it.video)"video" else "image"}) { item ->
                val checked=item.uri in selected
                Box(Modifier.aspectRatio(1f).then(if(bounds!=null)Modifier.onGloballyPositioned{bounds.map[item.id]=it.boundsInRoot()} else Modifier)
                    .combinedClickable(onClick={onClick(item)},onLongClick=onLongClick?.let{callback->{callback(item)}})) {
                    // Posición y tamaño de la miniatura para animar el visor desde y hacia ella.
                    if(bounds!=null) DisposableEffect(item.id) { onDispose { bounds.map.remove(item.id) } }
                    Thumbnail(item,loader,Modifier.fillMaxSize())
                    if(selecting) Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(24.dp)
                        .background(if(checked)Color(0xFF0A74E6) else Color.Black.copy(alpha=.18f),CircleShape)
                        .border(1.2.dp,if(checked)Color(0xFF0A74E6) else Color.White,CircleShape),contentAlignment=Alignment.Center) {
                        if(checked) Icon(Icons.Default.Check,"Seleccionado",tint=Color.White,modifier=Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
@Composable internal fun Thumbnail(item:Medium,loader:ImageLoader,modifier:Modifier=Modifier) {
    Box(modifier.background(if(item.video) Color(0xFF1C1C1E) else MaterialTheme.colorScheme.surface)) {
        val context=LocalContext.current
        if(item.video){
            var cover by remember(item.thumbnailKey,loader){mutableStateOf<android.graphics.Bitmap?>(null)}
            LaunchedEffect(item.thumbnailKey,loader){
                cover=try{VideoCovers.load(context.applicationContext,item,loader)}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(_:Exception){null}
            }
            val frame=cover
            if(frame!=null)Image(frame.asImageBitmap(),contentDescription=item.name,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
            else Icon(Icons.Default.Movie,contentDescription=item.name,tint=Color(0xFF929297),modifier=Modifier.align(Alignment.Center).size(24.dp))
        }else{
            val request=remember(context,item.id,item.modified) { GalleryImages.thumbnail(context,item) }
            AsyncImage(model=request,imageLoader=loader,contentDescription=item.name,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
        }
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
        Text(album.subtitle ?: album.media.size.toString(),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
    }
}

@Composable private fun albumDivider():Color = if(MaterialTheme.colorScheme.background==Color.Black)Color(0xFF1F1F1F) else Color(0xFFE5E5E5)
@Composable private fun AlbumSectionHeading(title:String) {
    Text(title,color=Color(0xFF8E8E93),fontWeight=FontWeight.Medium,fontSize=13.sp,modifier=Modifier.padding(top=22.dp,bottom=8.dp))
}
@Composable private fun AlbumSectionRow(title:String,icon:ImageVector,click:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=62.dp).clickable(onClick=click).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(blue.copy(alpha=.12f)),contentAlignment=Alignment.Center) {
            Icon(icon,null,tint=blue,modifier=Modifier.size(23.dp))
        }
        Text(title,modifier=Modifier.weight(1f).padding(start=14.dp,end=8.dp),fontSize=15.sp,fontWeight=FontWeight.Medium)
        Icon(Icons.Default.KeyboardArrowRight,null,tint=Color(0xFF8E8E93),modifier=Modifier.size(22.dp))
    }
}
@Composable private fun EmptyAlbumMessage(message:String) {
    Box(Modifier.fillMaxSize().padding(24.dp),contentAlignment=Alignment.Center) {
        Text(message,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=15.sp)
    }
}
