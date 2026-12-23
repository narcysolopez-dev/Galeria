@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.galeria.plus

import android.content.pm.ActivityInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlinx.coroutines.Job
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable fun Viewer(items:List<Medium>,initial:Int,settings:Preferences,loader:ImageLoader,thumbs:ThumbBounds?,close:()->Unit) {
    if(items.isEmpty()) { LaunchedEffect(Unit){close()}; return }
    val context=LocalContext.current
    val density=LocalDensity.current
    val activity=context as MainActivity
    val pager=rememberPagerState(initialPage=initial){items.size}
    var controls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var slideshow by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    // reveal: 0f = foto sobre su miniatura, 1f = visor expandido. Se anima al abrir y al cerrar.
    val reveal=remember{Animatable(0f)}
    var opened by remember{mutableStateOf(false)}
    var closing by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){
        reveal.animateTo(1f,tween(200,easing=FastOutSlowInEasing))
        opened=true
    }
    // La foto sigue el dedo en ambos ejes mientras dura el arrastre.
    var offsetX by remember{mutableFloatStateOf(0f)}
    var offsetY by remember{mutableFloatStateOf(0f)}
    var dismissDragging by remember{mutableStateOf(false)}
    var dismissSettling by remember{mutableStateOf(false)}
    var viewportWidth by remember{mutableIntStateOf(0)}
    var viewportHeight by remember{mutableIntStateOf(0)}
    val viewerOrigin=remember{floatArrayOf(0f,0f)}
    var more by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var playingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var resumePosition by remember { mutableLongStateOf(0L) }
    val renamed=remember { mutableStateMapOf<String,String>() }
    val original=items[pager.currentPage]
    val selected=original.copy(name=renamed[original.uri.toString()] ?: original.name)
    val playback=selected.video && playingUri==selected.uri
    val headerBackground=MaterialTheme.colorScheme.background
    val headerForeground=MaterialTheme.colorScheme.onBackground
    val headerDark=headerBackground==Color.Black
    val headerTime=if(headerDark)Color(0xFFA0A0A5) else Color(0xFF616161)
    val latestThemeDark by rememberUpdatedState(headerDark)
    // Manual landscape is temporary; normal orientation follows Android's user preference.
    var landscape by remember { mutableStateOf(false) }
    // Las cortinas se ocultan en cuanto empieza el arrastre o el cierre y regresan al volver al centro.
    val hideChrome=dismissDragging || closing
    val curtains=controls && opened && !hideChrome
    val canDismiss by rememberUpdatedState(opened && !closing && !playback && !zoomed && !landscape && !more && !sharing && !slideshow && !dismissSettling && !pager.isScrollInProgress && pager.currentPage==pager.settledPage)
    val latestClose by rememberUpdatedState(close)
    fun finishDismiss(speedY:Float,cancelled:Boolean) {
        if(!dismissDragging || dismissSettling)return
        dismissDragging=false;dismissSettling=true
        val far=with(density){100.dp.toPx()}
        val fast=with(density){1000.dp.toPx()}
        val minimum=with(density){12.dp.toPx()}
        val dismiss=!cancelled && (offsetY>far || (speedY>fast && offsetY>minimum))
        scope.launch {
            try {
                if(dismiss) {
                    // La foto viaja hacia la posición y el tamaño de su miniatura.
                    closing=true
                    reveal.animateTo(0f,tween(200,easing=FastOutSlowInEasing))
                    latestClose()
                } else {
                    val startX=offsetX;val startY=offsetY
                    animate(1f,0f,animationSpec=spring(dampingRatio=Spring.DampingRatioNoBouncy,stiffness=Spring.StiffnessMedium)){value,_->
                        offsetX=startX*value;offsetY=startY*value
                    }
                    offsetX=0f;offsetY=0f
                }
            } finally { dismissSettling=false }
        }
    }
    fun animatedClose() {
        if(dismissSettling)return
        dismissSettling=true;closing=true
        scope.launch { reveal.animateTo(0f,tween(200,easing=FastOutSlowInEasing));latestClose() }
    }
    fun rotate(toLandscape:Boolean) {
        val manualLandscape=toLandscape && playback && !editing
        landscape=manualLandscape
        activity.requestedOrientation=if(manualLandscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_USER
        activity.applySystemBars(dark=headerDark,immersive=manualLandscape || (selected.video && !controls),navigationDark=playback || !controls || headerDark)
    }
    fun resetVideoTimer() {lastInteractionTime=SystemClock.elapsedRealtime()}
    fun toggleVideoControls() {more=false;controls=!controls;resetVideoTimer()}
    fun showVideoControls() {more=false;controls=true;resetVideoTimer()}
    fun goBack() { if(more) more=false else if(landscape) rotate(false) else if(slideshow) { slideshow=false;controls=true } else if(playback) close() else animatedClose() }
    fun shareSelected() {
        if(sharing) return
        if(playback)showVideoControls()
        sharing=true
        scope.launch {
            try { shareItem(context,selected,settings[Pref.heif]==true) }
            catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;notice="No se pudo preparar el archivo para enviar"}
            finally{sharing=false}
        }
    }
    BackHandler { goBack() }
    DisposableEffect(activity) {
        activity.updateViewerVisibility(true)
        onDispose {
            activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_USER
            activity.updateViewerVisibility(false)
            activity.applySystemBars(dark=latestThemeDark,immersive=false)
        }
    }
    SideEffect { activity.applySystemBars(dark=editing || headerDark,immersive=!editing && (landscape || (selected.video && !controls)),navigationDark=editing || playback || !controls || headerDark) }
    LaunchedEffect(pager.currentPage) { zoomed=false;more=false;playingUri=null;resumePosition=0L;isPlaying=false;scrubbing=false;controls=true;resetVideoTimer();if(landscape) rotate(false) }
    // Restore the user's orientation setting if playback disappears for any reason.
    LaunchedEffect(playback,editing) { if((!playback || editing) && landscape) rotate(false) }
    LaunchedEffect(playback,isPlaying,controls,lastInteractionTime,scrubbing) {
        if(playback && isPlaying && controls && !scrubbing) {
            delay(3000L)
            controls=false
        }
    }
    LaunchedEffect(slideshow,pager.currentPage) {
        if(slideshow && !selected.video) {
            delay((settings[Pref.seconds] ?: 3)*1000L)
            val next= if(pager.currentPage<items.lastIndex) pager.currentPage+1 else if(settings[Pref.loop]==true) 0 else -1
            if(next>=0) pager.animateScrollToPage(next) else slideshow=false
        }
    }
    if(editing && selected.video) {
        BackHandler { editing=false; controls=true }
        VideoEditor(selected,onClose={editing=false;controls=true},onSaved={editing=false;controls=true;notice="Vídeo editado guardado en Galería"})
        return
    }
    if(editing && !selected.video) {
        ImageEditor(selected,onClose={editing=false;controls=true},onSaved={editing=false;controls=true;notice="Imagen editada guardada en Galería"})
        return
    }
    Box(Modifier.fillMaxSize().onSizeChanged{viewportWidth=it.width;viewportHeight=it.height}.onGloballyPositioned{
        val origin=it.positionInRoot();viewerOrigin[0]=origin.x;viewerOrigin[1]=origin.y
    }) {
        // Fondo negro: se desvanece al arrastrar hacia abajo y al abrir/cerrar, mostrando la cuadrícula detrás.
        Box(Modifier.matchParentSize().graphicsLayer {
            val h=viewportHeight.toFloat()
            alpha=if(h<=1f)0f else reveal.value*(1f-dismissProgress(offsetY,h))
        }.background(Color.Black))
        HorizontalPager(pager,modifier=Modifier.fillMaxSize()
            .swipeDownDismiss(enabled={canDismiss},onDrag={dx,dy->
                if(!dismissSettling) {
                    dismissDragging=true
                    offsetX+=dx;offsetY+=dy
                }
            },onRelease=::finishDismiss)
            .graphicsLayer {
                val w=viewportWidth.toFloat();val h=viewportHeight.toFloat()
                if(w<=1f || h<=1f) { alpha=0f;return@graphicsLayer }
                val progress=dismissProgress(offsetY,h)
                val thumb=thumbs?.map?.get(selected.id)?.translate(Offset(-viewerOrigin[0],-viewerOrigin[1]))
                val aspect=if(selected.width>0 && selected.height>0)selected.width.toFloat()/selected.height else 0f
                val frame=viewerFrame(reveal.value,dismissScale(progress),offsetX,offsetY,w,h,thumb,aspect)
                scaleX=frame.scale;scaleY=frame.scale
                translationX=frame.tx;translationY=frame.ty
                // Sin miniatura visible, la foto se desvanece mientras se reduce.
                alpha=if(thumb!=null)1f else reveal.value
                if(reveal.value<0.999f) {
                    clip=true
                    shape=LocalClip(frame.clip)
                }
            },key={items[it].id},userScrollEnabled=!zoomed && !dismissSettling) { index ->
            val item=items[index]
            if(item.video) {
                if(playingUri==item.uri && pager.settledPage==index && !pager.isScrollInProgress) {
                    VideoPlayer(item,controls,::toggleVideoControls,::showVideoControls,landscape,{showVideoControls();rotate(!landscape)},startPosition=resumePosition,
                    onInteraction=::resetVideoTimer,onPlayingChanged={ playing,requested ->
                        isPlaying=playing
                        // Una espera de búfer tras un salto no debe cambiar la visibilidad.
                        if(!requested)showVideoControls()
                    },onScrubbingChanged={ active -> scrubbing=active;showVideoControls() },onPaused={ pos ->
                        resumePosition=pos;playingUri=null;isPlaying=false;scrubbing=false;showVideoControls()
                        if(landscape) rotate(false)
                    },onEnded={
                        playingUri=null;resumePosition=0L;isPlaying=false;scrubbing=false;showVideoControls()
                        if(landscape) rotate(false)
                        if(slideshow) scope.launch { if(index<items.lastIndex) pager.animateScrollToPage(index+1) else if(settings[Pref.loop]==true) pager.animateScrollToPage(0) else slideshow=false }
                    })
                } else {
                    VideoPreview(item,loader,if(pager.currentPage==index)resumePosition else 0L,enabled=pager.settledPage==index && !pager.isScrollInProgress,onToggle=::toggleVideoControls,onPlay={
                        slideshow=false;isPlaying=false;scrubbing=false;showVideoControls();playingUri=item.uri
                    })
                }
            } else ZoomPhoto(item,loader,{if(slideshow){slideshow=false;controls=true}else controls=!controls},{ if(pager.currentPage==index) zoomed=it })
        }
        // Android 15 dibuja los indicadores sobre la ventana: mantener su fondo
        // temático incluso al ocultar la cortina de una foto (no en modo inmersivo).
        if(!selected.video && !landscape && opened && !hideChrome) Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(headerBackground)
        )
        AnimatedVisibility(visible=curtains,modifier=Modifier.align(Alignment.TopCenter).fillMaxWidth(),enter=fadeIn(tween(180,easing=FastOutSlowInEasing)),exit=fadeOut(tween(180,easing=FastOutSlowInEasing))) {
            Row(Modifier.fillMaxWidth().background(headerBackground).statusBarsPadding().padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(::goBack){Icon(Icons.Default.ArrowBack,"Volver",tint=headerForeground)}
                Column(Modifier.weight(1f).padding(start=4.dp)) {
                    Text(photoDate(selected.date),color=headerForeground,fontSize=17.sp)
                    Text(photoTime(selected.date),color=headerTime,fontSize=13.sp)
                }
                if(playback) IconButton(enabled=!sharing,onClick=::shareSelected) { Icon(Icons.Default.Share,"Compartir",tint=headerForeground) }
            }
        }
        if(!playback) {
            if(more && controls) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.22f)).clickable { more=false })
            key(selected.uri) {
                PhotoActions(
                    item=selected,settings=settings,visible=curtains,more=more,modifier=Modifier.align(Alignment.BottomCenter),
                    onMore={more=it},share=::shareSelected,onSlideshow={more=false;slideshow=true;controls=false},
                    onRenamed={renamed[selected.uri.toString()]=it},onDeleted=close,notice={notice=it},
                    onEdit={more=false;slideshow=false;editing=true}
                )
            }
        }
        if(sharing) CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
    notice?.let { AlertDialog(onDismissRequest={notice=null},text={Text(it)},confirmButton={TextButton({notice=null}){Text("Aceptar")}}) }
}
@Composable private fun VideoPreview(item:Medium,loader:ImageLoader,position:Long,enabled:Boolean,onToggle:()->Unit,onPlay:()->Unit) {
    val latestToggle by rememberUpdatedState(onToggle)
    val context=LocalContext.current
    val request=remember(context,item.id,item.modified,position){GalleryImages.full(context,item,position)}
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        AsyncImage(model=request,
            imageLoader=loader,contentDescription=item.name,modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
        if(enabled) Box(Modifier.matchParentSize().pointerInput(item.uri) { detectTapGestures(onTap={latestToggle()}) })
        if(enabled) IconButton(onClick=onPlay,modifier=Modifier.size(60.dp).background(Color.White.copy(alpha=.96f),androidx.compose.foundation.shape.CircleShape)) {
            Icon(Icons.Default.PlayArrow,"Reproducir vídeo",tint=Color.Black,modifier=Modifier.size(35.dp))
        }
    }
}

