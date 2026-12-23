@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.galeria.plus

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val collageYellow=Color(0xFFFFD600)
private val collageBlue=Color(0xFF0A74E6)
private val collagePanel=Color(0xFF1C1C1E)

@Composable internal fun CollageFlow(
    source:List<Medium>,cols:Int,loader:ImageLoader,onClose:()->Unit,onSaved:()->Unit,
    initial:List<Medium> = emptyList()
) {
    val photosOnly by rememberComputedState(emptyList<Medium>(),source) {
        withContext(Dispatchers.IO) { source.filter{!it.video && !it.trashed}.distinctBy{it.uri} }
    }
    var photos by remember { mutableStateOf(initial.filter{!it.video}.distinctBy{it.uri}.take(6).map{CollagePhoto(it)}) }
    var editing by remember { mutableStateOf(photos.isNotEmpty()) }
    var replacement by remember { mutableIntStateOf(-1) }
    val editorState=remember { CollageEditorState() }
    if(!editing || replacement>=0) {
        val replacing=replacement>=0
        val choices=if(replacing) remember(photosOnly,photos,replacement) {
            val otherIds=photos.filterIndexed{index,_->index!=replacement}.map{it.item.uri}.toSet()
            photosOnly.filter{it.uri !in otherIds}
        } else photosOnly
        key(replacement,editing) {
            CollagePicker(choices,cols,loader,if(replacing)1 else 6,
                initial=if(replacing)emptyList() else photos.map{it.item},
                onClose={if(replacing)replacement=-1 else onClose()},
                onConfirm={ picked ->
                    if(replacing) {
                        photos=photos.mapIndexed{index,photo->if(index==replacement)CollagePhoto(picked.first()) else photo}
                        replacement=-1
                    } else {
                        photos=picked.map{CollagePhoto(it)}
                        stateResetForSelection(editorState,photos.size)
                        editing=true
                    }
                })
        }
    } else CollageEditor(photos,editorState,onChange={photos=it},onReplace={replacement=it},onCancel={editing=false},onSaved=onSaved)
}

