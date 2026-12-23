@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
package com.galeria.plus

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlin.math.abs

private val movieYellow=Color(0xFFFFD600)
private val movieTile=Color(0xFF262628)
private val movieTabs=listOf("Editor","Filtros","Subtítulos","Bandas sonoras","Tasa de exposición")

@Composable
internal fun VideoEditor(item:Medium,onClose:()->Unit,onSaved:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val initial=remember(item.uri){MovieEdit(0,item.duration.coerceAtLeast(1L))}
    var edit by remember(item.uri){mutableStateOf(initial)}
    var duration by remember(item.uri){mutableLongStateOf(initial.end)}
    var tab by remember{mutableIntStateOf(0)}
    var position by remember{mutableLongStateOf(0)}
    var playing by remember{mutableStateOf(false)}
    var saving by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var textDialog by remember{mutableStateOf(false)}
    var draft by remember{mutableStateOf("")}
    var musicIndex by remember{mutableIntStateOf(0)}
    var loadingMusic by remember{mutableStateOf(false)}
    var frames by remember(item.uri){mutableStateOf<List<Bitmap?>>(emptyList())}
    val player=remember(item.uri){ExoPlayer.Builder(context).build().apply{
        setMediaItem(MediaItem.fromUri(item.uri))
        setVideoEffects(emptyList())
        prepare()
    }}
    val musicPlayer=remember{ExoPlayer.Builder(context).build().apply{repeatMode=Player.REPEAT_MODE_ALL}}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            try{context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
            edit=edit.copy(music=uri);musicIndex=1
        }
    }
    DisposableEffect(player,musicPlayer,lifecycle){
        val listener=object:Player.Listener{
            override fun onPlayerError(failure:androidx.media3.common.PlaybackException){error="No se pudo reproducir el vídeo o aplicar el efecto en este dispositivo."}
        }
        val audioListener=object:Player.Listener{
            override fun onPlayerError(failure:androidx.media3.common.PlaybackException){error="No se pudo reproducir el audio seleccionado."}
        }
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP){player.pause();musicPlayer.pause()}}
        player.addListener(listener);musicPlayer.addListener(audioListener);lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer);player.removeListener(listener);musicPlayer.removeListener(audioListener);player.release();musicPlayer.release()}
    }
    DisposableEffect(playing){
        val window=(context as? android.app.Activity)?.window
        if(playing)window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose{window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}
    }
    LaunchedEffect(item.uri){
        frames=withContext(Dispatchers.IO){
            val retriever=MediaMetadataRetriever()
            try{
                retriever.setDataSource(context,item.uri)
                val total=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:item.duration
                List(9){i->
                    val time=(total.coerceAtLeast(1L)*(i+.5)/9*1000).toLong()
                    try{if(Build.VERSION.SDK_INT>=27)retriever.getScaledFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,160,120)
                    else retriever.getFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let{original->
                        Bitmap.createScaledBitmap(original,160,120,true).also{if(it!==original)original.recycle()}
                    }}catch(_:Exception){null}
                }
            }catch(_:Exception){emptyList()}finally{retriever.release()}
        }
    }
    LaunchedEffect(edit.rotation,edit.ratio,edit.look,edit.title,edit.style){
        try{
            player.setVideoEffects(movieEffects(edit))
            if(!player.isPlaying && player.playbackState==Player.STATE_READY)player.seekTo(player.currentPosition)
        }catch(_:Exception){error="El dispositivo no admite este efecto en vista previa."}
    }
    LaunchedEffect(edit.mute){player.volume=if(edit.mute)0f else 1f}
    LaunchedEffect(edit.music){
        musicPlayer.pause();musicPlayer.clearMediaItems()
        edit.music?.let { musicPlayer.setMediaItem(MediaItem.fromUri(it));musicPlayer.prepare() }
    }
    fun seek(to:Long){
        val target=to.coerceIn(edit.start,edit.end)
        player.seekTo(target);position=target
        val length=musicPlayer.duration
        if(edit.music!=null&&length>0)musicPlayer.seekTo((target-edit.start).coerceAtLeast(0)%length)
    }
    fun toggle(){
        if(player.playWhenReady){player.pause();musicPlayer.pause()}
        else{if(position<edit.start||position>=edit.end-100||player.playbackState==Player.STATE_ENDED)seek(edit.start);player.play()}
    }
    LaunchedEffect(player){
        while(true){
            val total=player.duration
            if(total>0 && total!=duration){
                val previous=duration;duration=total
                val start=edit.start.coerceIn(0L,(total-1).coerceAtLeast(0))
                edit=edit.copy(start=start,end=if(edit.end==previous)total else edit.end.coerceIn(start+1,total))
            }
            position=player.currentPosition.coerceAtLeast(0)
            if(player.playWhenReady && (position>=edit.end || player.playbackState==Player.STATE_ENDED)){
                player.pause();player.seekTo(edit.start);position=edit.start
            }
            playing=player.isPlaying
            val musicDuration=musicPlayer.duration
            val shouldPlay=playing && edit.music!=null
            if(shouldPlay && musicDuration>0){
                val expected=(position-edit.start).coerceAtLeast(0)%musicDuration
                if(!musicPlayer.playWhenReady || abs(musicPlayer.currentPosition-expected)>450)musicPlayer.seekTo(expected)
            }
            if(musicPlayer.playWhenReady!=shouldPlay)musicPlayer.playWhenReady=shouldPlay
            delay(100)
        }
    }
    BackHandler{if(!saving)onClose()}
    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding(),horizontalAlignment=Alignment.CenterHorizontally){
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick=onClose,enabled=!saving){Text("Cancelar",color=Color.White,fontSize=16.sp)}
            IconButton(enabled=!saving,onClick={
                player.pause();edit=MovieEdit(0,duration);musicIndex=0;player.seekTo(0)
            }){Icon(Icons.Default.Refresh,"Restablecer edición",tint=Color.White)}
            Spacer(Modifier.weight(1f))
            TextButton(enabled=!saving&&!loadingMusic&&duration>1,onClick={
                player.pause();musicPlayer.pause();saving=true
                val snapshot=edit
                scope.launch{
                    try{exportMovie(context,item,snapshot);onSaved()}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){error="No se pudo exportar el vídeo: "+(e.localizedMessage?: "formato no compatible")}
                    finally{saving=false}
                }
            }){Text("Guardar",color=if(saving)Color.Gray else Color.White,fontSize=16.sp)}
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal=4.dp),contentAlignment=Alignment.Center){
            AndroidView(factory={ctx->PlayerView(ctx).apply{
                useController=false;setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);this.player=player
            }},modifier=Modifier.fillMaxSize(),update={it.player=player},onRelease={it.player=null})
            if(saving)Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xE6262628)).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){
                CircularProgressIndicator(color=movieYellow)
                Spacer(Modifier.height(12.dp));Text("Exportando vídeo…",color=Color.White)
            }
        }
        Box(Modifier.fillMaxWidth().height(58.dp).padding(horizontal=21.dp)){
            MovieRound(if(playing)Icons.Default.Pause else Icons.Default.PlayArrow,if(playing)"Pausar" else "Reproducir",Modifier.align(Alignment.CenterStart),!saving,::toggle)
            if(tab==0){
                Text("${durationLabel((position-edit.start).coerceAtLeast(0))} / ${durationLabel(edit.end-edit.start)}",
                    color=Color.White,fontSize=13.sp,modifier=Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(movieTile).padding(horizontal=14.dp,vertical=8.dp))
                MovieRound(Icons.Default.RotateRight,"Rotar 90°",Modifier.align(Alignment.CenterEnd),!saving){edit=edit.copy(rotation=(edit.rotation+90)%360)}
            }
            if(tab==3)MovieRound(if(edit.mute)Icons.Default.VolumeOff else Icons.Default.VolumeUp,if(edit.mute)"Activar audio original" else "Silenciar audio original",Modifier.align(Alignment.CenterEnd),!saving){edit=edit.copy(mute=!edit.mute)}
        }
        Box(Modifier.fillMaxWidth().height(112.dp),contentAlignment=Alignment.Center){
            when(tab){
                0->MovieTimeline(duration,edit,position,frames,!saving,onRange={start,end,preview->
                    player.pause();edit=edit.copy(start=start,end=end);seek(preview)
                },onSeek=::seek)
                1->LazyRow(contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    itemsIndexed(movieLooks){i,look->
                        MovieOption(look.name,edit.look==i,!saving,{edit=edit.copy(look=i)}) {
                            frames.firstOrNull{it!=null}?.let{bitmap->
                                Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,colorFilter=ColorFilter.colorMatrix(ColorMatrix(look.thumbnailMatrix())))
                            }
                            Text(look.name,color=Color.White,fontSize=11.sp,maxLines=2,textAlign=TextAlign.Center,modifier=Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha=.55f)).padding(3.dp))
                        }
                    }
                }
                2->LazyRow(contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    itemsIndexed(movieTitles){i,title->MovieOption(title,edit.style==i,!saving,{
                        when(i){0->edit=edit.copy(title="",style=0);1->{draft=edit.title;textDialog=true};else->edit=edit.copy(title=title,style=i)}
                    }) {
                        Text(title,color=Color.White,fontSize=if(i<2)26.sp else 12.sp,textAlign=TextAlign.Center,modifier=Modifier.align(Alignment.Center).padding(4.dp))
                    }}
                }
                3->LazyRow(contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    itemsIndexed(listOf("Sin música","Mi música","Ocio","Brisa","Sueños")){i,label->
                        MovieOption(label,musicIndex==i,!saving&&!loadingMusic,{
                            when(i){
                                0->{edit=edit.copy(music=null);musicIndex=0}
                                1->picker.launch(arrayOf("audio/*"))
                                else->{loadingMusic=true;scope.launch{
                                    try{edit=edit.copy(music=localMovieMusic(context,i-2));musicIndex=i}
                                    catch(e:CancellationException){throw e}
                                    catch(_:Exception){error="No se pudo preparar la música local."}
                                    finally{loadingMusic=false}
                                }}
                            }
                        }){
                            Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
                                Icon(if(i==0)Icons.Default.Block else Icons.Default.MusicNote,null,tint=Color.White,modifier=Modifier.size(26.dp))
                                Text(label,color=Color.White,fontSize=11.sp,textAlign=TextAlign.Center)
                            }
                        }
                    }
                }
                4->Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
                    RatioOption(0,edit.ratio==0,!saving){edit=edit.copy(ratio=0)}
                    Spacer(Modifier.width(8.dp))
                    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(end=12.dp)){
                        itemsIndexed(movieRatios.drop(1)){i,_->RatioOption(i+1,edit.ratio==i+1,!saving){edit=edit.copy(ratio=i+1)}}
                    }
                }
            }
        }
        LazyRow(Modifier.fillMaxWidth().height(58.dp),contentPadding=PaddingValues(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(22.dp),verticalAlignment=Alignment.CenterVertically){
            itemsIndexed(movieTabs){i,title->
                Column(Modifier.clickable(enabled=!saving){tab=i}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(title,color=if(tab==i)movieYellow else Color(0xFFCCCCCC),fontSize=14.sp,maxLines=1)
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.width(18.dp).height(2.dp).background(if(tab==i)movieYellow else Color.Transparent,CircleShape))
                }
            }
        }
    }
    if(textDialog)AlertDialog(onDismissRequest={textDialog=false},title={Text("Subtítulo personalizado")},text={OutlinedTextField(draft,{draft=it.take(120)},placeholder={Text("Introducir texto")})},confirmButton={TextButton({edit=edit.copy(title=draft.trim(),style=1);textDialog=false}){Text("Aplicar")}},dismissButton={TextButton({textDialog=false}){Text("Cancelar")}})
    error?.let{message->AlertDialog(onDismissRequest={error=null},text={Text(message)},confirmButton={TextButton({error=null}){Text("Aceptar")}})}
}

