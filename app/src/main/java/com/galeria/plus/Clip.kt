package com.galeria.plus

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
suspend fun createClip(context:Context,items:List<Medium>,seconds:Int) {
    val file=File(context.cacheDir,"clip_${System.currentTimeMillis()}.mp4")
    try {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val effects=Effects(emptyList(),listOf(Presentation.createForWidthAndHeight(1280,720,Presentation.LAYOUT_SCALE_TO_FIT)))
                val edited=items.map { item ->
                    val media=MediaItem.Builder().setUri(item.uri).setMimeType(item.mime.ifBlank{"image/jpeg"}).setImageDurationMs(seconds*1000L).build()
                    EditedMediaItem.Builder(media).setDurationUs(seconds*1000000L).setFrameRate(30).setEffects(effects).build()
                }
                val composition=Composition.Builder(EditedMediaItemSequence(edited)).build()
                val transformer=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).addListener(object:Transformer.Listener {
                    override fun onCompleted(composition:Composition,exportResult:ExportResult){if(cont.isActive)cont.resume(Unit)}
                    override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){if(cont.isActive)cont.resumeWithException(exportException)}
                }).build()
                cont.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post{transformer.cancel()} }
                try { transformer.start(composition,file.absolutePath) } catch(e:Exception) { if(cont.isActive)cont.resumeWithException(e) }
            }
        }
        saveMedia(context,file.name,"video/mp4","Galería"){out->file.inputStream().use{it.copyTo(out)}}
    } finally { file.delete() }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
suspend fun trimVideo(context:Context,item:Medium,startMs:Long,endMs:Long) {
    require(item.video && startMs>=0 && endMs>startMs)
    val file=File(context.cacheDir,"Recorte_${System.currentTimeMillis()}.mp4")
    try {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val clip=MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()
                val media=MediaItem.Builder().setUri(item.uri).setClippingConfiguration(clip).build()
                val edited=EditedMediaItem.Builder(media).build()
                val composition=Composition.Builder(EditedMediaItemSequence(listOf(edited))).build()
                val transformer=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).addListener(object:Transformer.Listener {
                    override fun onCompleted(composition:Composition,exportResult:ExportResult){if(cont.isActive)cont.resume(Unit)}
                    override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){if(cont.isActive)cont.resumeWithException(exportException)}
                }).build()
                cont.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post{transformer.cancel()} }
                try { transformer.start(composition,file.absolutePath) } catch(e:Exception) { if(cont.isActive)cont.resumeWithException(e) }
            }
        }
        saveMedia(context,file.name,"video/mp4","Galería"){out->file.inputStream().use{it.copyTo(out)}}
    } finally { file.delete() }
}