@Immutable private data class PickerAlbum(val name:String,val path:String,val photos:List<Medium>)
@Composable private fun CollagePicker(
    source:List<Medium>,cols:Int,loader:ImageLoader,max:Int,initial:List<Medium>,
    onClose:()->Unit,onConfirm:(List<Medium>)->Unit
) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var selected by remember { mutableStateOf(initial.take(max)) }
    val selectedUris=remember(selected){selected.map{it.uri}.toSet()}
    val pages=rememberPagerState{2}
    var album by remember { mutableStateOf<PickerAlbum?>(null) }
    val albums by rememberComputedState(emptyList<PickerAlbum>(),source) {
        withContext(Dispatchers.IO) {
            val named=source.groupBy{it.albumRoute().ifBlank{it.bucket}}
                .map{(path,items)->PickerAlbum(items.first().bucket,path,items)}
                .sortedBy{it.name.lowercase()}
            listOf(PickerAlbum("Todas las fotos","",source))+named
        }
    }
    fun toggle(item:Medium) {
        if(item.video)return
        if(item.uri in selectedUris)selected=selected.filterNot{it.uri==item.uri}
        else if(max==1)selected=listOf(item)
        else if(selected.size<max)selected=selected+item
        else android.widget.Toast.makeText(context,"Puedes seleccionar hasta 6 fotos",android.widget.Toast.LENGTH_SHORT).show()
    }
    BackHandler { if(album!=null)album=null else onClose() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min=60.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onClose){Icon(Icons.Default.Close,"Cerrar selección")}
            val title=if(max==1)"Selecciona una foto" else "Seleccione de 1 hasta 6 fotos"
            Text(title+if(selected.isNotEmpty())" (${selected.size})" else "",modifier=Modifier.weight(1f),fontSize=16.sp,
                textAlign=TextAlign.Center,fontWeight=FontWeight.Medium)
            IconButton(onClick={onConfirm(selected)},enabled=selected.size in 1..max) {
                Icon(Icons.Default.Check,"Confirmar selección",tint=if(selected.isNotEmpty())collageBlue else MaterialTheme.colorScheme.onSurface.copy(alpha=.3f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=28.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
            listOf("Fotos","Álbumes").forEachIndexed { i,label ->
                Column(Modifier.weight(1f).clickable { album=null;scope.launch{pages.animateScrollToPage(i)} }.padding(vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(label,color=if(pages.currentPage==i)collageBlue else MaterialTheme.colorScheme.onBackground,fontSize=16.sp)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(26.dp).height(3.dp).background(if(pages.currentPage==i)collageBlue else Color.Transparent,RoundedCornerShape(2.dp)))
                }
            }
        }
        if(album!=null) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton({album=null}){Icon(Icons.Default.ArrowBack,"Volver a álbumes")}
                Text(album!!.name,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            PhotoGrid(album!!.photos,cols,loader,selected=selectedUris,selecting=true,modifier=Modifier.weight(1f),onClick=::toggle)
        } else HorizontalPager(pages,modifier=Modifier.weight(1f)) { page ->
            if(page==0) PhotoGrid(source,cols,loader,selected=selectedUris,selecting=true,onClick=::toggle)
            else LazyVerticalGrid(GridCells.Fixed(3),modifier=Modifier.fillMaxSize(),contentPadding=PaddingValues(10.dp),
                horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                items(albums,key={it.path+"|"+it.name}) { entry ->
                    Column(Modifier.clickable{album=entry}) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),contentAlignment=Alignment.Center) {
                            entry.photos.firstOrNull()?.let{first ->
                                AsyncImage(model=GalleryImages.thumbnail(context,first),imageLoader=loader,contentDescription=entry.name,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
                            } ?: Icon(Icons.Default.PhotoLibrary,null)
                        }
                        Text(entry.name,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp,modifier=Modifier.padding(top=5.dp))
                        Text(entry.photos.size.toString(),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Stable private class CollageEditorState {
    var mode by mutableStateOf(CollageMode.DESIGN)
    var poster by mutableIntStateOf(0)
    var design by mutableIntStateOf(0)
    var film by mutableIntStateOf(0)
    var aspect by mutableIntStateOf(0)
    var margin by mutableIntStateOf(1)
    var active by mutableIntStateOf(-1)
    val template get()=when(mode){CollageMode.POSTER->poster;CollageMode.DESIGN->design;CollageMode.FILM->film}
    fun choose(index:Int) { when(mode){CollageMode.POSTER->poster=index;CollageMode.DESIGN->design=index;CollageMode.FILM->film=index} }
}

private fun stateResetForSelection(state:CollageEditorState,count:Int) {
    state.active=-1
    if(count==1)state.design=0
}

@Composable private fun CollageEditor(
    photos:List<CollagePhoto>,state:CollageEditorState,onChange:(List<CollagePhoto>)->Unit,
    onReplace:(Int)->Unit,onCancel:()->Unit,onSaved:()->Unit
) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val activity=context as? MainActivity
    val wasDark=MaterialTheme.colorScheme.background==Color.Black
    DisposableEffect(activity,wasDark) {
        activity?.updateViewerVisibility(true);activity?.applySystemBars(true)
        onDispose{activity?.updateViewerVisibility(false);activity?.applySystemBars(wasDark)}
    }
    val date=remember(photos.firstOrNull()?.item?.uri){photos.firstOrNull()?.item?.day ?: LocalDate.now()}
    val ratio=collageRatios[state.aspect].second
    val layout=remember(state.mode,state.template,photos.size,ratio,state.margin,date) {
        buildCollageLayout(state.mode,state.template,photos.size,ratio,state.margin,date)
    }
    val bitmaps=photos.mapIndexed { index,photo ->
        key(index,photo.item.uri,photo.item.modified) {
            var image by remember(photo.item.uri,photo.item.modified) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(photo.item.uri,photo.item.modified) {
                image=try{bitmap(context,photo.item.uri,960)}
                catch(e:CancellationException){throw e}
                catch(_:Exception){null}
            }
            image
        }
    }
    var saving by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val updatedPhotos by rememberUpdatedState(photos)
    val updatedLayout by rememberUpdatedState(layout)
    val updatedChange by rememberUpdatedState(onChange)
    fun update(index:Int,change:(CollagePhoto)->CollagePhoto) {
        val current=updatedPhotos
        if(index !in current.indices || saving)return
        updatedChange(current.mapIndexed{i,photo->if(i==index)change(photo) else photo})
    }
    fun save() {
        if(saving)return
        val snapshot=photos.toList()
        val spec=layout
        saving=true
        scope.launch {
            try {
                exportCollage(context,spec,snapshot)
                android.widget.Toast.makeText(context,"Collage guardado en Pictures/Galería",android.widget.Toast.LENGTH_LONG).show()
                onSaved()
            } catch(e:CancellationException){throw e}
            catch(_:Exception){notice="No se pudo guardar el collage. Comprueba que las fotos estén disponibles y que haya espacio libre."}
            finally {saving=false}
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted)save() else notice="Autoriza el acceso de almacenamiento para guardar el collage."
    }
    fun requestSave() {
        if(Build.VERSION.SDK_INT<=28 && ContextCompat.checkSelfPermission(context,Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else save()
    }
    BackHandler { if(!saving)onCancel() }
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick=onCancel,enabled=!saving){Text("Cancelar",color=Color.White,fontSize=15.sp)}
            TextButton(onClick=::requestSave,enabled=!saving && photos.isNotEmpty() && bitmaps.all{it!=null}) {
                Text("Guardar",color=if(!saving && bitmaps.all{it!=null})collageYellow else Color.Gray,fontSize=15.sp,fontWeight=FontWeight.Medium)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal=12.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
            val w=minOf(maxWidth,maxHeight*layout.ratio)
            val h=w/layout.ratio
            val widthPx=with(LocalDensity.current){w.toPx()}.coerceAtLeast(1f)
            Box(Modifier.size(w,h)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawIntoCanvas{drawCollagePreview(it.nativeCanvas,size.width,layout,photos,bitmaps)}
                }
                layout.cells.forEachIndexed { i,cell ->
                    key(i) {
                        val image=bitmaps.getOrNull(i)
                        val liveImage by rememberUpdatedState(image)
                        val liveWidth by rememberUpdatedState(widthPx)
                        val transform=rememberTransformableState { zoom,pan,_ ->
                            state.active=i
                            update(i){photo ->
                                val rect=updatedLayout.cells[i]
                                val next=photo.copy(zoom=(photo.zoom*zoom).coerceIn(1f,4f),
                                    panX=photo.panX+pan.x/(liveWidth*rect.width),
                                    panY=photo.panY+pan.y/(liveWidth*rect.height))
                                val b=liveImage
                                if(b!=null)clampCollagePan(next,rect,b.width,b.height) else next
                            }
                        }
                        Box(Modifier.offset(x=w*cell.left,y=w*cell.top).size(w*cell.width,w*cell.height)
                            .then(if(state.active==i)Modifier.border(2.dp,collageYellow) else Modifier)
                            .clickable(enabled=!saving){state.active=i}
                            .transformable(transform,enabled=!saving))
                    }
                }
            }
        }
        // Barra flotante independiente para no tapar ninguna parte del collage.
        Box(Modifier.fillMaxWidth().height(54.dp),contentAlignment=Alignment.Center) {
        if(state.active in photos.indices) {
            val i=state.active
            Row(Modifier.padding(vertical=6.dp).clip(RoundedCornerShape(22.dp)).background(collagePanel).padding(horizontal=6.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                TextButton(onClick={onReplace(i)},enabled=!saving){Text("Reemplazar",color=Color.White,fontSize=13.sp)}
                TextButton(onClick={update(i){it.copy(flipped=!it.flipped,panX=-it.panX)}},enabled=!saving){Text("Voltear",color=Color.White,fontSize=13.sp)}
                TextButton(onClick={update(i){it.copy(rotation=(it.rotation+90)%360,panX=0f,panY=0f)}},enabled=!saving){Text("Rotar",color=Color.White,fontSize=13.sp)}
            }
        }
        }
        val names=when(state.mode){CollageMode.POSTER->posterNames;CollageMode.DESIGN->if(photos.size==1)designNames.take(1) else designNames;CollageMode.FILM->filmNames}
        Row(Modifier.fillMaxWidth().background(Color(0xFF101012)).padding(horizontal=10.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            if(state.mode==CollageMode.DESIGN) {
                Column(Modifier.width(78.dp).padding(end=6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    CollageOption("Márgenes",when(state.margin){0->"Sin";1->"Fino";else->"Ancho"},!saving){state.margin=(state.margin+1)%3}
                    CollageOption("Relación de aspecto",collageRatios[state.aspect].first,!saving){state.aspect=(state.aspect+1)%collageRatios.size}
                }
            }
            key(state.mode) {
                LazyRow(modifier=Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(names,key={i,_->i}){index,label->
                        val sample=remember(state.mode,index,photos.size,ratio,state.margin,date){buildCollageLayout(state.mode,index,photos.size,ratio,state.margin,date)}
                        Column(Modifier.width(78.dp).clickable(enabled=!saving){state.choose(index)},horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(Modifier.size(78.dp,88.dp).clip(RoundedCornerShape(6.dp)).background(collagePanel)
                                .then(if(state.template==index)Modifier.border(2.dp,collageYellow,RoundedCornerShape(6.dp)) else Modifier).padding(5.dp),contentAlignment=Alignment.Center) {
                                val bw=minOf(68.dp,78.dp*sample.ratio)
                                Canvas(Modifier.size(bw,bw/sample.ratio)){
                                    drawIntoCanvas{drawCollagePreview(it.nativeCanvas,size.width,sample,photos,bitmaps)}
                                }
                            }
                            Text(label,color=if(state.template==index)collageYellow else Color.White,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=5.dp))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(56.dp).background(Color(0xFF101012)),verticalAlignment=Alignment.CenterVertically) {
            CollageMode.entries.forEach { mode ->
                Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled=!saving){state.mode=mode},contentAlignment=Alignment.Center) {
                    Text(mode.label,fontSize=14.sp,color=if(state.mode==mode)collageYellow else Color.White,fontWeight=if(state.mode==mode)FontWeight.Medium else FontWeight.Normal,textAlign=TextAlign.Center)
                }
            }
        }
        if(saving)LinearProgressIndicator(Modifier.fillMaxWidth(),color=collageYellow,trackColor=collagePanel)
    }
    if(notice.isNotEmpty())AlertDialog(onDismissRequest={notice=""},text={Text(notice)},confirmButton={TextButton({notice=""}){Text("Aceptar")}})
}
@Composable private fun CollageOption(label:String,value:String,enabled:Boolean,click:()->Unit) {
    Column(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(collagePanel).clickable(enabled=enabled,onClick=click),
        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        Text(value,color=collageYellow,fontSize=14.sp,fontWeight=FontWeight.Medium)
        Text(label,color=Color.White,fontSize=10.sp,textAlign=TextAlign.Center,lineHeight=11.sp)
    }
}
