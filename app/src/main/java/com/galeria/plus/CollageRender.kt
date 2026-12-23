package com.galeria.plus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.max
import kotlin.math.min

@Immutable internal data class CollagePhoto(
    val item:Medium,val zoom:Float=1f,val panX:Float=0f,val panY:Float=0f,
    val rotation:Int=0,val flipped:Boolean=false
)
internal enum class CollageMode(val label:String) { POSTER("Póster"), DESIGN("Diseño"), FILM("Rollo de película") }
@Immutable internal data class CollageCell(val left:Float,val top:Float,val right:Float,val bottom:Float) {
    val width get()=right-left
    val height get()=bottom-top
    val cx get()=(left+right)/2
    val cy get()=(top+bottom)/2
    fun inset(x:Float,y:Float=x)=CollageCell(left+x,top+y,right-x,bottom-y)
}
@Immutable internal data class CollageLayout(
    val ratio:Float,val cells:List<CollageCell>,val background:Int,
    val title:String="",val subtitle:String="",val film:Boolean=false
) { val height get()=1f/ratio }

internal val collageRatios=listOf("1:1" to 1f,"3:4" to .75f,"4:3" to 4f/3f,"9:16" to 9f/16f,"16:9" to 16f/9f)
internal val posterNames=listOf("Clásico","METRÓPOLI","Fecha","VERANO","SUEÑOS","NAM")
internal val designNames=listOf("Cuadrícula","Filas","Columnas","Principal arriba","Principal izquierda")
internal val filmNames=listOf("Blanco","Cielo","Rosa","Ámbar","Azul","Crema")
private val filmColors=listOf(0xFFFFFFFF,0xFFDCECF4,0xFFF6DBE5,0xFFFFD39B,0xFFC7D6FC,0xFFFFF2D9).map{it.toInt()}

private fun rowCells(counts:List<Int>,rect:CollageCell):List<CollageCell> =
    counts.flatMapIndexed { row,n ->
        (0 until n).map { col ->
            CollageCell(rect.left+rect.width*col/n,rect.top+rect.height*row/counts.size,
                rect.left+rect.width*(col+1)/n,rect.top+rect.height*(row+1)/counts.size)
        }
    }
private fun columnCells(counts:List<Int>,rect:CollageCell):List<CollageCell> =
    counts.flatMapIndexed { col,n ->
        (0 until n).map { row ->
            CollageCell(rect.left+rect.width*col/counts.size,rect.top+rect.height*row/n,
                rect.left+rect.width*(col+1)/counts.size,rect.top+rect.height*(row+1)/n)
        }
    }
private fun balanced(n:Int)=when(n) {
    1->listOf(1);2->listOf(2);3->listOf(1,2);4->listOf(2,2);5->listOf(2,3);else->listOf(3,3)
}
internal fun buildCollageLayout(mode:CollageMode,template:Int,count:Int,ratio:Float,margin:Int,date:LocalDate):CollageLayout {
    val n=count.coerceIn(1,6)
    if(mode==CollageMode.FILM) {
        val h=n*.76f+.12f
        val rect=CollageCell(.065f,.06f,.935f,h-.06f)
        val cells=rowCells(List(n){1},rect).map{it.inset(.008f,.009f)}
        return CollageLayout(1f/h,cells,filmColors[template.coerceIn(filmColors.indices)],film=true)
    }
    if(mode==CollageMode.POSTER) {
        val index=template.coerceIn(posterNames.indices)
        val h=1.25f
        val foot=if(index==0).035f else .23f
        val rect=CollageCell(.045f,.045f,.955f,h-foot)
        val rows=if(index==1 || index==5) balanced(n).reversed() else balanced(n)
        val title=when(index){0->"";2->"";else->posterNames[index]}
        val subtitle=if(index==0)"" else date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
        return CollageLayout(1f/h,rowCells(rows,rect).map{it.inset(.006f)},0xFFFFFFFF.toInt(),title,subtitle)
    }
    val h=1f/ratio
    val gap=when(margin){0->0f;1->.014f;else->.032f}*min(1f,h)
    val r=CollageCell(gap/2,gap/2,1f-gap/2,h-gap/2)
    val cells=when(template) {
        1->rowCells(List(n){1},r)
        2->columnCells(List(n){1},r)
        3->if(n<=1)listOf(r) else {
            val y=r.top+r.height*.56f
            listOf(CollageCell(r.left,r.top,r.right,y))+rowCells(balanced(n-1),CollageCell(r.left,y,r.right,r.bottom))
        }
        4->if(n<=1)listOf(r) else {
            val x=r.left+r.width*.56f
            listOf(CollageCell(r.left,r.top,x,r.bottom))+columnCells(balanced(n-1),CollageCell(x,r.top,r.right,r.bottom))
        }
        else->rowCells(balanced(n),r)
    }
    return CollageLayout(ratio,cells.map{it.inset(gap/2)},0xFFFFFFFF.toInt())
}

