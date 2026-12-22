@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.galeria.plus

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.heifwriter.HeifWriter
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable fun Viewer(items:List<Medium>,initial:Int,settings:Preferences,loader:ImageLoader,close:()->Unit) {
    if(items.isEmpty()) { LaunchedEffect(Unit){close()}; return }
    val context=LocalContext.current
    val activity=context as Activity
    val pager=rememberPagerState(initialPage=initial){items.size}
    var controls by remember { mutableStateOf(true) }
    var slideshow by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    val selected=items[pager.currentPage]
    BackHandler { close() }
    DisposableEffect(activity) {
        val controller=WindowCompat.getInsetsController(activity.window,activity.window.decorView)
        controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
    LaunchedEffect(pager.currentPage) { zoomed=false }
    LaunchedEffect(slideshow,pager.currentPage) {
        if(slideshow && !selected.video) {
            delay((settings[Pref.seconds] ?: 3)*1000L)
            val next= if(pager.currentPage<items.lastIndex) pager.currentPage+1 else if(settings[Pref.loop]==true) 0 else -1
            if(next>=0) pager.animateScrollToPage(next) else slideshow=false
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager,modifier=Modifier.fillMaxSize(),userScrollEnabled=!zoomed) { index ->
            val item=items[index]
            if(item.video) {
                if(pager.settledPage==index && !pager.isScrollInProgress) VideoPlayer(item,controls,{controls=!controls},onEnded={
                    if(slideshow) scope.launch { if(index<items.lastIndex) pager.animateScrollToPage(index+1) else if(settings[Pref.loop]==true) pager.animateScrollToPage(0) else slideshow=false }
                })
                else AsyncImage(model=item.uri,imageLoader=loader,contentDescription=item.name,modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
            } else ZoomPhoto(item,loader,{controls=!controls},{ if(pager.currentPage==index) zoomed=it })
        }
        if(controls) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().background(Color.Black.copy(alpha=.65f)).padding(4.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(close){Icon(Icons.Default.ArrowBack,"Volver",tint=Color.White)}
                Column(Modifier.weight(1f)) { Text(selected.name,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis);Text("${pager.currentPage+1} de ${items.size}",color=Color.LightGray,style=MaterialTheme.typography.bodySmall) }
                IconButton({slideshow=!slideshow}){Icon(if(slideshow)Icons.Default.Pause else Icons.Default.Slideshow,if(slideshow)"Detener diapositivas" else "Iniciar diapositivas",tint=Color.White)}
                IconButton(enabled=!sharing,onClick={
                    sharing=true
                    scope.launch {
                        try { shareItem(context,selected,settings[Pref.heif]==true) }
                        catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;notice="No se pudo preparar el archivo para enviar"}
                        finally{sharing=false}
                    }
                }) { Icon(Icons.Default.Share,"Enviar",tint=Color.White) }
            }
        }
        if(sharing) CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
    notice?.let { AlertDialog(onDismissRequest={notice=null},text={Text(it)},confirmButton={TextButton({notice=null}){Text("Aceptar")}}) }
}
@Composable private fun ZoomPhoto(item:Medium,loader:ImageLoader,tap:()->Unit,onZoom:(Boolean)->Unit) {
    var scale by remember(item.uri){mutableFloatStateOf(1f)}
    var offset by remember(item.uri){mutableStateOf(Offset.Zero)}
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val width=constraints.maxWidth.toFloat()
        val height=constraints.maxHeight.toFloat()
        val transform=rememberTransformableState { zoom,pan,_ ->
            scale=(scale*zoom).coerceIn(1f,5f)
            val limitX=width*(scale-1f)/2; val limitY=height*(scale-1f)/2
            offset=Offset((offset.x+pan.x).coerceIn(-limitX,limitX),(offset.y+pan.y).coerceIn(-limitY,limitY))
            onZoom(scale>1.01f)
        }
        Box(Modifier.fillMaxSize().pointerInput(item.uri){detectTapGestures(onTap={tap()},onDoubleTap={ scale=if(scale>1f)1f else 2.5f;offset=Offset.Zero;onZoom(scale>1f) })}.transformable(transform,canPan={scale>1f})) {
            AsyncImage(model=ImageRequest.Builder(LocalContext.current).data(item.uri).build(),imageLoader=loader,contentDescription=item.name,modifier=Modifier.fillMaxSize().graphicsLayer { scaleX=scale;scaleY=scale;translationX=offset.x;translationY=offset.y },contentScale=ContentScale.Fit)
        }
    }
}
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable private fun VideoPlayer(item:Medium,controls:Boolean,toggle:()->Unit,onEnded:()->Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current
    val player=remember(item.uri){ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(item.uri));prepare();playWhenReady=true }}
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(item.duration.coerceAtLeast(1)) }
    var playing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val latestEnded by rememberUpdatedState(onEnded)
    DisposableEffect(player,lifecycle) {
        val listener=object:Player.Listener {
            override fun onPlaybackStateChanged(playbackState:Int) { if(playbackState==Player.STATE_ENDED)latestEnded() }
            override fun onPlayerError(e:androidx.media3.common.PlaybackException){error=true}
        }
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP) player.pause()}
        player.addListener(listener);lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer);player.removeListener(listener);player.release() }
    }
    LaunchedEffect(player){while(true){if(!dragging)position=player.currentPosition.coerceAtLeast(0);duration=player.duration.takeIf{it>0}?:item.duration.coerceAtLeast(1);playing=player.isPlaying;delay(250)}}
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory={PlayerView(it).apply {useController=false;this.player=player;setShutterBackgroundColor(android.graphics.Color.BLACK)}},modifier=Modifier.fillMaxSize(),update={it.player=player},onReset=null,onRelease={it.player=null})
        Box(Modifier.fillMaxSize().clickable(onClick=toggle))
        if(error)Text("No se puede reproducir este vídeo",color=Color.White,modifier=Modifier.align(Alignment.Center).background(Color.Black).padding(16.dp))
        if(controls)Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().background(Color.Black.copy(alpha=.72f)).padding(10.dp)){
            Slider(value=position.toFloat().coerceIn(0f,duration.toFloat()),onValueChange={dragging=true;position=it.toLong()},onValueChangeFinished={player.seekTo(position);dragging=false},valueRange=0f..duration.toFloat())
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton({if(player.isPlaying)player.pause() else {if(player.playbackState==Player.STATE_ENDED)player.seekTo(0);player.play()}}){Icon(if(playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(playing)"Pausar" else "Reproducir",tint=Color.White)}
                Text("${durationLabel(position)} / ${durationLabel(duration)}",color=Color.White)
                Spacer(Modifier.weight(1f))
                IconButton(toggle){Icon(Icons.Default.Fullscreen,"Pantalla completa",tint=Color.White)}
            }
        }
    }
}
private suspend fun shareItem(context:Context,item:Medium,heif:Boolean) {
    var uri=item.uri
    var type=item.mime.ifBlank { if(item.video)"video/mp4" else "image/jpeg" }
    if(heif && !item.video && Build.VERSION.SDK_INT>=28 && type !in listOf("image/heic","image/heif")) {
        uri=withContext(Dispatchers.IO) {
            val directory=File(context.cacheDir,"compartir").apply{mkdirs()}
            directory.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000 }?.forEach{it.delete()}
            val output=File(directory,"Galeria_${System.currentTimeMillis()}.heic")
            val b=bitmap(context,item.uri,4096)
            try {
                HeifWriter.Builder(output.absolutePath,b.width,b.height,HeifWriter.INPUT_MODE_BITMAP).setQuality(90).build().use { writer -> writer.start();writer.addBitmap(b);writer.stop(15000) }
                FileProvider.getUriForFile(context,"com.galeria.plus.files",output)
            } finally { b.recycle() }
        }
        type="image/heic"
    }
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { setType(type);putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) },"Enviar"))
}
