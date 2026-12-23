package com.galeria.plus

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val active = Color(0xFFFFD600)
private val tile = Color(0xFF212124)
private val idle = Color(0xFFD9D9DF)
private val edge = Color(0xFF3A3A40)
@DrawableRes internal fun editIcon(tool:EditTool):Int=when(tool){
    EditTool.BEAUTY->R.drawable.editor_beauty;EditTool.CROP->R.drawable.editor_crop
    EditTool.FILTER->R.drawable.editor_filter;EditTool.ADJUST->R.drawable.editor_adjust
    EditTool.SKY->R.drawable.editor_sky;EditTool.ERASE->R.drawable.editor_erase
    EditTool.STICKER->R.drawable.editor_sticker;EditTool.DRAW->R.drawable.editor_draw
    EditTool.TEXT->R.drawable.editor_text;EditTool.FRAME->R.drawable.editor_frame
    EditTool.MOSAIC->R.drawable.editor_mosaic
}
@Composable internal fun EditorIcon(@DrawableRes id:Int,label:String?,modifier:Modifier=Modifier,tint:Color=Color.White){
    Icon(painterResource(id),label,modifier,tint=tint)
}
// Keep these toolbar-only assets separate from icons in tool-specific panels.
@DrawableRes private fun toolbarIcon(tool:EditTool):Int=when(tool){
    EditTool.BEAUTY->R.drawable.toolbar_beauty;EditTool.CROP->R.drawable.toolbar_crop
    EditTool.FILTER->R.drawable.toolbar_filter;EditTool.ADJUST->R.drawable.toolbar_adjust
    EditTool.SKY->R.drawable.toolbar_sky;EditTool.ERASE->R.drawable.toolbar_erase
    EditTool.STICKER->R.drawable.toolbar_sticker;EditTool.DRAW->R.drawable.toolbar_draw
    EditTool.TEXT->R.drawable.toolbar_text;EditTool.FRAME->R.drawable.toolbar_frame
    EditTool.MOSAIC->R.drawable.toolbar_mosaic
}
@Composable internal fun EditorTools(scroll:LazyListState,enabled:Boolean,open:(EditTool)->Unit){
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val itemWidth=((maxWidth-40.dp)/5).coerceIn(66.dp,100.dp)
        LazyRow(
            modifier=Modifier.fillMaxWidth().background(Color.Black),
            state=scroll,
            contentPadding=PaddingValues(horizontal=12.dp,vertical=16.dp),
            horizontalArrangement=Arrangement.spacedBy(4.dp)
        ){
            items(EditTool.entries,key={it.name}){tool->
                Column(
                    Modifier.width(itemWidth).clickable(enabled=enabled,role=Role.Button){open(tool)}.padding(vertical=6.dp),
                    horizontalAlignment=Alignment.CenterHorizontally
                ){
                    Box(Modifier.size(56.dp).background(Color(0xFF222224),CircleShape),contentAlignment=Alignment.Center){
                        EditorIcon(toolbarIcon(tool),null,Modifier.size(24.dp),tint=if(enabled)Color.White else Color.Gray)
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        tool.label,Modifier.fillMaxWidth().heightIn(min=25.dp).padding(horizontal=1.dp),
                        fontSize=11.5.sp,lineHeight=14.sp,fontWeight=FontWeight.Normal,textAlign=TextAlign.Center,
                        color=if(enabled)Color(0xFFC8C8CC) else Color.Gray,maxLines=1,overflow=TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
@Composable internal fun EditorTabs(names:List<String>,selected:Int,center:Boolean=false,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=4.dp),horizontalArrangement=if(center)Arrangement.Center else Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically){
        names.forEachIndexed{i,n->
            Column(Modifier.height(42.dp).selectable(selected==i,role=Role.Tab,onClick={choose(i)}).padding(horizontal=9.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Text(n,fontSize=13.sp,fontWeight=FontWeight.Normal,color=if(i==selected)active else idle)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if(i==selected)active else Color.Transparent,RoundedCornerShape(1.dp)))
            }
        }
    }
}
@Composable internal fun EditorCard(activeItem:Boolean,onClick:()->Unit,modifier:Modifier=Modifier,content:@Composable BoxScope.()->Unit){
    val shape=RoundedCornerShape(12.dp)
    Box(modifier.clip(shape).background(if(activeItem)Color(0xFF302B15)else tile).border(if(activeItem)1.5.dp else 1.dp,if(activeItem)active else edge,shape).selectable(activeItem,role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center,content=content)
}
@Composable internal fun EditorRatioCards(ratios:List<Pair<String,Float>>,selected:Int,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        ratios.forEachIndexed{i,(label,r)->
            EditorCard(i==selected,{choose(i)},Modifier.size(76.dp,76.dp)){
                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    val tint=if(i==selected)active else idle
                    Canvas(Modifier.size(26.dp)){
                        val ratio=if(r<=0f)1.2f else r
                        val w=if(ratio>=1f)size.width*.78f else size.width*.78f*ratio
                        val h=if(ratio>=1f)size.height*.78f/ratio else size.height*.78f
                        val x=(size.width-w)/2;val y=(size.height-h)/2
                        if(r<0){val k=w*.30f;for((dx,dy) in listOf(-1f to -1f,1f to -1f,-1f to 1f,1f to 1f)){
                            val a=Offset(size.width/2+dx*w/2,size.height/2+dy*h/2)
                            drawLine(tint,a,Offset(a.x-dx*k,a.y),strokeWidth=1.7.dp.toPx())
                            drawLine(tint,a,Offset(a.x,a.y-dy*k),strokeWidth=1.7.dp.toPx())
                        }}else{
                            drawRect(tint,Offset(x,y),Size(w,h),style=Stroke(1.7.dp.toPx()))
                            if(r==0f)drawRect(tint,Offset(x+w*.14f,y+h*.14f),Size(w*.72f,h*.72f),style=Stroke(1.dp.toPx()))
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(label,Modifier.padding(horizontal=3.dp),color=tint,fontSize=11.sp,lineHeight=12.sp,textAlign=TextAlign.Center,maxLines=2)
                }
            }
        }
    }
}
@Composable internal fun EditorDrawingCards(selected:Int,choose:(Int)->Unit){
    val icons=listOf(R.drawable.editor_free,R.drawable.editor_line,R.drawable.editor_rectangle,R.drawable.editor_ellipse,R.drawable.editor_arrow)
    val names=listOf("Pincel","Línea","Rectángulo","Círculo","Flecha")
    Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        names.forEachIndexed{i,name->
            EditorCard(i==selected,{choose(i)},Modifier.weight(1f).height(62.dp)){
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    EditorIcon(icons[i],null,Modifier.size(24.dp),if(i==selected)active else idle)
                    Spacer(Modifier.height(4.dp));Text(name,fontSize=10.sp,color=if(i==selected)active else idle,maxLines=1)
                }
            }
        }
    }
}
@Composable internal fun EditorAdjustmentCards(names:List<String>,selected:Int,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        names.forEachIndexed{i,name->
            val icon=when(name){
                "Suavizado de piel"->R.drawable.editor_beauty
                "Brillo","Iluminar","Luces"->R.drawable.editor_sun
                "Exposición"->R.drawable.editor_exposure
                "Contraste","Contraste facial","Sombras","Viñeta"->R.drawable.editor_contrast
                "Saturación","Matiz"->R.drawable.editor_drop
                "Nitidez"->R.drawable.editor_sharp
                "Calidez"->R.drawable.editor_temperature
                "Grano"->R.drawable.editor_grain
                else->R.drawable.editor_adjust
            }
            EditorCard(i==selected,{choose(i)},Modifier.size(78.dp,70.dp)){
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    EditorIcon(icon,null,Modifier.size(24.dp),if(i==selected)active else idle)
                    Spacer(Modifier.height(5.dp))
                    Text(name,Modifier.padding(horizontal=3.dp),fontSize=10.5.sp,lineHeight=12.sp,textAlign=TextAlign.Center,maxLines=2,color=if(i==selected)active else idle)
                }
            }
        }
    }
}
@Composable internal fun EditorStickerGrid(category:String,recents:List<String>,selected:String?,choose:(String)->Unit){
    val names=if(category=="◷")recents else stickerGroups.getValue(category)
    if(names.isEmpty())Box(Modifier.fillMaxWidth().height(118.dp),contentAlignment=Alignment.Center){Text("Las calcomanías usadas aparecerán aquí",color=idle,fontSize=12.sp)}
    else Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        names.chunked(5).forEach{line->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                line.forEach{name->
                    EditorCard(name==selected,{choose(name)},Modifier.weight(1f).height(68.dp)){
                        Canvas(Modifier.size(48.dp)){drawIntoCanvas{val c=it.nativeCanvas;c.save();c.translate(size.width/2,size.height/2);c.scale(size.minDimension/110,size.minDimension/110);stickerArtwork(c,name);c.restore()}}
                    }
                }
                repeat(5-line.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}
@Composable internal fun EditorStickerTabs(selected:String,choose:(String)->Unit){
    val keys=stickerGroups.keys.toList()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        keys.forEach{key->
            EditorCard(key==selected,{choose(key)},Modifier.size(66.dp,53.dp)){
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    if(key=="◷")EditorIcon(R.drawable.editor_clock,null,Modifier.size(22.dp),if(key==selected)active else idle)
                    else Canvas(Modifier.size(26.dp)){drawIntoCanvas{val c=it.nativeCanvas;c.save();c.translate(size.width/2,size.height/2);c.scale(size.minDimension/110,size.minDimension/110);stickerArtwork(c,stickerGroups.getValue(key).first());c.restore()}}
                    Text(if(key=="◷")"Recientes" else key,fontSize=9.sp,color=if(key==selected)active else idle)
                }
            }
        }
    }
}
@Composable internal fun EditorTextCards(indices:IntRange,selected:Int,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        indices.forEach{i->
            EditorCard(i==selected,{choose(i)},Modifier.size(92.dp,70.dp)){
                if(i==0)EditorIcon(R.drawable.editor_text,"Texto simple",Modifier.size(27.dp),if(i==selected)active else idle)
                else if(i<5)Box(Modifier.background(Color(0xFFD9D9DF),RoundedCornerShape(if(i==1)18.dp else 5.dp)).padding(horizontal=11.dp,vertical=8.dp)){Text(textTemplates[i],fontSize=12.sp,color=Color.Black,fontWeight=FontWeight.Medium)}
                else Text(textTemplates[i],Modifier.padding(6.dp),color=if(i==selected)active else idle,fontSize=11.sp,lineHeight=13.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
            }
        }
    }
}
