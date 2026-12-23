@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
package com.galeria.plus

import android.content.Context
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.*
import androidx.media3.transformer.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.DataOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.*

internal data class MovieLook(val name:String,val r:Float,val g:Float,val b:Float,val saturation:Float,val contrast:Float=1f) {
    fun matrix():FloatArray {
        val weights=floatArrayOf(.2126f,.7152f,.0722f)
        val gains=floatArrayOf(r,g,b)
        return FloatArray(16).also { m ->
            for (row in 0..2) {
                for(col in 0..2) m[col*4+row]=gains[row]*contrast*((1-saturation)*weights[col]+if(row==col)saturation else 0f)
                m[12+row]=(1-contrast)*.5f
            }
            m[15]=1f
        }
    }
    fun thumbnailMatrix():FloatArray {
        val m=matrix()
        return FloatArray(20){i->val row=i/5;val col=i%5;if(col==4)if(row==3)0f else m[12+row]*255f else if(col==3)if(row==3)1f else 0f else m[col*4+row]}
    }
}
internal val movieLooks=listOf(
    MovieLook("Ninguno",1f,1f,1f,1f),
    MovieLook("BBP",1.02f,1f,.98f,0f,1.18f),
    MovieLook("Misterio",.84f,.91f,1.12f,.65f,1.16f),
    MovieLook("Lima",.93f,1.12f,.85f,1.15f),
    MovieLook("Tango",1.14f,.92f,.80f,1.20f,1.09f),
    MovieLook("Fantasía",1.09f,.87f,1.14f,1.20f,.93f),
    MovieLook("Sueño",1.05f,.99f,1.12f,.68f,.85f),
    MovieLook("Carmen",1.16f,.88f,.94f,.92f,1.12f),
    MovieLook("Verano",1.13f,1.05f,.83f,1.17f),
    MovieLook("Vibraciones",1.05f,1.07f,1.06f,1.34f,1.12f),
    MovieLook("Encuentro",1.08f,.98f,.90f,.84f),
    MovieLook("Nórdico",.88f,1.03f,1.12f,.78f,.93f),
    MovieLook("Roma",1.10f,1.01f,.88f,.79f,1.14f),
    MovieLook("Pastel",1.04f,1.02f,1.07f,.61f,.82f),
    MovieLook("Madrugada",.83f,.94f,1.11f,.82f,1.1f),
    MovieLook("Luz del sol",1.13f,1.10f,.95f,1.04f,.92f),
    MovieLook("Tierno",1.08f,.98f,1.04f,.78f,.90f),
    MovieLook("Rocío",.94f,1.09f,1.06f,.92f,.92f),
    MovieLook("Farol",1.18f,.99f,.75f,.86f,1.15f),
    MovieLook("Neblina",.99f,1.03f,1.07f,.55f,.80f),
    MovieLook("Arándano",.95f,.84f,1.16f,1.12f,1.10f),
    MovieLook("Viento",.87f,1.03f,1.12f,.93f,1.04f),
    MovieLook("Calma",1.02f,1.04f,.98f,.68f,.88f)
)
internal val movieRatios=listOf("Original" to 0f,"16:9" to 16f/9,"9:16" to 9f/16,"3:4" to .75f,"4:3" to 4f/3,"2.39:1" to 2.39f,"1:1" to 1f,"2.55:1" to 2.55f)
internal val movieTitles=listOf("⊘","T","Travel","VLOG\nA happy day","New York","◉\nDIARIO","I AM HERE","BIRDS TWITTER","BABY DIARY","MEMORIES","ON THE WAY","TRAVEL DAY","MY VLOG\nEpisode 1")
internal data class MovieEdit(val start:Long,val end:Long,val rotation:Int=0,val look:Int=0,val title:String="",val style:Int=0,val ratio:Int=0,val music:Uri?=null,val mute:Boolean=false)
internal fun movieEffects(edit:MovieEdit):List<Effect> = buildList {
    if(edit.rotation!=0) add(ScaleAndRotateTransformation.Builder().setRotationDegrees(-edit.rotation.toFloat()).build())
    if(edit.ratio!=0) add(Presentation.createForAspectRatio(movieRatios[edit.ratio].second,Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
    if(edit.look!=0) {
        val matrix=movieLooks[edit.look].matrix()
        add(object:RgbMatrix { override fun getMatrix(presentationTimeUs:Long,useHdr:Boolean)=matrix })
    }
    if(edit.title.isNotBlank()) {
        val text=SpannableString(edit.title)
        val font=when(edit.style){2,4,9->"serif";5,7,10->"monospace";else->"sans-serif"}
        text.setSpan(ForegroundColorSpan(android.graphics.Color.WHITE),0,text.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(TypefaceSpan(font),0,text.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(StyleSpan(if(edit.style==2||edit.style==4)android.graphics.Typeface.ITALIC else android.graphics.Typeface.BOLD),0,text.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val settings=OverlaySettings.Builder().setBackgroundFrameAnchor(0f,-.72f).setOverlayFrameAnchor(0f,-1f).setScale(.55f,.55f).build()
        add(OverlayEffect(listOf(TextOverlay.createStaticTextOverlay(text,settings))))
    }
}
internal suspend fun exportMovie(context:Context,item:Medium,edit:MovieEdit) {
    require(edit.start>=0 && edit.end>edit.start)
    val file=File(context.cacheDir,"Video_${System.currentTimeMillis()}.mp4")
    try {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val clip=MediaItem.ClippingConfiguration.Builder().setStartPositionMs(edit.start).setEndPositionMs(edit.end).build()
                val media=MediaItem.Builder().setUri(item.uri).setClippingConfiguration(clip).build()
                val video=EditedMediaItem.Builder(media).setRemoveAudio(edit.mute).setEffects(Effects(emptyList(),movieEffects(edit))).build()
                val sequences=mutableListOf(EditedMediaItemSequence(listOf(video)))
                edit.music?.let {
                    val audio=EditedMediaItem.Builder(MediaItem.fromUri(it)).setRemoveVideo(true).build()
                    sequences.add(EditedMediaItemSequence.Builder(listOf(audio)).setIsLooping(true).build())
                }
                val composition=Composition.Builder(sequences).build()
                val transformer=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(object:Transformer.Listener{
                    override fun onCompleted(composition:Composition,exportResult:ExportResult){if(cont.isActive)cont.resume(Unit)}
                    override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){if(cont.isActive)cont.resumeWithException(exportException)}
                }).build()
                cont.invokeOnCancellation{android.os.Handler(android.os.Looper.getMainLooper()).post{transformer.cancel()}}
                try{transformer.start(composition,file.absolutePath)}catch(e:Exception){if(cont.isActive)cont.resumeWithException(e)}
            }
        }
        saveMedia(context,file.name,"video/mp4","Galería"){out->file.inputStream().use{it.copyTo(out)}}
    } finally {file.delete()}
}

// Three original, locally synthesized instrumental loops; no downloaded assets.
internal suspend fun localMovieMusic(context:Context,index:Int):Uri=withContext(Dispatchers.IO){
    require(index in 0..2)
    val file=File(context.cacheDir,"galeria_music_v1_$index.wav")
    val rate=22050
    val beat=doubleArrayOf(.48,.67,.80)[index]
    val count=(rate*beat*32).toInt()
    if(!file.exists()||file.length()!=44L+count*2L){
        val temp=File.createTempFile("music_",".wav",context.cacheDir)
        try {
            DataOutputStream(temp.outputStream().buffered()).use { out ->
                fun int(n:Int)=out.writeInt(Integer.reverseBytes(n))
                fun short(n:Int)=out.writeShort(java.lang.Short.reverseBytes(n.toShort()).toInt())
                out.writeBytes("RIFF");int(36+count*2);out.writeBytes("WAVEfmt ");int(16);short(1);short(1);int(rate);int(rate*2);short(2);short(16);out.writeBytes("data");int(count*2)
                val roots=listOf(intArrayOf(60,65,67,57),intArrayOf(62,57,65,60),intArrayOf(57,53,60,55))[index]
                for(i in 0 until count){
                    val t=i.toDouble()/rate;val step=(t/beat).toInt();val phase=t%beat
                    val root=roots[(step/8)%4]
                    val note=root+intArrayOf(0,7,12,4,7,12,4,7)[step%8]
                    fun tone(n:Int,time:Double)=sin(2*PI*440*2.0.pow((n-69)/12.0)*time)
                    val envelope=min(1.0,phase/.025)*exp(-phase/(beat*.32))
                    val edge=min(1.0,min(t,(count-i).toDouble()/rate)/.035)
                    val sound=(tone(note,phase)*.16*envelope+tone(root-12,t)*.055+tone(root+7,t)*.025)*edge
                    short((sound*32767).toInt())
                }
            }
            if(!temp.renameTo(file))temp.copyTo(file,overwrite=true)
        } finally {temp.delete()}
    }
    Uri.fromFile(file)
}