@Composable private fun ZoomPhoto(item:Medium,loader:ImageLoader,tap:()->Unit,onZoom:(Boolean)->Unit) {
    var scale by remember(item.uri){mutableFloatStateOf(1f)}
    var offset by remember(item.uri){mutableStateOf(Offset.Zero)}
    val context=LocalContext.current
    val request=remember(context,item.id,item.modified){GalleryImages.full(context,item)}
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val width=constraints.maxWidth.toFloat()
        val height=constraints.maxHeight.toFloat()
        val transform=rememberTransformableState { zoom,pan,_ ->
            scale=(scale*zoom).coerceIn(1f,5f)
            val limitX=width*(scale-1f)/2; val limitY=height*(scale-1f)/2
            offset=Offset((offset.x+pan.x).coerceIn(-limitX,limitX),(offset.y+pan.y).coerceIn(-limitY,limitY))
            onZoom(scale>1f)
        }
        Box(Modifier.fillMaxSize().pointerInput(item.uri){detectTapGestures(onTap={tap()},onDoubleTap={ scale=if(scale>1f)1f else 2.5f;offset=Offset.Zero;onZoom(scale>1f) })}.transformable(transform,canPan={scale>1f})) {
            AsyncImage(model=request,imageLoader=loader,contentDescription=item.name,modifier=Modifier.fillMaxSize().graphicsLayer { scaleX=scale;scaleY=scale;translationX=offset.x;translationY=offset.y },contentScale=ContentScale.Fit)
        }
    }
}
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable private fun VideoPlayer(item:Medium,controls:Boolean,toggle:()->Unit,showControls:()->Unit,landscape:Boolean,rotate:()->Unit,startPosition:Long,onInteraction:()->Unit,onPlayingChanged:(Boolean,Boolean)->Unit,onScrubbingChanged:(Boolean)->Unit,onPaused:(Long)->Unit,onEnded:()->Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current
    val player=remember(item.uri){ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(item.uri));seekTo(startPosition.coerceAtLeast(0L));prepare();playWhenReady=true }}
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    val window=(context as MainActivity).window
    DisposableEffect(window,isPlaying) {
        if(isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    var position by remember { mutableLongStateOf(startPosition) }
    var duration by remember { mutableLongStateOf(item.duration.coerceAtLeast(1)) }
    var wantsPlayback by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val latestEnded by rememberUpdatedState(onEnded)
    val tapScope=rememberCoroutineScope()
    val latestToggle by rememberUpdatedState(toggle)
    val latestShow by rememberUpdatedState(showControls)
    val latestInteraction by rememberUpdatedState(onInteraction)
    val latestPlaying by rememberUpdatedState(onPlayingChanged)
    val latestScrubbing by rememberUpdatedState(onScrubbingChanged)
    var tapCount by remember { mutableIntStateOf(0) }
    var tapSide by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    var sequenceTarget by remember { mutableLongStateOf(0L) }
    var overlaySeconds by remember { mutableIntStateOf(0) }
    var tapJob by remember { mutableStateOf<Job?>(null) }
    fun interactWithControl() {
        tapJob?.cancel();tapJob=null;tapCount=0;overlaySeconds=0
        latestShow()
    }
    fun jump(delta:Long,base:Long=player.currentPosition):Long {
        val total=player.duration.takeIf { it>0 } ?: duration.coerceAtLeast(1)
        val target=(base + delta).coerceIn(0L,total)
        player.seekTo(target)
        position=target
        dragging=false
        return target
    }
    DisposableEffect(player,lifecycle) {
        val listener=object:Player.Listener {
            override fun onIsPlayingChanged(playing:Boolean) {
                isPlaying=playing
                if(!playing) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                latestPlaying(playing,player.playWhenReady)
            }
            override fun onPlayWhenReadyChanged(playWhenReady:Boolean,reason:Int) { isPlaying=player.isPlaying;latestPlaying(player.isPlaying,playWhenReady) }
            override fun onPlaybackStateChanged(playbackState:Int) { if(playbackState==Player.STATE_ENDED)latestEnded() }
            override fun onPlayerError(e:androidx.media3.common.PlaybackException){error=true;latestShow()}
        }
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP) { player.pause();window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }}
        player.addListener(listener);lifecycle.lifecycle.addObserver(observer)
        latestPlaying(player.isPlaying,player.playWhenReady)
        onDispose { lifecycle.lifecycle.removeObserver(observer);player.removeListener(listener);player.release();latestPlaying(false,false);latestScrubbing(false) }
    }
    LaunchedEffect(player){while(true){if(!dragging)position=player.currentPosition.coerceAtLeast(0);duration=player.duration.takeIf{it>0}?:item.duration.coerceAtLeast(1);wantsPlayback=player.playWhenReady;delay(250)}}
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory={PlayerView(it).apply {useController=false;isClickable=false;isLongClickable=false;isFocusable=false;this.player=player;setShutterBackgroundColor(android.graphics.Color.BLACK)}},modifier=Modifier.fillMaxSize(),update={it.player=player},onReset=null,onRelease={it.player=null})
        // Capa de gestos por encima de PlayerView y por debajo de los botones.
        Box(Modifier.matchParentSize().pointerInput(player) {
            detectTapGestures(onTap={ point ->
                latestInteraction()
                val side=if(point.x < size.width/2f) -1 else 1
                val now=SystemClock.uptimeMillis()
                val rapid=side==tapSide && now-lastTap<=ViewConfiguration.getDoubleTapTimeout().toLong() && tapCount>0
                if(!rapid) {
                    if(tapCount==1) latestToggle()
                    tapCount=1;tapSide=side;overlaySeconds=0
                } else tapCount++
                lastTap=now
                tapJob?.cancel()
                if(tapCount>=2 && !error) {
                    sequenceTarget=jump(side*5_000L,if(tapCount==2)player.currentPosition else sequenceTarget)
                    overlaySeconds=(tapCount-1)*5
                }
                tapJob=tapScope.launch {
                    delay(ViewConfiguration.getDoubleTapTimeout().toLong())
                    // Solo un toque aislado alterna las cortinas; una secuencia rápida solo busca.
                    if(tapCount==1) latestToggle()
                    tapCount=0
                    delay(350)
                    overlaySeconds=0
                }
            })
        })
        AnimatedVisibility(visible=overlaySeconds>0,modifier=Modifier.align(if(tapSide<0)Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal=18.dp),enter=fadeIn(),exit=fadeOut()) {
            Text(if(tapSide<0)"« -${overlaySeconds}s" else "» +${overlaySeconds}s",color=Color.White,fontSize=20.sp,
                modifier=Modifier.background(Color.Black.copy(alpha=.64f),RoundedCornerShape(28.dp)).padding(horizontal=16.dp,vertical=12.dp))
        }
        if(error)Text("No se puede reproducir este vídeo",color=Color.White,modifier=Modifier.align(Alignment.Center).background(Color.Black).padding(16.dp))
        AnimatedVisibility(visible=controls && !error,modifier=Modifier.align(Alignment.Center),enter=fadeIn(tween(180,easing=FastOutSlowInEasing)),exit=fadeOut(tween(180,easing=FastOutSlowInEasing))) {
            Row(horizontalArrangement=Arrangement.spacedBy(40.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick={interactWithControl();jump(-10_000L)},modifier=Modifier.size(48.dp).background(Color.Black.copy(alpha=.52f),androidx.compose.foundation.shape.CircleShape)) {
                    Icon(Icons.Default.Replay10,"Retroceder 10 segundos",tint=Color(0xFFB0B0B5),modifier=Modifier.size(29.dp))
                }
                IconButton(onClick={interactWithControl();if(player.playWhenReady){player.pause();onPaused(player.currentPosition.coerceAtLeast(0L))} else {if(player.playbackState==Player.STATE_ENDED){player.seekTo(0);position=0};player.play()}},modifier=Modifier.size(58.dp).background(Color.White.copy(alpha=.94f),androidx.compose.foundation.shape.CircleShape)) {
                    Icon(if(wantsPlayback)Icons.Default.Pause else Icons.Default.PlayArrow,if(wantsPlayback)"Pausar" else "Reproducir",tint=Color.Black,modifier=Modifier.size(36.dp))
                }
                IconButton(onClick={interactWithControl();jump(10_000L)},modifier=Modifier.size(48.dp).background(Color.Black.copy(alpha=.52f),androidx.compose.foundation.shape.CircleShape)) {
                    Icon(Icons.Default.Forward10,"Adelantar 10 segundos",tint=Color(0xFFB0B0B5),modifier=Modifier.size(29.dp))
                }
            }
        }
        AnimatedVisibility(visible=controls,modifier=Modifier.align(Alignment.BottomCenter).fillMaxWidth(),enter=fadeIn(tween(180,easing=FastOutSlowInEasing)),exit=fadeOut(tween(180,easing=FastOutSlowInEasing))) {
          Column(Modifier.fillMaxWidth().navigationBarsPadding().background(Color.Black.copy(alpha=.72f)).padding(10.dp)){
            VideoSeekBar(
                position=position,duration=duration,
                onChange={ if(!dragging)interactWithControl();dragging=true;position=it;latestScrubbing(true) },
                onFinish={ target -> interactWithControl();player.seekTo(target);position=target;dragging=false;latestScrubbing(false) }
            )
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("${durationLabel(position)} / ${durationLabel(duration)}",color=Color.White,fontSize=13.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick={interactWithControl();rotate()}){Icon(if(landscape)Icons.Default.FullscreenExit else Icons.Default.Fullscreen,if(landscape)"Volver a rotación del sistema" else "Pantalla horizontal",tint=Color.White)}
            }
          }
        }
    }
}
// Área táctil amplia, carril de 3 dp y pulgar circular de 12 dp.
@Composable private fun VideoSeekBar(position:Long,duration:Long,onChange:(Long)->Unit,onFinish:(Long)->Unit) {
    val safeDuration=duration.coerceAtLeast(1L)
    val fraction=(position.toDouble()/safeDuration).coerceIn(0.0,1.0).toFloat()
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    val total by rememberUpdatedState(safeDuration)
    Canvas(Modifier.fillMaxWidth().height(36.dp).semantics {
        contentDescription="Progreso del vídeo"
        progressBarRangeInfo=ProgressBarRangeInfo(fraction,0f..1f)
        setProgress { target ->
            val value=(target.coerceIn(0f,1f)*safeDuration).toLong()
            finish(value); true
        }
    }.pointerInput(Unit) {
        awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false)
            val edge=6.dp.toPx()
            fun time(x:Float):Long {
                val range=(size.width-2*edge).coerceAtLeast(1f)
                return (((x-edge)/range).coerceIn(0f,1f)*total).toLong()
            }
            var target=time(down.position.x)
            down.consume()
            change(target)
            try {
                while(true) {
                    val event=awaitPointerEvent()
                    val pointer=event.changes.firstOrNull { it.id==down.id } ?: break
                    target=time(pointer.position.x)
                    pointer.consume()
                    change(target)
                    if(!pointer.pressed) break
                }
            } finally {
                finish(target)
            }
        }
    }) {
        val r=6.dp.toPx()
        val y=size.height/2f
        val left=r
        val right=(size.width-r).coerceAtLeast(left)
        val x=left+(right-left)*fraction
        drawLine(Color(0x55FFFFFF),Offset(left,y),Offset(right,y),strokeWidth=3.dp.toPx(),cap=StrokeCap.Round)
        if(fraction>0f) drawLine(Color(0xFF2979FF),Offset(left,y),Offset(x,y),strokeWidth=3.dp.toPx(),cap=StrokeCap.Round)
        drawCircle(Color(0xFF2979FF),radius=r,center=Offset(x,y))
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