private fun paint(color:Int)=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{this.color=color}
private fun fill(canvas:AndroidCanvas,c:CollageCell,color:Int) {
    canvas.drawRect(c.left,c.top,c.right,c.bottom,paint(color))
}
internal fun drawCollageBackground(canvas:AndroidCanvas,layout:CollageLayout) {
    fill(canvas,CollageCell(0f,0f,1f,layout.height),layout.background)
    if(layout.film) {
        val p=paint(0x44757575)
        for(c in layout.cells) for(y in listOf(c.top+.10f,c.cy,c.bottom-.10f)) {
            canvas.drawRoundRect(.016f,y-.015f,.043f,y+.015f,.005f,.005f,p)
            canvas.drawRoundRect(.957f,y-.015f,.984f,y+.015f,.005f,.005f,p)
        }
    }
    if(layout.title.isNotBlank()) {
        val p=paint(0xFF202020.toInt()).apply {
            textAlign=Paint.Align.CENTER;textSize=.066f;typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);isSubpixelText=true
        }
        canvas.drawText(layout.title,.5f,layout.height-.115f,p)
    }
    if(layout.subtitle.isNotEmpty()) {
        val p=paint(0xFF666666.toInt()).apply{textAlign=Paint.Align.CENTER;textSize=.037f;typeface=Typeface.create("sans-serif",Typeface.NORMAL)}
        canvas.drawText(layout.subtitle,.5f,layout.height-(if(layout.title.isEmpty()).106f else .052f),p)
    }
}

private fun photoScale(cell:CollageCell,w:Int,h:Int,photo:CollagePhoto):Float {
    val swap=photo.rotation%180!=0
    return max(cell.width/(if(swap)h else w),cell.height/(if(swap)w else h))*photo.zoom
}
internal fun clampCollagePan(photo:CollagePhoto,cell:CollageCell,w:Int,h:Int):CollagePhoto {
    if(w<=0||h<=0)return photo.copy(panX=0f,panY=0f)
    val scale=photoScale(cell,w,h,photo)
    val swap=photo.rotation%180!=0
    val mx=((if(swap)h else w)*scale-cell.width).coerceAtLeast(0f)/(2*cell.width)
    val my=((if(swap)w else h)*scale-cell.height).coerceAtLeast(0f)/(2*cell.height)
    return photo.copy(panX=photo.panX.coerceIn(-mx,mx),panY=photo.panY.coerceIn(-my,my))
}
internal fun drawCollagePhoto(canvas:AndroidCanvas,cell:CollageCell,photo:CollagePhoto,bitmap:Bitmap?,index:Int) {
    if(bitmap==null) {
        val colors=listOf(0xFFB8C4CA,0xFFD1BDAE,0xFFA7B9AE,0xFFD1C7D7,0xFFE4D5BE,0xFF9CA7BE)
        fill(canvas,cell,colors[index%colors.size].toInt())
        return
    }
    val clamped=clampCollagePan(photo,cell,bitmap.width,bitmap.height)
    val scale=photoScale(cell,bitmap.width,bitmap.height,clamped)
    canvas.save()
    canvas.clipRect(cell.left,cell.top,cell.right,cell.bottom)
    canvas.translate(cell.cx+clamped.panX*cell.width,cell.cy+clamped.panY*cell.height)
    canvas.scale(if(clamped.flipped)-scale else scale,scale)
    canvas.rotate(clamped.rotation.toFloat())
    val w=bitmap.width/2f;val h=bitmap.height/2f
    canvas.drawBitmap(bitmap,null,RectF(-w,-h,w,h),paint(0xFFFFFFFF.toInt()))
    canvas.restore()
}
internal fun drawCollagePreview(canvas:AndroidCanvas,width:Float,layout:CollageLayout,photos:List<CollagePhoto>,bitmaps:List<Bitmap?>) {
    canvas.save()
    canvas.scale(width,width)
    drawCollageBackground(canvas,layout)
    layout.cells.forEachIndexed { index,cell -> drawCollagePhoto(canvas,cell,photos[index],bitmaps.getOrNull(index),index) }
    canvas.restore()
}
internal suspend fun exportCollage(context:Context,layout:CollageLayout,photos:List<CollagePhoto>) = withContext(Dispatchers.IO) {
    require(photos.size in 1..6 && photos.size==layout.cells.size && photos.none{it.item.video})
    val width=min(2160f,3840f/layout.height).roundToInt().coerceAtLeast(1)
    val height=(width*layout.height).roundToInt().coerceAtLeast(1)
    val output=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    try {
        val canvas=AndroidCanvas(output)
        canvas.drawColor(layout.background)
        canvas.scale(width.toFloat(),width.toFloat())
        drawCollageBackground(canvas,layout)
        for((index,photo) in photos.withIndex()) {
            ensureActive()
            val source=bitmap(context,photo.item.uri,2400)
            try { drawCollagePhoto(canvas,layout.cells[index],photo,source,index) }
            finally { source.recycle() }
        }
        ensureActive()
        saveMedia(context,"Collage_${System.currentTimeMillis()}.jpg","image/jpeg","Galería") { out ->
            check(output.compress(Bitmap.CompressFormat.JPEG,96,out)){"No se pudo codificar el collage"}
        }
    } finally { output.recycle() }
}