@Composable private fun MovieRound(icon:ImageVector,label:String,modifier:Modifier,enabled:Boolean,onClick:()->Unit){
    IconButton(onClick=onClick,enabled=enabled,modifier=modifier.size(42.dp).background(movieTile,CircleShape)){Icon(icon,label,tint=Color.White,modifier=Modifier.size(22.dp))}
}
@Composable private fun MovieOption(label:String,selected:Boolean,enabled:Boolean,onClick:()->Unit,content:@Composable BoxScope.()->Unit){
    val shape=RoundedCornerShape(9.dp)
    Box(Modifier.size(78.dp).clip(shape).background(movieTile).border(if(selected)2.dp else 1.dp,if(selected)movieYellow else Color(0xFF39393B),shape).clickable(enabled=enabled,onClick=onClick),content=content)
}
@Composable private fun RatioOption(index:Int,selected:Boolean,enabled:Boolean,onClick:()->Unit){
    val (label,ratio)=movieRatios[index]
    val ink=if(selected)Color.Black else Color.White
    Column(Modifier.size(72.dp,78.dp).clip(RoundedCornerShape(9.dp)).background(if(selected)movieYellow else movieTile).clickable(enabled=enabled,onClick=onClick),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        val r=if(ratio==0f)1.25f else ratio
        Box(Modifier.size((29*r.coerceAtMost(1f)).dp,(29/r.coerceAtLeast(1f)).dp).border(1.8.dp,ink,RoundedCornerShape(2.dp)))
        Spacer(Modifier.height(8.dp));Text(label,color=ink,fontSize=11.sp)
    }
}
@Composable private fun MovieTimeline(duration:Long,edit:MovieEdit,position:Long,frames:List<Bitmap?>,enabled:Boolean,onRange:(Long,Long,Long)->Unit,onSeek:(Long)->Unit){
    val latest by rememberUpdatedState(edit)
    val change by rememberUpdatedState(onRange)
    val seek by rememberUpdatedState(onSeek)
    val total=duration.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().padding(horizontal=22.dp),horizontalAlignment=Alignment.CenterHorizontally){
        BoxWithConstraints(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(7.dp)).background(movieTile)
            .pointerInput(total,enabled){
                var dragMode=0;var dragX=0f
                if(enabled)detectDragGestures(onDragStart={p->
                    // Drag the nearest endpoint; the middle acts as a scrubber.
                    val s=latest.start.toFloat()/total*size.width
                    val e=latest.end.toFloat()/total*size.width
                    val hit=28.dp.toPx()
                    dragMode=if(abs(p.x-s)<=hit&&abs(p.x-s)<=abs(p.x-e))1 else if(abs(p.x-e)<=hit)2 else 0
                    dragX=p.x
                }){pointer,delta->
                    pointer.consume();dragX=(dragX+delta.x).coerceIn(0f,size.width.toFloat())
                    val t=(dragX/size.width*total).toLong()
                    val gap= minOf(300L,total)
                    when(dragMode){
                        1->{val start=t.coerceIn(0L,(latest.end-gap).coerceAtLeast(0));change(start,latest.end,start)}
                        2->{val end=t.coerceIn((latest.start+gap).coerceAtMost(total),total);change(latest.start,end,end-1)}
                        else->seek(t)
                    }
                }
            }.pointerInput(total,enabled){if(enabled)detectTapGestures{seek((it.x/size.width*total).toLong())}}){
            val w=maxWidth
            Row(Modifier.matchParentSize()){
                repeat(9){i->
                    Box(Modifier.weight(1f).fillMaxHeight().background(movieTile)){
                        frames.getOrNull(i)?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
                    }
                }
            }
            val start=w*(edit.start.toFloat()/total)
            val end=w*(edit.end.toFloat()/total)
            if(start>0.dp)Box(Modifier.width(start).fillMaxHeight().background(Color.Black.copy(alpha=.60f)))
            if(end<w)Box(Modifier.offset(x=end).width(w-end).fillMaxHeight().background(Color.Black.copy(alpha=.60f)))
            Box(Modifier.offset(x=start).width((end-start).coerceAtLeast(1.dp)).fillMaxHeight().border(2.dp,movieYellow,RoundedCornerShape(5.dp)))
            for(x in listOf(start,end)){
                Box(Modifier.offset(x=(x-7.dp).coerceIn(0.dp,(w-14.dp).coerceAtLeast(0.dp))).width(14.dp).fillMaxHeight().background(movieYellow,RoundedCornerShape(4.dp)),contentAlignment=Alignment.Center){
                    Box(Modifier.size(4.dp).background(Color.Black,CircleShape))
                }
            }
            Box(Modifier.offset(x=(w*(position.toFloat()/total).coerceIn(0f,1f)-1.dp).coerceIn(0.dp,(w-2.dp).coerceAtLeast(0.dp))).width(2.dp).fillMaxHeight().background(Color.White))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(durationLabel(edit.start),color=Color.LightGray,fontSize=11.sp);Text(durationLabel(edit.end),color=Color.LightGray,fontSize=11.sp)}
    }
}
