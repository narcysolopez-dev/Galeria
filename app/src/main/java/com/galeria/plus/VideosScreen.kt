@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.galeria.plus

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import kotlinx.coroutines.flow.collect

@Composable internal fun VideosScreen(
    items:List<Medium>, totalCount:Int, columns:Int, loader:ImageLoader,
    camera:Boolean,onCameraChange:(Boolean)->Unit,listMode:Boolean,onListModeChange:(Boolean)->Unit,
    query:String,bounds:ThumbBounds?,onLongClick:(Medium)->Unit,onClick:(Medium)->Unit
){
    // Guardar las posiciones de lista y cuadrícula por separado.
    val gridState=rememberLazyGridState()
    val listState=rememberLazyListState()
    var showFilter by remember { mutableStateOf(true) }
    LaunchedEffect(listMode,camera,query,gridState,listState){
        showFilter=true
        var previous:VideoScrollPosition?=null
        snapshotFlow {
            if(listMode) VideoScrollPosition(listState.firstVisibleItemIndex,listState.firstVisibleItemScrollOffset,listState.canScrollBackward)
            else VideoScrollPosition(gridState.firstVisibleItemIndex,gridState.firstVisibleItemScrollOffset,gridState.canScrollBackward)
        }.collect { current ->
            showFilter=videoPillVisible(previous,current,showFilter)
            previous=current
        }
    }

    Box(Modifier.fillMaxSize()){
        Column(Modifier.fillMaxSize()){
            Text(videoCountLabel(items.size,totalCount),
                modifier=Modifier.align(Alignment.CenterHorizontally).padding(top=10.dp,bottom=2.dp),
                color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
                val action=if(listMode)"Ver cuadrícula" else "Ver lista"
                IconButton(onClick={onListModeChange(!listMode)},modifier=Modifier.size(44.dp)){
                    Icon(if(listMode)Icons.Default.GridView else Icons.Default.ViewList,contentDescription=action,
                        tint=MaterialTheme.colorScheme.onSurface,modifier=Modifier.size(23.dp))
                }
            }
            if(items.isEmpty()){
                Box(Modifier.fillMaxWidth().weight(1f).padding(24.dp),contentAlignment=Alignment.Center){
                    Text(if(camera)"No hay vídeos de la cámara" else "No hay vídeos",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=15.sp)
                }
            }else if(listMode){
                LazyColumn(state=listState,modifier=Modifier.fillMaxWidth().weight(1f),contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=86.dp)){
                    items(items,key={it.id},contentType={"video-row"}){item->
                        VideoListRow(item,loader,bounds,onClick={onClick(item)},onLongClick={onLongClick(item)})
                        HorizontalDivider(color=MaterialTheme.colorScheme.surfaceVariant,thickness=0.5.dp)
                    }
                }
            }else{
                LazyVerticalGrid(GridCells.Fixed(columns.coerceIn(3,4)),state=gridState,
                    modifier=Modifier.fillMaxWidth().weight(1f),contentPadding=PaddingValues(bottom=86.dp),
                    horizontalArrangement=Arrangement.spacedBy(2.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    items(items,key={it.id},contentType={"video"}){item->
                        VideoThumb(item,loader,bounds,Modifier.aspectRatio(1f)
                            .combinedClickable(onClick={onClick(item)},onLongClick={onLongClick(item)}))
                    }
                }
            }
        }
        val canScrollBack=if(listMode)listState.canScrollBackward else gridState.canScrollBackward
        AnimatedPhotoFilterPill(visible=showFilter||!canScrollBack||items.isEmpty(),camera=camera,
            onCameraChange=onCameraChange,modifier=Modifier.align(Alignment.BottomCenter))
    }
}

@Composable private fun VideoThumb(item:Medium,loader:ImageLoader,bounds:ThumbBounds?,modifier:Modifier){
    val positioned=if(bounds!=null)Modifier.onGloballyPositioned{bounds.map[item.id]=it.boundsInRoot()} else Modifier
    if(bounds!=null)DisposableEffect(bounds,item.id){onDispose{bounds.map.remove(item.id)}}
    Thumbnail(item,loader,modifier.then(positioned))
}

@Composable private fun VideoListRow(item:Medium,loader:ImageLoader,bounds:ThumbBounds?,onClick:()->Unit,onLongClick:()->Unit){
    val muted=MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().combinedClickable(onClick=onClick,onLongClick=onLongClick).padding(vertical=8.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
        VideoThumb(item,loader,bounds,Modifier.size(82.dp).clip(RoundedCornerShape(9.dp)))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text(item.name.ifBlank{"Vídeo"},fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(videoDateLabel(item.day),fontSize=12.sp,color=muted,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text(videoSizeLabel(item.sizeBytes),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurface,maxLines=1)
            Text(durationLabel(item.duration),fontSize=12.sp,color=muted,maxLines=1)
        }
    }
}
