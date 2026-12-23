package com.galeria.plus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** Miniaturas comprobadas de vídeo, compartidas por Fotos, Álbumes y Vídeos. */
internal object VideoCovers {
    private const val target=320
    private const val diskLimit=64L*1024*1024
    private val permits=Semaphore(3)
    private val diskLock=Any()

    suspend fun load(context:Context,item:Medium,loader:ImageLoader):Bitmap?=withContext(Dispatchers.IO){
        val key=MemoryCache.Key(item.thumbnailKey)
        loader.memoryCache?.get(key)?.bitmap?.let{return@withContext it}
        permits.withPermit {
            // La miniatura puede haber sido decodificada por otra cuadrícula mientras esperábamos.
            loader.memoryCache?.get(key)?.bitmap?.let{return@withPermit it}
            val dir=File(context.cacheDir,"video_covers_v2")
            val file=File(dir,MessageDigest.getInstance("SHA-256").digest(item.thumbnailKey.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}+".jpg")
            val cached=if(file.isFile)attempt{BitmapFactory.decodeFile(file.path)} else null
            usable(cached)?.let{b->
                attempt{file.setLastModified(System.currentTimeMillis())}
                loader.memoryCache?.set(key,MemoryCache.Value(b))
                return@withPermit b
            }
            if(file.exists())attempt{file.delete()}
            coroutineContext.ensureActive()
            // Coil 2.7/VideoFrameDecoder. No guardar su resultado hasta verificarlo:
            // algunas películas devuelven con éxito un fotograma negro.
            val request=GalleryImages.thumbnail(context,item).newBuilder()
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
            val primary=try{
                val result=loader.execute(request)
                ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            }catch(e:CancellationException){throw e}catch(_:Exception){null}
            coroutineContext.ensureActive()
            var cover=usable(primary)
            if(cover==null && Build.VERSION.SDK_INT>=29){
                cover=usable(attempt{context.contentResolver.loadThumbnail(item.uri,Size(target,target),null)})
            }
            if(cover==null){
                cover=retrieve(context,item)
            }
            coroutineContext.ensureActive()
            if(cover!=null){
                val b=cover
                loader.memoryCache?.set(key,MemoryCache.Value(b))
                attempt{writeToDisk(dir,file,b)}
            }
            cover
        }
    }

    /** Las operaciones lentas de MediaMetadataRetriever siempre pasan por Dispatchers.IO. */
    private suspend fun retrieve(context:Context,item:Medium):Bitmap? {
        val r=attempt{MediaMetadataRetriever()}?:return null
        try{
            r.setDataSource(context,item.uri)
            val duration=attempt{r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()}
                ?.takeIf{it>0} ?: item.duration
            for(ms in videoCoverTimes(duration)){
                coroutineContext.ensureActive()
                val us=ms.coerceAtMost(Long.MAX_VALUE/1000)*1000L
                // Algunos contenedores solo admiten búsqueda de keyframes y otros devuelven
                // el keyframe negro inicial. Probar ambas opciones de forma acotada.
                for(option in listOf(MediaMetadataRetriever.OPTION_CLOSEST_SYNC,MediaMetadataRetriever.OPTION_CLOSEST)){
                    coroutineContext.ensureActive()
                    val raw=attempt{
                        if(Build.VERSION.SDK_INT>=27){
                            val scaled=attempt{r.getScaledFrameAtTime(us,option,target,target)}
                            // Algunos decodificadores no ofrecen fotogramas escalados.
                            scaled ?: if(ms==videoCoverTimes(duration).first() && option==MediaMetadataRetriever.OPTION_CLOSEST_SYNC)r.getFrameAtTime(us,option) else null
                        }else r.getFrameAtTime(us,option)
                    }
                    val b=usable(raw)
                    if(b!=null){
                        if(raw!=null && raw!==b)raw.recycle()
                        return b
                    }
                    raw?.recycle()
                }
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){ /* Códec no compatible, archivo dañado o acceso revocado. */ }
        finally{attempt{r.release()}}
        return null
    }

    private fun usable(bitmap:Bitmap?):Bitmap?=attempt{
        if(bitmap==null||bitmap.isRecycled||bitmap.width<1||bitmap.height<1)return@attempt null
        val software=if(bitmap.config==Bitmap.Config.HARDWARE)bitmap.copy(Bitmap.Config.ARGB_8888,false)?:return@attempt null else bitmap
        val pixels=IntArray(81)
        for(y in 0..8)for(x in 0..8){
            pixels[y*9+x]=software.getPixel((software.width-1)*x/8,(software.height-1)*y/8)
        }
        if(isBlackCover(pixels)){
            if(software!==bitmap)software.recycle()
            return@attempt null
        }
        val ratio=(target.toFloat()/maxOf(software.width,software.height)).coerceAtMost(1f)
        val result=if(ratio<1f)Bitmap.createScaledBitmap(software,(software.width*ratio).toInt().coerceAtLeast(1),(software.height*ratio).toInt().coerceAtLeast(1),true) else software
        if(software!==bitmap && software!==result)software.recycle()
        result
    }

    private fun writeToDisk(dir:File,file:File,b:Bitmap){
        synchronized(diskLock){
            if(!dir.exists()&&!dir.mkdirs())return
            val temp=File.createTempFile("cover_",".tmp",dir)
            try{
                val saved=temp.outputStream().use{b.compress(Bitmap.CompressFormat.JPEG,88,it)}
                if(saved){
                    if(!file.exists())temp.renameTo(file)
                    file.setLastModified(System.currentTimeMillis())
                }
            }finally{temp.delete()}
            val files=dir.listFiles{f->f.isFile&&f.extension=="jpg"}.orEmpty()
            var bytes=files.sumOf{it.length()}
            if(bytes>diskLimit)for(old in files.sortedBy{it.lastModified()}){
                val len=old.length()
                if(old.delete())bytes-=len
                if(bytes<=diskLimit)break
            }
        }
    }

    private inline fun <T> attempt(action:()->T):T?=try{action()}catch(e:CancellationException){throw e}catch(_:Exception){null}
}
