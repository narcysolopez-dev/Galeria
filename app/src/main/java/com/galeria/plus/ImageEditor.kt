@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.galeria.plus

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.ColorMatrixColorFilter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

private val editYellow=Color(0xFFFFD600)
private val editGray=Color(0xFF262628)
private val editPalette=listOf(0xFFFFFFFF,0xFF000000,0xFFE93642,0xFFFF5135,0xFFFF8B34,0xFFFFB52D,0xFFFFD600,0xFFC6EB40,0xFF43BF66,0xFF61D9AB,0xFF38D7E5,0xFF79C7FF,0xFF3477E8,0xFF5554CC,0xFFA453D8,0xFFF288D2).map{it.toInt()}

@Composable internal fun ImageEditor(item:Medium,onClose:()->Unit,onSaved:()->Unit){
    val context=LocalContext.current
    val configuration=LocalConfiguration.current
    val screenRatio=configuration.screenWidthDp.toFloat()/configuration.screenHeightDp.coerceAtLeast(1)
    val scope=rememberCoroutineScope()
    var source by remember(item.uri){mutableStateOf<Bitmap?>(null)}
    var base by remember(item.uri){mutableStateOf<Bitmap?>(null)}
    var preview by remember(item.uri){mutableStateOf<Bitmap?>(null)}
    var history by remember(item.uri){mutableStateOf(emptyList<EditOp>())}
    var draft by remember(item.uri){mutableStateOf<EditOp?>(null)}
    var busy by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(true)}
    var error by remember{mutableStateOf<String?>(null)}
    var discard by remember{mutableStateOf(false)}
    var selectedLayer by remember{mutableIntStateOf(-1)}
    var nextId by remember{mutableIntStateOf(1)}
    var color by remember{mutableIntStateOf(-1)}
    var width by remember{mutableFloatStateOf(.045f)}
    var shape by remember{mutableIntStateOf(0)}
    var pattern by remember{mutableIntStateOf(0)}
    var activeStroke by remember{mutableStateOf<List<EditPoint>>(emptyList())}
    var textDialog by remember{mutableStateOf<EditLayer?>(null)}
    var recents by remember{mutableStateOf(emptyList<String>())}
    val showing=draft
    val toolScroll=rememberLazyListState()
    fun update(o:EditOp){draft=o}
    fun cancelTool(){draft=null;selectedLayer=-1;activeStroke=emptyList()}
    fun back(){if(busy)return;if(draft!=null)cancelTool() else if(history.isNotEmpty())discard=true else onClose()}
    fun applyTool(){draft?.let{history=history+it};cancelTool()}
    fun open(tool:EditTool){
        draft=editDefaults(tool);selectedLayer=-1;activeStroke=emptyList();color=-1;shape=0;pattern=0
        width=when(tool){EditTool.ERASE,EditTool.MOSAIC->.10f;else->.025f}
    }
    fun addLayer(value:String,style:Int,sticker:Boolean){
        val l=EditLayer(nextId++,value,style,sticker,color=color)
        draft=draft?.let{it.copy(layers=it.layers+l)};selectedLayer=l.id
        if(sticker)recents=(listOf(value)+recents).distinct().take(16)
    }
    fun changeLayer(f:(EditLayer)->EditLayer){draft=draft?.let{o->o.copy(layers=o.layers.map{if(it.id==selectedLayer)f(it) else it})}}
    LaunchedEffect(item.uri){
        try { val b=bitmap(context,item.uri,1000);source=b;base=b;preview=b }
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){error="No se pudo abrir la imagen"}
        finally{loading=false}
    }
    LaunchedEffect(source,history){
        val original=source?:return@LaunchedEffect
        try{base=if(history.isEmpty())original else withContext(Dispatchers.Default){renderImageEdits(original,history)}}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){error="No se pudo aplicar el cambio"}
    }
    LaunchedEffect(base,draft){
        val b=base?:return@LaunchedEffect
        val o=draft
        try{preview=if(o==null)b else withContext(Dispatchers.Default){renderImageEdits(b,listOf(o))}}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){error="No se pudo actualizar la vista previa"}
    }
    BackHandler{back()}
    MaterialTheme(colorScheme=darkColorScheme(primary=editYellow,onPrimary=Color.Black,background=Color.Black,surface=editGray,onSurface=Color.White)){
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()){
            if(showing==null) Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={back()},enabled=!busy){Text("Cancelar",color=Color.White,fontSize=15.sp)}
                IconButton(enabled=!busy && (history.isNotEmpty()||draft!=null),onClick={
                    if(draft!=null)draft=draft?.tool?.let(::editDefaults) else history=history.dropLast(1)
                    selectedLayer=-1
                }){EditorIcon(R.drawable.editor_undo,"Deshacer",Modifier.size(24.dp),tint=if(history.isNotEmpty())Color.White else Color.Gray)}
                Spacer(Modifier.weight(1f))
                TextButton(enabled=!busy&&source!=null,onClick={
                    val ops=history+listOfNotNull(draft);busy=true
                    scope.launch{
                        try{
                            withContext(Dispatchers.IO){
                                val maxSide=sqrt(Runtime.getRuntime().maxMemory()/36.0).toInt().coerceIn(1600,4096)
                                val original=bitmap(context,item.uri,maxSide)
                                try{
                                    val result=renderImageEdits(original,ops)
                                    try{saveMedia(context,"Galeria_editada_${System.currentTimeMillis()}.jpg","image/jpeg","Galería"){check(result.compress(Bitmap.CompressFormat.JPEG,96,it))}}
                                    finally{result.recycle()}
                                }finally{original.recycle()}
                            }
                            onSaved()
                        }catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(_:Exception){error="No se pudo guardar la imagen"}
                        finally{busy=false}
                    }
                }){Text("Guardar",color=if(busy)Color.Gray else editYellow,fontSize=15.sp,fontWeight=FontWeight.Normal)}
            } else Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                Spacer(Modifier.size(48.dp))
                Text(showing.tool.label,Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Normal,color=Color.White,textAlign=TextAlign.Center)
                IconButton(enabled=!busy,onClick={draft=editDefaults(showing.tool);selectedLayer=-1;activeStroke=emptyList()}){EditorIcon(R.drawable.editor_undo,"Restablecer herramienta",Modifier.size(22.dp),tint=Color(0xFFB5B5BB))}
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal=if(showing?.tool==EditTool.CROP)18.dp else 8.dp,vertical=8.dp),contentAlignment=Alignment.Center){
                val b=preview
                if(b!=null){
                    val ratio=b.width.toFloat()/b.height
                    val canvasW=minOf(maxWidth,maxHeight*ratio)
                    val canvasH=canvasW/ratio
                    val tool=showing?.tool
                    val brushTool=tool in listOf(EditTool.DRAW,EditTool.ERASE,EditTool.MOSAIC)
                    val layerTool=tool in listOf(EditTool.STICKER,EditTool.TEXT)
                    val latestDraft by rememberUpdatedState(draft)
                    val latestColor by rememberUpdatedState(color)
                    val latestWidth by rememberUpdatedState(width)
                    val latestShape by rememberUpdatedState(shape)
                    val latestPattern by rememberUpdatedState(pattern)
                    val latestSelected by rememberUpdatedState(selectedLayer)
                    val layer=showing?.layers?.firstOrNull{it.id==selectedLayer}
                    Box(Modifier.size(canvasW,canvasH).clip(RoundedCornerShape(1.dp))){
                        Image(b.asImageBitmap(),contentDescription="Vista previa de la imagen",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                        if(tool==EditTool.CROP) Canvas(Modifier.matchParentSize()){
                            drawRect(Color.White.copy(alpha=.65f),style=Stroke(1.dp.toPx()))
                            val k=16.dp.toPx().coerceAtMost(size.minDimension/4)
                            for((dx,dy) in listOf(-1f to -1f,1f to -1f,-1f to 1f,1f to 1f)){
                                val a=Offset(if(dx<0)2.dp.toPx() else size.width-2.dp.toPx(),if(dy<0)2.dp.toPx() else size.height-2.dp.toPx())
                                drawLine(Color.White,a,Offset(a.x-dx*k,a.y),strokeWidth=3.dp.toPx());drawLine(Color.White,a,Offset(a.x,a.y-dy*k),strokeWidth=3.dp.toPx())
                            }
                            for(i in 1..2){val x=size.width*i/3;val y=size.height*i/3;drawLine(Color.White.copy(alpha=.24f),Offset(x,0f),Offset(x,size.height),1.dp.toPx());drawLine(Color.White.copy(alpha=.24f),Offset(0f,y),Offset(size.width,y),1.dp.toPx())}
                        }
                        if(brushTool&&!busy){
                            Canvas(Modifier.fillMaxSize().pointerInput(tool){
                                fun point(o:Offset)=normalized(EditPoint(o.x/size.width,o.y/size.height))
                                fun finish(){
                                    val pts=activeStroke;activeStroke=emptyList()
                                    if(pts.isNotEmpty())draft=latestDraft?.let{it.copy(strokes=it.strokes+EditStroke(pts,latestColor,latestWidth,latestShape,latestPattern))}
                                }
                                detectDragGestures(onDragStart={activeStroke=listOf(point(it))},onDragEnd={finish()},onDragCancel={activeStroke=emptyList()}){change,_->
                                    change.consume();activeStroke=activeStroke+point(change.position)
                                }
                            }.pointerInput(tool){
                                detectTapGestures{pos->
                                    val q=normalized(EditPoint(pos.x/size.width,pos.y/size.height))
                                    draft=latestDraft?.let{it.copy(strokes=it.strokes+EditStroke(listOf(q),latestColor,latestWidth,latestShape,latestPattern))}
                                }
                            }){
                                val pts=activeStroke.map{Offset(it.x*size.width,it.y*size.height)}
                                val c=if(tool==EditTool.DRAW)Color(color) else editYellow.copy(alpha=.55f)
                                if(pts.isNotEmpty()){
                                    val sw=width*size.minDimension
                                    if(pts.size==1)drawCircle(c,sw/2,pts.first())
                                    else pts.zipWithNext().forEach{(a,z)->drawLine(c,a,z,sw,cap=androidx.compose.ui.graphics.StrokeCap.Round)}
                                }
                            }
                        }
                        if(layerTool&&!busy){
                            Box(Modifier.fillMaxSize().pointerInput(tool){
                                detectTapGestures(onTap={pos->
                                    val x=pos.x/size.width;val y=pos.y/size.height
                                    selectedLayer=latestDraft?.layers?.minByOrNull{hypot(it.x-x,it.y-y)}?.takeIf{hypot(it.x-x,it.y-y)<.35f}?.id?:-1
                                },onDoubleTap={
                                    latestDraft?.layers?.firstOrNull{it.id==latestSelected&&!it.sticker}?.let{l->textDialog=l}
                                })
                            }.pointerInput(tool){
                                detectTransformGestures{_,pan,zoom,rotation->
                                    val id=latestSelected
                                    draft=latestDraft?.let{o->o.copy(layers=o.layers.map{l->
                                        if(l.id==id)l.copy(x=(l.x+pan.x/size.width).coerceIn(0f,1f),y=(l.y+pan.y/size.height).coerceIn(0f,1f),scale=(l.scale*zoom).coerceIn(.25f,5f),angle=(l.angle+rotation)%360f) else l
                                    })}
                                }
                            })
                            if(layer!=null){
                                val d=(min(canvasW.value,canvasH.value)*.20f*layer.scale).coerceIn(minOf(32f,canvasW.value),canvasW.value)
                                val bw=if(layer.sticker)d else (d*1.8f).coerceAtMost(canvasW.value)
                                val x=(canvasW.value*layer.x-bw/2).coerceIn(0f,(canvasW.value-bw).coerceAtLeast(0f))
                                val y=(canvasH.value*layer.y-d/2).coerceIn(0f,(canvasH.value-d).coerceAtLeast(0f))
                                Box(Modifier.offset(x.dp,y.dp).size(bw.dp,d.dp).border(1.dp,editYellow)){
                                    Text("×",Modifier.align(Alignment.TopStart).background(editGray,CircleShape).clickable{draft=draft?.let{it.copy(layers=it.layers.filterNot{l->l.id==selectedLayer})};selectedLayer=-1}.padding(5.dp),color=editYellow)
                                    Text("↻",Modifier.align(Alignment.BottomEnd).background(editGray,CircleShape).clickable{changeLayer{it.copy(angle=(it.angle+15)%360)}}.padding(5.dp),color=editYellow)
                                    Text("+",Modifier.align(Alignment.TopEnd).background(editGray,CircleShape).clickable{
                                        val duplicate=layer.copy(id=nextId++,x=(layer.x+.05f).coerceAtMost(1f),y=(layer.y+.05f).coerceAtMost(1f))
                                        draft=draft?.let{it.copy(layers=it.layers+duplicate)};selectedLayer=duplicate.id
                                    }.padding(5.dp),color=editYellow)
                                }
                            }
                        }
                    }
                }
                if(loading||busy)CircularProgressIndicator(color=editYellow)
            }
            if(showing==null){
                EditorTools(toolScroll,!busy&&source!=null,::open)
            }else{
                val o=showing
                Column(Modifier.fillMaxWidth().background(Color(0xFF111113),RoundedCornerShape(topStart=20.dp,topEnd=20.dp)).padding(top=8.dp)){
                    Box(Modifier.align(Alignment.CenterHorizontally).width(28.dp).height(2.dp).background(Color(0xFF404046),RoundedCornerShape(2.dp)))
                    Column(Modifier.fillMaxWidth().heightIn(max=(configuration.screenHeightDp*.43f).dp).verticalScroll(rememberScrollState())){
                    key(o.tool){
                        when(o.tool){
                            EditTool.BEAUTY,EditTool.ADJUST->{
                                val names=if(o.tool==EditTool.BEAUTY)beautyNames else adjustNames
                                var control by remember{mutableStateOf(names.first())}
                                val low=if(o.tool==EditTool.BEAUTY||control in listOf("Nitidez","Viñeta","Grano"))0f else -1f
                                EditSlider(control,o.values[control]?:0f,low..1f){update(o.copy(values=o.values+(control to it)))}
                                EditorAdjustmentCards(names,names.indexOf(control)){control=names[it]}
                            }
                            EditTool.CROP->{
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                    IconButton({update(o.copy(mirror=!o.mirror))}){EditorIcon(R.drawable.editor_flip,"Voltear horizontalmente",Modifier.size(24.dp),tint=if(o.mirror)editYellow else Color.White)}
                                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                                        Text("${o.angle.roundToInt()}° ×",Modifier.clip(CircleShape).background(editGray).clickable{update(o.copy(angle=0f))}.padding(horizontal=12.dp,vertical=4.dp),color=editYellow,fontSize=13.sp)
                                        EditorThinSlider(o.angle,-45f..45f,ruler=true){update(o.copy(angle=it))}
                                    }
                                    IconButton({update(o.copy(turns=(o.turns+1)%4))}){EditorIcon(R.drawable.editor_rotate,"Rotar 90°",Modifier.size(24.dp))}
                                }
                                EditorRatioCards(editRatios,editRatios.indexOfFirst{it.second==o.ratio}.let{if(it<0 && o.ratio==screenRatio)2 else it}){update(o.copy(ratio=if(it==2)screenRatio else editRatios[it].second))}
                                if(o.ratio<0f){
                                    var manual by remember{mutableStateOf(false)}
                                    TextButton({manual=!manual},Modifier.align(Alignment.CenterHorizontally)){Text(if(manual)"Ocultar controles de encuadre" else "Ajustar encuadre",color=editYellow,fontSize=12.sp)}
                                    if(manual){Row{Column(Modifier.weight(1f)){EditSlider("Ancho",o.cropW,.1f..1f){update(o.copy(cropW=it))}};Column(Modifier.weight(1f)){EditSlider("Alto",o.cropH,.1f..1f){update(o.copy(cropH=it))}}}
                                    Row{Column(Modifier.weight(1f)){EditSlider("Posición X",o.cropX,0f..1f){update(o.copy(cropX=it))}};Column(Modifier.weight(1f)){EditSlider("Posición Y",o.cropY,0f..1f){update(o.copy(cropY=it))}}}}
                                }
                            }
                            EditTool.FILTER->{
                                var cat by remember{mutableStateOf("Popular")}
                                EditSlider("Intensidad",o.amount,0f..1f){update(o.copy(amount=it))}
                                EditorTabs(filterGroups.keys.toList(),filterGroups.keys.indexOf(cat)){cat=filterGroups.keys.elementAt(it)}
                                val names=filterGroups.getValue(cat)
                                EditThumbs(names,names.indexOf(filterNames.getOrElse(o.choice){"Ninguno"}),{i->update(o.copy(choice=filterNames.indexOf(names[i])))}){i->
                                    val b=base
                                    if(b!=null)Canvas(Modifier.fillMaxSize()){drawIntoCanvas{c->c.nativeCanvas.drawBitmap(b,android.graphics.Rect((b.width-min(b.width,b.height))/2,(b.height-min(b.width,b.height))/2,(b.width+min(b.width,b.height))/2,(b.height+min(b.width,b.height))/2),android.graphics.RectF(0f,0f,size.width,size.height),Paint(Paint.FILTER_BITMAP_FLAG).apply{colorFilter=ColorMatrixColorFilter(editorFilterMatrix(filterNames.indexOf(names[i]),o.amount))})}}
                                }
                            }
                            EditTool.SKY->{
                                EditSlider("Mezcla",o.amount,0f..1f){update(o.copy(amount=it))}
                                EditThumbs(skyNames,o.choice,{update(o.copy(choice=it))}){i->Canvas(Modifier.fillMaxSize()){for(y in 0..19)for(x in 0..11){drawRect(Color(skyColor(i,x/12f,y/20f)),Offset(x*size.width/12,y*size.height/20),androidx.compose.ui.geometry.Size(size.width/12+1,size.height/20+1))}}}
                            }
                            EditTool.ERASE,EditTool.MOSAIC,EditTool.DRAW->{
                                EditSlider("Tamaño del pincel",width,.008f.. .24f){width=it}
                                if(o.tool==EditTool.DRAW){
                                    EditColors(color){color=it}
                                    EditorDrawingCards(shape){shape=it}
                                }else if(o.tool==EditTool.MOSAIC){
                                    EditThumbs(mosaicNames,pattern,{pattern=it}){i->Canvas(Modifier.fillMaxSize()){for(y in 0..31)for(x in 0..31)drawRect(Color(patternColor(i,x*3,y*3,if((x/5+y/5)%2==0)0xFF999999.toInt() else 0xFF555555.toInt())),Offset(x*size.width/32,y*size.height/32),androidx.compose.ui.geometry.Size(size.width/32+1,size.height/32+1))}}
                                }
                                if(o.strokes.isNotEmpty())TextButton({update(o.copy(strokes=o.strokes.dropLast(1)))},Modifier.align(Alignment.CenterHorizontally)){Text("Deshacer último trazo",color=Color.White,fontSize=12.sp)}
                            }
                            EditTool.STICKER->{
                                var cat by remember{mutableStateOf("Pastel")}
                                EditorStickerTabs(cat){cat=it}
                                EditorStickerGrid(cat,recents,o.layers.firstOrNull{it.id==selectedLayer}?.value){addLayer(it,0,true)}
                                LayerControls(o.layers.firstOrNull{it.id==selectedLayer},false,{changeLayer{l->l.copy(scale=it)}},{changeLayer{l->l.copy(angle=it)}},{})
                            }
                            EditTool.TEXT->{
                                var tab by remember{mutableIntStateOf(0)}
                                EditorTabs(listOf("Anotaciones","Texto"),tab,center=true){tab=it}
                                val indices=if(tab==0)0..4 else 5..9
                                EditorTextCards(indices,o.layers.firstOrNull{it.id==selectedLayer}?.style?:-1){k->
                                    if(k==0)textDialog=EditLayer(nextId++,"Introducir texto",color=color) else addLayer(textTemplates[k],k,false)
                                }
                                EditColors(color){new->color=new;changeLayer{it.copy(color=new)}}
                                val l=o.layers.firstOrNull{it.id==selectedLayer}
                                LayerControls(l,true,{changeLayer{l->l.copy(scale=it)}},{changeLayer{l->l.copy(angle=it)}},{textDialog=l})
                            }
                            EditTool.FRAME->{
                                EditSlider("Grosor",o.amount,0f.. .25f){update(o.copy(amount=it))}
                                EditColors(o.color){update(o.copy(color=it))}
                                EditorRatioCards(frameRatios,frameRatios.indexOfFirst{it.second==o.ratio}){update(o.copy(ratio=frameRatios[it].second))}
                            }
                        }
                    }
                    }
                    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically){
                        IconButton({cancelTool()},enabled=!busy,modifier=Modifier.background(Color(0xFF29292D),CircleShape)){EditorIcon(R.drawable.editor_close,"Cancelar herramienta",Modifier.size(25.dp))}
                        Spacer(Modifier.weight(1f))
                        IconButton({applyTool()},enabled=!busy,modifier=Modifier.background(Color(0xFF302B15),CircleShape)){EditorIcon(R.drawable.editor_check,"Aplicar herramienta",Modifier.size(25.dp),editYellow)}
                    }
                }
            }
        }
        if(discard)AlertDialog(onDismissRequest={discard=false},title={Text("¿Descartar cambios?")},confirmButton={TextButton({discard=false;onClose()}){Text("Descartar")}},dismissButton={TextButton({discard=false}){Text("Seguir editando")}})
        textDialog?.let{l->
            var input by remember(l.id){mutableStateOf(if(l.value=="Introducir texto")"" else l.value)}
            AlertDialog(onDismissRequest={textDialog=null},title={Text("Introducir texto")},text={OutlinedTextField(input,{input=it.take(192)},label={Text("Texto")})},confirmButton={TextButton(enabled=input.isNotBlank(),onClick={
                val new=l.copy(value=input.trim());draft=draft?.let{o->o.copy(layers=if(o.layers.any{it.id==l.id})o.layers.map{if(it.id==l.id)new else it} else o.layers+new)};selectedLayer=l.id;textDialog=null
            }){Text("Aceptar")}},dismissButton={TextButton({textDialog=null}){Text("Cancelar")}})
        }
        error?.let{AlertDialog(onDismissRequest={error=null},text={Text(it)},confirmButton={TextButton({error=null}){Text("Aceptar")}})}
    }
}
@Composable private fun EditorThinSlider(value:Float,range:ClosedFloatingPointRange<Float>,ruler:Boolean=false,change:(Float)->Unit){
    Slider(value=value.coerceIn(range.start,range.endInclusive),onValueChange=change,modifier=Modifier.fillMaxWidth().height(38.dp),valueRange=range,
        colors=SliderDefaults.colors(thumbColor=editYellow,activeTrackColor=editYellow,inactiveTrackColor=Color(0xFF424246)),
        thumb={Box(Modifier.size(if(ruler)12.dp else 14.dp).background(editYellow,CircleShape))},
        track={state->Canvas(Modifier.fillMaxWidth().height(if(ruler)16.dp else 4.dp)){
            val fraction=((state.value-range.start)/(range.endInclusive-range.start)).coerceIn(0f,1f)
            if(ruler){for(i in 0..30){val x=size.width*i/30;val long=i%5==0;drawLine(if(i==15)editYellow else Color(0xFF8A8A90),Offset(x,if(long)0f else size.height*.32f),Offset(x,size.height),if(i==15)2.dp.toPx() else 1.dp.toPx())}}
            else {drawRoundRect(Color(0xFF424246),cornerRadius=androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()));drawRoundRect(editYellow,size=androidx.compose.ui.geometry.Size(size.width*fraction,size.height),cornerRadius=androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))}
        }})
}
@Composable private fun EditSlider(label:String,value:Float,range:ClosedFloatingPointRange<Float>,change:(Float)->Unit){
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(label,color=Color.White,fontSize=12.sp);Text(if(label=="Rotación")"${value.roundToInt()}°" else if(label=="Escala")"×${(value*100).roundToInt()/100f}" else "${(value*100).roundToInt()}%",color=editYellow,fontSize=12.sp)}
        EditorThinSlider(value,range,change=change)
    }
}
@Composable private fun EditThumbs(names:List<String>,selected:Int,choose:(Int)->Unit,art:@Composable (Int)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=10.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        names.forEachIndexed{i,name->Column(Modifier.width(76.dp).clip(RoundedCornerShape(10.dp)).clickable(role=Role.Button){choose(i)},horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(76.dp,69.dp).clip(RoundedCornerShape(10.dp)).background(editGray).border(1.5.dp,if(i==selected)editYellow else Color(0xFF38383C),RoundedCornerShape(10.dp))){art(i)}
            Text(name,Modifier.heightIn(min=28.dp).padding(top=4.dp),color=if(i==selected)editYellow else Color(0xFFD9D9DF),fontSize=11.sp,lineHeight=13.sp,textAlign=TextAlign.Center,maxLines=2,fontWeight=FontWeight.Normal)
        }}
    }
}
@Composable private fun EditColors(current:Int,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        editPalette.forEach{c->Box(Modifier.size(32.dp).clip(CircleShape).border(if(current==c)2.dp else 1.dp,if(current==c)editYellow else Color(0xFF424246),CircleShape).clickable{choose(c)}.padding(3.dp).background(Color(c),CircleShape))}
    }
}
@Composable private fun LayerControls(layer:EditLayer?,text:Boolean,scale:(Float)->Unit,rotate:(Float)->Unit,edit:()->Unit){
    if(layer!=null){
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){EditSlider("Escala",layer.scale,.25f..5f,scale)}
            Column(Modifier.weight(1f)){EditSlider("Rotación",layer.angle.coerceIn(-360f,360f),-360f..360f,rotate)}
            if(text)TextButton(edit){Text("Editar",color=editYellow)}
        }
    }
}
