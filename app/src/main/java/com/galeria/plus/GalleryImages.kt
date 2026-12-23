package com.galeria.plus

import android.content.Context
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.request.videoFrameMillis

// Una sola caché para la cuadrícula, los álbumes y el visor, incluso al rotar.
internal object GalleryImages {
    @Volatile private var instance:ImageLoader?=null
    fun get(context:Context):ImageLoader=instance ?: synchronized(this) {
        instance ?: context.applicationContext.let { app ->
            ImageLoader.Builder(app)
                .components { add(VideoFrameDecoder.Factory()) }
                .memoryCache { MemoryCache.Builder(app).maxSizePercent(0.28).build() }
                .diskCache { DiskCache.Builder().directory(app.cacheDir.resolve("gallery_images")).maxSizeBytes(128L*1024*1024).build() }
                .crossfade(false)
                .build().also { instance=it }
        }
    }
    fun thumbnail(context:Context,item:Medium):ImageRequest=ImageRequest.Builder(context)
        .data(item.uri).size(if(item.video)320 else 300,if(item.video)320 else 300).memoryCacheKey(item.thumbnailKey).allowHardware(!item.video).crossfade(false)
        .apply { if(item.video)videoFrameMillis(videoCoverTimes(item.duration).first()) }.build()

    fun full(context:Context,item:Medium,position:Long=0L):ImageRequest=ImageRequest.Builder(context)
        .data(item.uri).memoryCacheKey("full:${item.id}:${item.modified}:${if(item.video)position else 0L}")
        .placeholderMemoryCacheKey(item.thumbnailKey)
        .size(2560,2560).allowHardware(true).crossfade(false)
        .apply { if(item.video)videoFrameMillis(position.coerceAtLeast(0L)) }.build()
}
