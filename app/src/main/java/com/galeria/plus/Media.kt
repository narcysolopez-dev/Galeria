package com.galeria.plus

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.io.File
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.sqrt

val Context.prefs by preferencesDataStore("galeria")
object Pref {
    val theme = stringPreferencesKey("tema")
    val best = booleanPreferencesKey("mejor")
    val seconds = intPreferencesKey("segundos")
    val loop = booleanPreferencesKey("bucle")
    val heif = booleanPreferencesKey("heif")
    val order = booleanPreferencesKey("recientes")
    val columns = intPreferencesKey("columnas")
    val favorites = stringSetPreferencesKey("favoritos")
    val albums = stringSetPreferencesKey("albumes")
    // Se activa tras pedir una vez la gestión multimedia en el primer inicio.
    val managePrompted = booleanPreferencesKey("gestion_multimedia_decision_previa")
}
@Immutable
data class Medium(val uri: Uri, val name: String, val date: Long, val bucket: String, val path: String, val video: Boolean, val duration: Long, val width: Int, val height: Int, val mime: String, val volume: String = "", val trashed: Boolean = false, val modified: Long = 0L) {
    // El URI incluye el tipo de colección y evita colisiones entre fotos y vídeos.
    val id: String = uri.toString()
    val thumbnailKey: String = "thumb:$id:$modified"
    val day: LocalDate = Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).toLocalDate()
    val camera = path.contains("DCIM/Camera", true) || bucket.equals("Camera", true) || bucket.equals("Cámara", true)
    val screenshot = path.contains("Screenshot", true) || path.contains("Screenrecord", true) || bucket.contains("Captura", true)
}
private fun mediaWords(value:String):String = java.text.Normalizer.normalize(value.lowercase(Locale.ROOT),java.text.Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"),"").replace(Regex("[^a-z0-9]+")," ").trim()
private val portraitWords = Regex("(?:^| )(retrato|retratos|portrait|portraits|bokeh|depth)(?: |$)")
private val selfieWords = Regex("(?:^| )(selfie|selfies|front camera|frontcam|front cam|camara frontal|camara delantera)(?: |$)")
fun Medium.isPortrait():Boolean = !video && portraitWords.containsMatchIn(mediaWords("$bucket $path $name"))
fun Medium.isSelfie():Boolean = !video && selfieWords.containsMatchIn(mediaWords("$bucket $path $name"))
fun Medium.albumRoute():String {
    val folder=if(Build.VERSION.SDK_INT >= 29) path.trimEnd('/', '\\') else File(path).parent.orEmpty()
    return if(volume.isNotBlank() && volume!="external_primary") "$volume:/$folder" else folder
}
fun dayLabel(day: LocalDate): String = when(day) {
    LocalDate.now() -> "Hoy"
    LocalDate.now().minusDays(1) -> "Ayer"
    else -> day.format(DateTimeFormatter.ofPattern(if(day.year == LocalDate.now().year) "d 'de' MMM" else "d 'de' MMM yyyy", Locale("es"))).replaceFirstChar { it.uppercase() }
}
fun durationLabel(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if(s >= 3600) "%d:%02d:%02d".format(s/3600,s/60%60,s%60) else "%d:%02d".format(s/60,s%60)
}
fun mediaChanges(context: Context): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { trySend(Unit) }
    }
    val resolver = context.contentResolver
    resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
    resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
    trySend(Unit)
    awaitClose { resolver.unregisterContentObserver(observer) }
}
suspend fun readMedia(context: Context, trashed: Boolean = false): List<Medium> = withContext(Dispatchers.IO) {
    if(trashed && Build.VERSION.SDK_INT < 30) return@withContext emptyList()
    val result = mutableListOf<Medium>()
    for(video in listOf(false,true)) {
        val collection = if(video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val fields = mutableListOf("_id","_display_name","datetaken","date_added","date_modified","bucket_display_name","width","height","mime_type",if(Build.VERSION.SDK_INT >= 29) "relative_path" else "_data")
        if(video) fields += "duration"
        if(Build.VERSION.SDK_INT >= 29) fields += "volume_name"
        try {
            val cursor = if(trashed && Build.VERSION.SDK_INT >= 30) {
                val args=Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_ONLY) }
                context.contentResolver.query(collection,fields.toTypedArray(),args,null)
            } else context.contentResolver.query(collection,fields.toTypedArray(),null,null,null)
            cursor?.use { c ->
                val indexes=fields.associateWith{c.getColumnIndexOrThrow(it)}
                fun str(key: String) = c.getString(indexes.getValue(key)).orEmpty()
                fun num(key: String) = c.getLong(indexes.getValue(key))
                while(c.moveToNext()) {
                    val path = str(if(Build.VERSION.SDK_INT >= 29) "relative_path" else "_data")
                    result += Medium(ContentUris.withAppendedId(collection,num("_id")),str("_display_name"),num("datetaken").takeIf {it > 0} ?: num("date_added")*1000,str("bucket_display_name").ifBlank {"Otros"},path,video,if(video) num("duration") else 0,num("width").toInt(),num("height").toInt(),str("mime_type"),if(Build.VERSION.SDK_INT >= 29) str("volume_name") else "",trashed,num("date_modified"))
                }
            }
        } catch(_: SecurityException) { /* acceso parcial o revocado */ }
    }
    result.sortedByDescending { it.date }
}
suspend fun bitmap(context: Context, uri: Uri, max: Int): Bitmap = withContext(Dispatchers.IO) {
    if(Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) { decoder, info, _ ->
        val factor = (max.toFloat()/maxOf(info.size.width,info.size.height)).coerceAtMost(1f)
        decoder.setTargetSize((info.size.width*factor).toInt().coerceAtLeast(1),(info.size.height*factor).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    } else {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,opts) }
        var sample = 1
        while(maxOf(opts.outWidth,opts.outHeight)/sample > max*2) sample *= 2
        opts.inJustDecodeBounds = false; opts.inSampleSize = sample
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,opts) ?: error("Imagen no compatible") }
    }
}
@Suppress("DEPRECATION")
suspend fun saveMedia(context: Context, name: String, mime: String, album: String, write: (java.io.OutputStream)->Unit): Uri = withContext(Dispatchers.IO) {
    val video = mime.startsWith("video/")
    val collection = if(video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val root = if(video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME,name)
        put(MediaStore.MediaColumns.MIME_TYPE,mime)
        if(Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.MediaColumns.RELATIVE_PATH,"$root/$album/")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        } else {
            val folder = File(Environment.getExternalStoragePublicDirectory(root),album).apply { mkdirs() }
            put(MediaStore.MediaColumns.DATA,File(folder,"${System.currentTimeMillis()}_$name").absolutePath)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(collection,values) ?: error("No se pudo crear el archivo")
    try {
        resolver.openOutputStream(uri)?.use(write) ?: error("No se pudo escribir")
        if(Build.VERSION.SDK_INT >= 29) resolver.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)
        uri
    } catch(e: Exception) { resolver.delete(uri,null,null); throw e }
}
suspend fun copyToAlbum(context: Context, item: Medium, album: String) {
    saveMedia(context,item.name,item.mime.ifBlank { if(item.video) "video/mp4" else "image/jpeg" },album) { out ->
        context.contentResolver.openInputStream(item.uri)!!.use { it.copyTo(out) }
    }
}
suspend fun collage(context: Context, items: List<Medium>) {
    val n = ceil(sqrt(items.size.toDouble())).toInt()
    val side = 600
    val rows = ceil(items.size.toDouble()/n).toInt()
    val canvasBitmap = Bitmap.createBitmap(n*side,rows*side,Bitmap.Config.ARGB_8888)
    val canvas = Canvas(canvasBitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    try {
        items.forEachIndexed { i,item ->
            val source = bitmap(context,item.uri,side*2)
            val crop = minOf(source.width,source.height)
            val x = (source.width-crop)/2; val y = (source.height-crop)/2
            val left = i%n*side; val top = i/n*side
            canvas.drawBitmap(source, Rect(x,y,x+crop,y+crop), Rect(left+3,top+3,left+side-3,top+side-3), Paint(Paint.FILTER_BITMAP_FLAG))
            source.recycle()
        }
        saveMedia(context,"Collage_${System.currentTimeMillis()}.jpg","image/jpeg","Galería") { canvasBitmap.compress(Bitmap.CompressFormat.JPEG,92,it) }
    } finally { canvasBitmap.recycle() }
}
