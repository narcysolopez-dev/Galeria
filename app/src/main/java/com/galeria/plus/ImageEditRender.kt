package com.galeria.plus

import android.graphics.*
import kotlin.math.*
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

private fun rgb(r:Float,g:Float,b:Float)=Color.rgb(r.roundToInt().coerceIn(0,255),g.roundToInt().coerceIn(0,255),b.roundToInt().coerceIn(0,255))
private fun mix(a:Int,b:Int,t:Float):Int {
    val q=t.coerceIn(0f,1f)
    return rgb(Color.red(a)*(1-q)+Color.red(b)*q,Color.green(a)*(1-q)+Color.green(b)*q,Color.blue(a)*(1-q)+Color.blue(b)*q)
}
private fun hash(x:Int,y:Int):Float {
    val n=(x*73856093 xor y*19349663)*1274126177
    return (n ushr 16 and 65535)/65535f
}
private fun p(c:Int=Color.WHITE)=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{color=c;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
private fun fresh(b:Bitmap)=b.copy(Bitmap.Config.ARGB_8888,true)
internal fun editorFilterMatrix(index:Int,intensity:Float):ColorMatrix {
    val n=filterNames.getOrElse(index){"Ninguno"}
    val (sat,contrast,red,green,blue)=when(n){
        "Ninguno"-> listOf(1f,1f,0f,0f,0f)
        "Resplandor","Sol"->listOf(1.18f,1.08f,12f,7f,-6f)
        "Blues","Océano","Brisa"->listOf(.87f,1.06f,-9f,2f,19f)
        "Agave","Menta","Verde"->listOf(.85f,1.04f,-8f,13f,4f)
        "Polvo","Mate","Retro"->listOf(.65f,.82f,18f,11f,7f)
        "Perla","Suave"->listOf(.85f,.9f,14f,12f,13f)
        "Armada","Luna"->listOf(.66f,1.24f,-15f,-12f,8f)
        "Mono"->listOf(0f,1f,0f,0f,0f)
        "Noir"->listOf(0f,1.4f,-8f,-8f,-8f)
        "Plata"->listOf(0f,.84f,12f,12f,12f)
        "Sepia","Vintage","Arena"->listOf(.34f,.95f,25f,9f,-24f)
        "Rosado"->listOf(.92f,.94f,19f,2f,10f)
        "Miel","Cálido","Delicia"->listOf(1.24f,1.09f,17f,4f,-12f)
        "Cine"->listOf(.75f,1.18f,7f,1f,-9f)
        "Neón"->listOf(1.4f,1.22f,1f,-5f,15f)
        else->listOf(1.5f,1.08f,3f,2f,0f)
    }
    val t=intensity.coerceIn(0f,1f);val c=1+(contrast-1)*t;val bias=128*(1-c)
    return ColorMatrix().apply{
        setSaturation(1+(sat-1)*t)
        postConcat(ColorMatrix(floatArrayOf(c,0f,0f,0f,bias+red*t,0f,c,0f,0f,bias+green*t,0f,0f,c,0f,bias+blue*t,0f,0f,0f,1f,0f)))
    }
}
private fun filtered(b:Bitmap,op:EditOp):Bitmap=Bitmap.createBitmap(b.width,b.height,Bitmap.Config.ARGB_8888).also{
    Canvas(it).drawBitmap(b,0f,0f,p().apply{colorFilter=ColorMatrixColorFilter(editorFilterMatrix(op.choice,op.amount))})
}
private fun cropped(b:Bitmap,o:EditOp):Bitmap {
    val turn=((o.turns%4)+4)%4
    val rotated=if(turn!=0||o.mirror)Bitmap.createBitmap(b,0,0,b.width,b.height,Matrix().apply{if(o.mirror)postScale(-1f,1f);postRotate(turn*90f)},true) else b
    val w=rotated.width;val h=rotated.height
    val (cw,ch)=cropDimensions(w,h,o.ratio,o.cropW,o.cropH)
    val result=Bitmap.createBitmap(cw,ch,Bitmap.Config.ARGB_8888)
    val angle=o.angle.coerceIn(-45f,45f);val rad=angle*PI/180
    val ca=abs(cos(rad)).toFloat();val sa=abs(sin(rad)).toFloat()
    val z=max((cw*ca+ch*sa)/w,(cw*sa+ch*ca)/h).coerceAtLeast(1f)
    val dx=(o.cropX-.5f)*(w-cw)*(if(angle==0f)1f else 0f)
    val dy=(o.cropY-.5f)*(h-ch)*(if(angle==0f)1f else 0f)
    val c=Canvas(result);c.translate(cw/2f,ch/2f);c.rotate(angle);c.scale(z,z)
    c.drawBitmap(rotated,-w/2f-dx,-h/2f-dy,p())
    if(rotated!==b)rotated.recycle()
    return result
}
private fun pixelEdit(b:Bitmap,o:EditOp):Bitmap{
    val w=b.width;val h=b.height;val src=IntArray(w*h);b.getPixels(src,0,w,0,0,w,h)
    val out=IntArray(src.size)
    fun v(n:String)=o.values[n]?:0f
    val beauty=o.tool==EditTool.BEAUTY
    val exposure=2f.pow(v("Exposición"))
    val brightness=v("Brillo")*55+v("Iluminar")*35
    val contrast=1+v("Contraste")*.75f+v("Contraste facial")*.35f
    val saturation=1+v("Saturación")
    val warmth=v("Calidez")*30
    val smooth=v("Suavizado de piel").coerceIn(0f,1f)
    val sharp=v("Nitidez").coerceIn(0f,1f)
    val step=(min(w,h)/320).coerceAtLeast(1)
    fun sample(x:Int,y:Int)=src[y.coerceIn(0,h-1)*w+x.coerceIn(0,w-1)]
    for(y in 0 until h)for(x in 0 until w){
        val i=y*w+x;val c=src[i]
        var r=Color.red(c).toFloat();var g=Color.green(c).toFloat();var bl=Color.blue(c).toFloat()
        // Bilateral de 3x3: conserva bordes y limita el suavizado a tonos compatibles con piel.
        val skin=r>g*1.03f&&g>bl*.77f&&r-bl>12&&r>65
        if((beauty&&skin&&smooth>0f)||sharp>0f){
            var sr=0f;var sg=0f;var sb=0f;var sum=0f
            for(dy in -1..1)for(dx in -1..1){
                val n=sample(x+dx*step,y+dy*step);val nr=Color.red(n);val ng=Color.green(n);val nb=Color.blue(n)
                val diff=(abs(nr-r)+abs(ng-g)+abs(nb-bl))/3
                val k=if(beauty)1f/(1f+diff*diff/300f) else 1f
                sr+=nr*k;sg+=ng*k;sb+=nb*k;sum+=k
            }
            val k=if(beauty)smooth*.9f else -sharp*.85f
            r+=(sr/sum-r)*k;g+=(sg/sum-g)*k;bl+=(sb/sum-bl)*k
        }
        val lum=.299f*r+.587f*g+.114f*bl
        val local=if(!beauty||skin)1f else 0f
        val highlights=v("Luces")*60*(lum/255f).pow(2)
        val shadows=v("Sombras")*65*(1-lum/255f).pow(2)
        val vi=v("Viñeta").coerceAtLeast(0f)*((x.toFloat()/w-.5f).pow(2)+(y.toFloat()/h-.5f).pow(2))*180
        val noise=(hash(x,y)-.5f)*v("Grano").coerceAtLeast(0f)*75
        fun channel(q:Float)=q+(((((lum+(q-lum)*saturation)*exposure-128)*contrast+128)+brightness+highlights+shadows-vi+noise)-q)*local
        out[i]=rgb(channel(r)+warmth*local,channel(g)+v("Matiz")*28*local,channel(bl)-warmth*local)
    }
    return Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
}
private val skyPalette=listOf(
    0xFF394B93 to 0xFFFFA45F,0xFF707D8D to 0xFFDCE3E8,0xFF1C78D9 to 0xFFB9E8FF,
    0xFF080F36 to 0xFF334B76,0xFF16274C to 0xFF52D8AC,0xFF8B81C8 to 0xFFFFC7D3)
internal fun skyColor(choice:Int,x:Float,y:Float):Int {
    val (a,b)=skyPalette[choice.coerceIn(0,skyPalette.lastIndex)]
    var col=mix(a.toInt(),b.toInt(),y.coerceIn(0f,1f))
    val cloud=(sin(x*19+y*23)+sin(x*37-y*14)+sin(x*7+y*41))/3
    if(choice!=3)col=mix(col,if(choice==5)0xFFFFE2E9.toInt() else Color.WHITE,((cloud-.13f)*.52f).coerceIn(0f,.4f))
    if(choice==3 && hash((x*900).toInt(),(y*900).toInt())>.998f)col=Color.WHITE
    if(choice==4)col=mix(col,0xFF56FFB1.toInt(),((sin(x*10+y*17)*.5f+.5f)*(1-y)*.65f).coerceAtLeast(0f))
    return col
}
private fun sky(b:Bitmap,o:EditOp):Bitmap{
    val w=b.width;val h=b.height;val a=IntArray(w*h);b.getPixels(a,0,w,0,0,w,h)
    for(x in 0 until w){
        var confidence=1f
        for(y in 0 until (h*.62f).toInt()){
            val i=y*w+x;val c=a[i];val r=Color.red(c);val g=Color.green(c);val bl=Color.blue(c)
            val blue=bl>r+8&&bl>=g-8;val pale=min(r,min(g,bl))>145&&max(r,max(g,bl))-min(r,min(g,bl))<42
            confidence=if(blue||pale)min(1f,confidence+.035f) else max(0f,confidence-.12f)
            val mask=if(blue||pale)confidence*(1-y/(h*.62f)) else 0f
            if(mask>0)a[i]=mix(c,skyColor(o.choice,x.toFloat()/w,y/(h*.62f)),o.amount*mask)
        }
    }
    return Bitmap.createBitmap(a,w,h,Bitmap.Config.ARGB_8888)
}
private fun drawStroke(c:Canvas,s:EditStroke,w:Float,h:Float){
    if(s.points.isEmpty())return
    val paint=p(s.color).apply{style=Paint.Style.STROKE;strokeWidth=s.width*min(w,h)}
    val a=s.points.first();val b=s.points.last();val x=a.x*w;val y=a.y*h;val xx=b.x*w;val yy=b.y*h
    when(s.shape){
        0->{val path=Path();path.moveTo(x,y);s.points.drop(1).forEach{path.lineTo(it.x*w,it.y*h)};c.drawPath(path,paint);if(s.points.size==1)c.drawPoint(x,y,paint)}
        1->c.drawLine(x,y,xx,yy,paint)
        2->c.drawRect(min(x,xx),min(y,yy),max(x,xx),max(y,yy),paint)
        3->c.drawOval(min(x,xx),min(y,yy),max(x,xx),max(y,yy),paint)
        else->{c.drawLine(x,y,xx,yy,paint);val ang=atan2(yy-y,xx-x);val len=paint.strokeWidth*4+min(w,h)*.025f;for(d in listOf(-.55f,.55f))c.drawLine(xx,yy,xx-len*cos(ang+d),yy-len*sin(ang+d),paint)}
    }
}
internal fun stickerArtwork(c:Canvas,name:String,color:Int=Color.WHITE){
    val paint=p();fun fill(col:Int){paint.color=col;paint.style=Paint.Style.FILL}
    fun heart(){val path=Path().apply{moveTo(0f,36f);cubicTo(-68f,-7f,-32f,-63f,0f,-28f);cubicTo(32f,-63f,68f,-7f,0f,36f);close()};c.drawPath(path,paint)}
    fun poly(n:Int,r:Float,inner:Float=r){val path=Path();for(i in 0 until n*2){val a=i*PI/n-PI/2;val rr=if(i%2==0)r else inner;val x=(cos(a)*rr).toFloat();val y=(sin(a)*rr).toFloat();if(i==0)path.moveTo(x,y)else path.lineTo(x,y)};path.close();c.drawPath(path,paint)}
    when(name){
        "Corazón"->{fill(0xFFF69BBB.toInt());heart()}
        "Estrella","Brillo","Sol"->{fill(0xFFFFD55B.toInt());poly(if(name=="Brillo")4 else if(name=="Sol")12 else 5,45f,if(name=="Sol")34f else 19f)}
        "Flor"->{fill(0xFFFFB9D2.toInt());for(i in 0..5){val a=i*PI/3;c.drawCircle((cos(a)*24).toFloat(),(sin(a)*24).toFloat(),20f,paint)};fill(0xFFFFDA67.toInt());c.drawCircle(0f,0f,15f,paint)}
        "Moño","Lazo"->{fill(0xFFF590AB.toInt());c.drawOval(-48f,-28f,0f,28f,paint);c.drawOval(0f,-28f,48f,28f,paint);fill(0xFFD65E86.toInt());c.drawRoundRect(-9f,-15f,9f,15f,5f,5f,paint)}
        "Hoja"->{fill(0xFF70BE84.toInt());c.save();c.rotate(35f);c.drawOval(-22f,-47f,22f,47f,paint);fill(0xFF285F40.toInt());paint.strokeWidth=3f;c.drawLine(0f,-36f,0f,42f,paint);c.restore()}
        "Corona"->{fill(0xFFFFCF55.toInt());val path=Path().apply{moveTo(-45f,-28f);lineTo(-20f,-5f);lineTo(0f,-41f);lineTo(20f,-5f);lineTo(45f,-28f);lineTo(33f,31f);lineTo(-33f,31f);close()};c.drawPath(path,paint)}
        "Nube"->{fill(0xFFE2F4FF.toInt());c.drawCircle(-22f,4f,23f,paint);c.drawCircle(0f,-12f,29f,paint);c.drawCircle(26f,6f,21f,paint)}
        "Gato","Conejo","Oso"->{fill(0xFFEBC7AA.toInt());c.drawOval(-36f,-50f,-12f,0f,paint);c.drawOval(12f,-50f,36f,0f,paint);c.drawCircle(0f,8f,38f,paint);fill(0xFF3D2E30.toInt());c.drawCircle(-14f,6f,4f,paint);c.drawCircle(14f,6f,4f,paint);c.drawCircle(0f,18f,5f,paint)}
        "Cereza"->{fill(0xFFEF5470.toInt());c.drawCircle(-18f,18f,20f,paint);c.drawCircle(21f,18f,20f,paint);fill(0xFF478D59.toInt());paint.strokeWidth=4f;c.drawLine(-18f,0f,0f,-38f,paint);c.drawLine(21f,0f,0f,-38f,paint)}
        "Limón"->{fill(0xFFFFE260.toInt());c.drawOval(-43f,-28f,43f,28f,paint)}
        "Sandía"->{fill(0xFF61BB7C.toInt());c.drawArc(-45f,-45f,45f,45f,0f,180f,true,paint);fill(0xFFFF778A.toInt());c.drawArc(-36f,-36f,36f,36f,0f,180f,true,paint);fill(Color.BLACK);for(i in -2..2)c.drawCircle(i*10f,12f+abs(i)*3,2f,paint)}
        else->{fill(color);poly(5,42f,20f)}
    }
}
private fun layers(b:Bitmap,o:EditOp):Bitmap{
    val out=fresh(b);val c=Canvas(out);val base=min(b.width,b.height)*.002f
    for(l in o.layers){
        c.save();c.translate(l.x*b.width,l.y*b.height);c.rotate(l.angle);c.scale(base*l.scale,base*l.scale)
        if(l.sticker)stickerArtwork(c,l.value,l.color)
        else{
            val paint=p(l.color).apply{textAlign=Paint.Align.CENTER;textSize=26f;typeface=Typeface.create(if(l.style>=5)"serif" else "sans-serif",if(l.style>=5)Typeface.BOLD else Typeface.NORMAL);setShadowLayer(2f,0f,1f,Color.BLACK)}
            val lines=l.value.chunked(24).take(8);val width=(lines.maxOfOrNull{paint.measureText(it)}?:0f)+22f;val hh=lines.size*31f+12f
            if(l.style in 1..4){val bubble=p(0xEFFFFFFF.toInt());c.drawRoundRect(-width/2,-hh/2,width/2,hh/2,12f,12f,bubble);val tail=Path().apply{moveTo(-width/4,hh/2-2);lineTo(if(l.style==4)width/2 else -width/4-10,hh/2+18);lineTo(width/5,hh/2-2);close()};c.drawPath(tail,bubble);paint.color=Color.BLACK;paint.clearShadowLayer()}
            lines.forEachIndexed{i,line->c.drawText(line,0f,(i-(lines.size-1)/2f)*31f+8f,paint)}
        }
        c.restore()
    }
    return out
}
private fun frame(b:Bitmap,o:EditOp):Bitmap {
    val r=o.ratio.coerceAtLeast(.1f);val w=b.width;val h=b.height
    val pad=(min(w,h)*o.amount.coerceIn(0f,.25f)).roundToInt()
    val innerW=w+2*pad;val innerH=h+2*pad
    val ow=max(innerW,(innerH*r).roundToInt());val oh=max(innerH,(innerW/r).roundToInt())
    val shrink=(4096f/max(ow,oh)).coerceAtMost(1f)
    val out=Bitmap.createBitmap((ow*shrink).roundToInt().coerceAtLeast(1),(oh*shrink).roundToInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
    val c=Canvas(out);c.drawColor(o.color);c.scale(shrink,shrink);c.drawBitmap(b,(ow-w)/2f,(oh-h)/2f,p())
    return out
}
internal fun patternColor(pattern:Int,x:Int,y:Int,base:Int):Int{
    val xx=x%16;val yy=y%16;val dot=(xx-8)*(xx-8)+(yy-8)*(yy-8)<17
    return when(pattern){
        1->mix(0xFF3A91DA.toInt(),0xFFFFD65B.toInt(),(y%128)/127f)
        2->if(dot)0xFF9FFFFF.toInt() else 0xFF17616A.toInt()
        3->if((xx in 3..12&&yy in 4..8)||(yy in 9..13&&abs(xx-8)<14-yy))0xFFF5ADC8.toInt() else 0xFF18151D.toInt()
        4->if(dot)0xFF73D884.toInt() else 0xFF142019.toInt()
        5->if(yy>abs(xx-8)*2)0xFFF593BB.toInt() else 0xFF221821.toInt()
        6->if(abs(xx-8)+abs(yy-8)<8)0xFFFFB654.toInt() else 0xFF9D4726.toInt()
        7->if(hash(x/4,y/4)>.75f)0xFFF7CE6E.toInt() else 0xFF282333.toInt()
        8->if(dot)0xFFF6A3C4.toInt() else 0xFF773A63.toInt()
        9->if(hash(x/5,y/5)>.5f)0xFF70C6EF.toInt() else 0xFFFF8C88.toInt()
        else->base
    }
}
private fun brush(b:Bitmap,o:EditOp):Bitmap {
    val w=b.width;val h=b.height;val a=IntArray(w*h);b.getPixels(a,0,w,0,0,w,h)
    val src=a.copyOf()
    fun sample(x:Int,y:Int)=src[y.coerceIn(0,h-1)*w+x.coerceIn(0,w-1)]
    for(s in o.strokes){
        val radius=(s.width*min(w,h)/2).roundToInt().coerceAtLeast(2)
        fun dab(cx:Int,cy:Int){
            // Relleno de frontera por difusión radial con muestras externas; no usa un modelo remoto.
            val ring=IntArray(24){i->val t=i*2*PI/24;sample(cx+(cos(t)*radius*1.35).roundToInt(),cy+(sin(t)*radius*1.35).roundToInt())}
            var mean=rgb(ring.map{Color.red(it)}.average().toFloat(),ring.map{Color.green(it)}.average().toFloat(),ring.map{Color.blue(it)}.average().toFloat())
            for(y in max(0,cy-radius)..min(h-1,cy+radius))for(x in max(0,cx-radius)..min(w-1,cx+radius)){
                val dx=x-cx;val dy=y-cy;val d=sqrt((dx*dx+dy*dy).toFloat())/radius
                if(d>1f)continue
                val col=if(o.tool==EditTool.ERASE){
                    val k=((atan2(dy.toFloat(),dx.toFloat())/(2*PI)+1)*24).toInt()%24
                    mix(mean,ring[k],d*.7f)
                }else if(s.pattern==0){
                    val block=(radius/2).coerceAtLeast(3);val xx=x/block*block+block/2;val yy=y/block*block+block/2
                    val q=sample(xx,yy);mix(mix(q,sample(xx-block/2,yy),.3f),sample(xx,yy+block/2),.25f)
                }else patternColor(s.pattern,x*800/w,y*800/w,mean)
                val i=y*w+x;a[i]=mix(a[i],col,((1-d)*4).coerceIn(0f,1f))
            }
        }
        s.points.forEachIndexed{i,q->
            val prev=s.points.getOrElse(i-1){q};val dx=(q.x-prev.x)*w;val dy=(q.y-prev.y)*h
            val n=ceil(hypot(dx,dy)/(radius*.7f)).toInt().coerceAtLeast(1)
            for(k in 1..n){val t=k.toFloat()/n;dab((prev.x*w+dx*t).roundToInt(),(prev.y*h+dy*t).roundToInt())}
        }
    }
    return Bitmap.createBitmap(a,w,h,Bitmap.Config.ARGB_8888)
}
internal suspend fun renderImageEdits(source:Bitmap,ops:List<EditOp>):Bitmap {
    var current=source
    try {
        for(o in ops){
            coroutineContext.ensureActive()
            val next=when(o.tool){
                EditTool.CROP->cropped(current,o);EditTool.FILTER->filtered(current,o)
                EditTool.BEAUTY,EditTool.ADJUST->pixelEdit(current,o);EditTool.SKY->sky(current,o)
                EditTool.ERASE,EditTool.MOSAIC->brush(current,o)
                EditTool.STICKER,EditTool.TEXT->layers(current,o);EditTool.FRAME->frame(current,o)
                EditTool.DRAW->fresh(current).also{val c=Canvas(it);o.strokes.forEach{s->drawStroke(c,s,it.width.toFloat(),it.height.toFloat())}}
            }
            if(current!==source)current.recycle();current=next
        }
        return if(current===source)fresh(source) else current
    }catch(t:Throwable){if(current!==source)current.recycle();throw t}
}
