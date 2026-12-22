package com.galeria.plus

import android.app.Activity
import android.app.RecoverableSecurityException
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val spanish=Locale("es")
private val photoIconGray=Color(0xFFC8C8CC)
fun photoDate(ms:Long):String {
    val d=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return "${d.dayOfMonth} de ${d.month.getDisplayName(TextStyle.FULL,spanish).replaceFirstChar { it.titlecase(spanish) }} de ${d.year}"
}
fun photoTime(ms:Long):String=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm",spanish))

private data class PendingWrite(val operation:String,val name:String="",val automatic:Boolean=false)
private suspend fun changeName(context:Context,item:Medium,name:String)=withContext(Dispatchers.IO) {
    val resolver=context.contentResolver
    check(resolver.update(item.uri,ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME,name) },null,null)>0) { "No se pudo renombrar" }
    resolver.query(item.uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else name } ?: name
}
internal fun hasMediaManagement(context:Context):Boolean =
    Build.VERSION.SDK_INT>=31 && MediaStore.canManageMedia(context)

private suspend fun trashDirectly(context:Context,item:Medium):Boolean = withContext(Dispatchers.IO) {
    if(Build.VERSION.SDK_INT<30) return@withContext false
    val resolver=context.contentResolver
    try {
        if(item.trashed) resolver.delete(item.uri,null,null)>0
        else resolver.update(item.uri,ContentValues().apply {
            put(MediaStore.MediaColumns.IS_TRASHED,1)
        },null,null)>0
    } catch(_:SecurityException) {
        // MANAGE_MEDIA no concede por sí mismo acceso directo de escritura.
        false
    }
}

private suspend fun deletePhoto(context:Context,item:Medium)=withContext(Dispatchers.IO) {
    check(context.contentResolver.delete(item.uri,null,null)>0) { "No se pudo eliminar" }
}
private fun writePermission(context:Context,item:Medium,error:SecurityException):IntentSender? =
    if(Build.VERSION.SDK_INT>=30) MediaStore.createWriteRequest(context.contentResolver,listOf(item.uri)).intentSender
    else if(Build.VERSION.SDK_INT>=29 && error is RecoverableSecurityException) error.userAction.actionIntent.intentSender else null

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoActions(item:Medium,settings:Preferences,visible:Boolean,more:Boolean,modifier:Modifier=Modifier,onMore:(Boolean)->Unit,
                 share:()->Unit,onSlideshow:()->Unit,onRenamed:(String)->Unit,onDeleted:()->Unit,notice:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var dialog by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var rotation by remember { mutableIntStateOf(0) }
    var trimRange by remember(item.uri) { mutableStateOf(0f..item.duration.coerceAtLeast(1L).toFloat()) }
    var details by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingWrite?>(null) }
    val favored=item.uri.toString() in settings[Pref.favorites].orEmpty()
    val dark=item.video || MaterialTheme.colorScheme.background==Color.Black
    val barColor=if(dark)Color.Black else Color.White
    val idleIcon=if(dark)photoIconGray else Color(0xFF535359)
    fun runLocal(action:suspend ()->Unit) {
        if(busy)return
        busy=true
        scope.launch {
            try { action() }
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){notice(e.message?.takeIf{it.length<120} ?: "No se pudo realizar la acción")}
            finally { busy=false }
        }
    }
    val resultLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val request=pending;pending=null
        if(request!=null && result.resultCode==Activity.RESULT_OK) {
            if(request.automatic) onDeleted()
            else runLocal {
                if(request.operation=="rename") onRenamed(changeName(context,item,request.name))
                else { deletePhoto(context,item);onDeleted() }
            }
        } else if(request?.operation=="rename") notice("Operación cancelada")
    }
    fun requestWrite(request:PendingWrite,sender:IntentSender) {
        pending=request
        try { resultLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
        catch(e:Exception) { pending=null;throw e }
    }
    fun rename(name:String) = runLocal {
        try { onRenamed(changeName(context,item,name)) }
        catch(e:SecurityException) {
            val sender=writePermission(context,item,e) ?: throw IllegalStateException("No hay permiso para renombrar")
            requestWrite(PendingWrite("rename",name),sender)
        }
    }
    fun remove(ownConfirmation:Boolean) = runLocal {
        if(Build.VERSION.SDK_INT>=30) {
            if(ownConfirmation) {
                if(!hasMediaManagement(context)) {
                    notice("El permiso de administración de medios cambió. Pulsa Eliminar de nuevo.")
                    return@runLocal
                }
                if(trashDirectly(context,item)) {
                    onDeleted()
                    return@runLocal
                }
                // Para archivos ajenos se necesita la solicitud de MediaStore. Con
                // MANAGE_MEDIA concedido, Android la resuelve sin confirmar de nuevo.
                if(!hasMediaManagement(context)) {
                    notice("El permiso de administración de medios cambió. Pulsa Eliminar de nuevo.")
                    return@runLocal
                }
            }
            val request=if(item.trashed) MediaStore.createDeleteRequest(context.contentResolver,listOf(item.uri))
                        else MediaStore.createTrashRequest(context.contentResolver,listOf(item.uri),true)
            requestWrite(PendingWrite("delete",automatic=true),request.intentSender)
        } else {
            try { deletePhoto(context,item);onDeleted() }
            catch(e:SecurityException) {
                val sender=writePermission(context,item,e) ?: throw IllegalStateException("No hay permiso para eliminar")
                requestWrite(PendingWrite("delete"),sender)
            }
        }
    }
    fun openAction(label:String) {
        onMore(false)
        when(label) {
            "Añadir al álbum" -> {input="";dialog="album"}
            "Ajustar" -> {rotation=0;dialog="adjust"}
            "Recortar vídeo" -> {trimRange=0f..item.duration.coerceAtLeast(1L).toFloat();dialog="trim"}
            "Marca de agua protectora" -> {input="";dialog="watermark"}
            "Establecer como fondo de pantalla" -> dialog="wallpaper"
            "Iniciar presentación de diapositivas" -> onSlideshow()
            "Renombrar" -> {input=item.name.substringBeforeLast('.',item.name);dialog="rename"}
            "Google Lens" -> if(!openLens(context,item)) notice("Google Lens no está disponible en este dispositivo")
            "Detalles" -> runLocal {
                details=withContext(Dispatchers.IO) {
                    val bytes=context.contentResolver.query(item.uri,arrayOf(OpenableColumns.SIZE),null,null,null)?.use { if(it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
                    val path=if(Build.VERSION.SDK_INT>=29) (if(item.volume=="external_primary"||item.volume.isEmpty()) "Almacenamiento interno/" else "${item.volume}/")+item.path.trimEnd('/')+"/"+item.name else item.path
                    "Nombre: ${item.name}\n\nRuta: $path\n\nTamaño: ${bytes?.let{android.text.format.Formatter.formatFileSize(context,it)} ?: "Desconocido"}\n\nResolución: ${item.width} × ${item.height}\n\nFecha: ${photoDate(item.date)} · ${photoTime(item.date)}"
                }
                dialog="details"
            }
        }
    }
    if(visible) Column(modifier.fillMaxWidth()) {
        if(more) {
            Column(Modifier.fillMaxWidth().background(Color(0xFF1C1C1E),RoundedCornerShape(topStart=22.dp,topEnd=22.dp)).heightIn(max=440.dp).verticalScroll(rememberScrollState()).padding(vertical=8.dp)) {
                (if(item.video) listOf("Añadir al álbum","Recortar vídeo","Renombrar","Detalles") else listOf("Añadir al álbum","Ajustar","Marca de agua protectora","Establecer como fondo de pantalla","Iniciar presentación de diapositivas","Renombrar","Google Lens","Detalles")).forEach { label ->
                    Row(Modifier.fillMaxWidth().clickable(enabled=!busy){openAction(label)}.heightIn(min=48.dp).padding(horizontal=24.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(label,color=Color.White,fontSize=15.sp,fontWeight=FontWeight.Normal,lineHeight=20.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(barColor).navigationBarsPadding().height(56.dp).padding(horizontal=12.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
            PhotoActionButton(Modifier,busy,R.drawable.photo_share,"Compartir",tint=idleIcon,action=share)
            PhotoActionButton(Modifier,busy,if(item.video)R.drawable.video_trim else R.drawable.photo_edit,if(item.video)"Recortar vídeo" else "Editar",tint=idleIcon){openAction(if(item.video)"Recortar vídeo" else "Ajustar")}
            PhotoActionButton(Modifier,busy,R.drawable.photo_favorite,if(favored)"Quitar de favoritos" else "Favorito",if(favored)Color(0xFF2979FF) else idleIcon) {
                runLocal {context.prefs.edit { p -> val favorites=p[Pref.favorites].orEmpty();p[Pref.favorites]=if(item.uri.toString() in favorites) favorites-item.uri.toString() else favorites+item.uri.toString() }}
            }
            PhotoActionButton(Modifier,busy || pending!=null,R.drawable.photo_delete,"Eliminar",tint=idleIcon){
                onMore(false)
                if(Build.VERSION.SDK_INT<30 || hasMediaManagement(context)) confirmDelete=true else remove(ownConfirmation=false)
            }
            PhotoActionButton(Modifier,busy,R.drawable.photo_more,"Más",if(more)Color(0xFF2979FF) else idleIcon){onMore(!more)}
        }
    }
    if(confirmDelete) {
        DeletePhotoConfirmation(onDismiss={confirmDelete=false},onConfirm={confirmDelete=false;remove(ownConfirmation=true)})
    }
    if(dialog.isNotEmpty()) {
        val title=when(dialog) {
            "album"->"Añadir al álbum";"rename"->"Renombrar";"wallpaper"->"Establecer como fondo de pantalla"
            "trim"->"Recortar vídeo";"adjust"->"Ajustar";"watermark"->"Marca de agua protectora";else->"Detalles"
        }
        val safeName=input.trim().isNotEmpty() && input.trim() !in listOf(".","..") && input.none{it=='/'||it=='\\'||it.isISOControl()}
        AlertDialog(onDismissRequest={dialog=""},title={Text(title)},text={
            Column(Modifier.heightIn(max=350.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                when(dialog) {
                    "album","rename","watermark" -> {
                        if(dialog=="album") {
                            Text("Se guardará una copia sin modificar la foto original.")
                            settings[Pref.albums].orEmpty().sorted().forEach { album ->
                                Text(album,Modifier.fillMaxWidth().clickable{input=album}.padding(vertical=7.dp),color=MaterialTheme.colorScheme.primary)
                            }
                        }
                        OutlinedTextField(value=input,onValueChange={input=it},label={Text(if(dialog=="watermark")"Texto de la marca" else "Nombre")},singleLine=true)
                    }
                    "wallpaper" -> Text("¿Usar esta foto como fondo de la pantalla de inicio?")
                    "adjust" -> {
                        Text("Gira la imagen y guarda una copia. La foto original no se modifica.")
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            IconButton({rotation=(rotation+270)%360}){Icon(Icons.Outlined.RotateLeft,"Girar a la izquierda")}
                            Text("$rotation°")
                            IconButton({rotation=(rotation+90)%360}){Icon(Icons.Outlined.RotateRight,"Girar a la derecha")}
                        }
                    }
                    "trim" -> {
                        Text("Selecciona el inicio y el final. Se guardará una copia del vídeo.")
                        Text("${durationLabel(trimRange.start.toLong())} – ${durationLabel(trimRange.endInclusive.toLong())}")
                        RangeSlider(value=trimRange,onValueChange={trimRange=it},valueRange=0f..item.duration.coerceAtLeast(1L).toFloat())
                    }
                    "details" -> Text(details)
                }
            }
        },confirmButton={
            TextButton(enabled=when(dialog){"album","rename"->safeName;"watermark"->input.isNotBlank();"trim"->trimRange.endInclusive-trimRange.start>=100f;else->true},onClick={
                val action=dialog;val value=input.trim();dialog=""
                when(action) {
                    "album" -> runLocal {copyToAlbum(context,item,value);context.prefs.edit{it[Pref.albums]=it[Pref.albums].orEmpty()+value};notice("Foto añadida al álbum")}
                    "rename" -> rename(value+item.name.substringAfterLast('.', "").let{if(it.isEmpty()||it==item.name)"" else ".$it"})
                    "wallpaper" -> runLocal {
                        withContext(Dispatchers.IO) {
                            val manager=WallpaperManager.getInstance(context)
                            check(manager.isWallpaperSupported && manager.isSetWallpaperAllowed){"No está permitido cambiar el fondo"}
                            val b=bitmap(context,item.uri,4096)
                            try{manager.setBitmap(b,null,true,WallpaperManager.FLAG_SYSTEM)}finally{b.recycle()}
                        };notice("Fondo de pantalla establecido")
                    }
                    "trim" -> runLocal {trimVideo(context,item,trimRange.start.toLong(),trimRange.endInclusive.toLong());notice("Copia del vídeo guardada en Galería")}
                    "adjust","watermark" -> runLocal {saveEditedPhoto(context,item,if(action=="adjust")rotation else 0,if(action=="watermark")value else "");notice("Copia guardada en Galería")}
                }
            }){Text(if(dialog=="details")"Cerrar" else if(dialog=="adjust"||dialog=="watermark"||dialog=="trim")"Guardar copia" else "Aceptar")}
        },dismissButton={if(dialog!="details")TextButton({dialog=""}){Text("Cancelar")}})
    }
}

@Composable
private fun PhotoActionButton(modifier:Modifier,busy:Boolean,@DrawableRes icon:Int,label:String,tint:Color=photoIconGray,action:()->Unit) {
    Box(modifier,contentAlignment=Alignment.Center) {
        IconButton(enabled=!busy,onClick=action) {
            Icon(painterResource(icon),label,tint=tint,modifier=Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun DeletePhotoConfirmation(count:Int=1,onDismiss:()->Unit,onConfirm:()->Unit) {
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Box(Modifier.fillMaxSize()) {
            // La ventana Dialog añade el oscurecimiento nativo y conserva la navegación Atrás.
            Box(Modifier.matchParentSize().clickable(
                interactionSource=remember { MutableInteractionSource() },
                indication=null,
                onClick=onDismiss
            ))
            Surface(
                modifier=Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(horizontal=22.dp,vertical=16.dp).widthIn(max=440.dp).fillMaxWidth(),
                shape=RoundedCornerShape(28.dp),
                color=Color(0xFF1E1E20),
                contentColor=Color.White
            ) {
                Column(Modifier.padding(horizontal=22.dp,vertical=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text("Eliminar",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(if(count==1)"¿Eliminar 1 elemento?" else "¿Eliminar $count elementos?",color=Color(0xFFA0A0A5),fontSize=15.sp,textAlign=TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        Button(onClick=onDismiss,modifier=Modifier.weight(1f).height(50.dp),
                            shape=RoundedCornerShape(50),
                            colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF343438),contentColor=Color(0xFFE5E5EA)),
                            contentPadding=PaddingValues(horizontal=8.dp)
                        ) { Text("Cancelar",fontSize=15.sp,fontWeight=FontWeight.Medium) }
                        Button(onClick=onConfirm,modifier=Modifier.weight(1f).height(50.dp),
                            shape=RoundedCornerShape(50),
                            colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF0A74E6),contentColor=Color.White),
                            contentPadding=PaddingValues(horizontal=8.dp)
                        ) { Text("Eliminar",fontSize=15.sp,fontWeight=FontWeight.Medium) }
                    }
                }
            }
        }
    }
}

private suspend fun saveEditedPhoto(context:Context,item:Medium,rotation:Int,watermark:String)=withContext(Dispatchers.IO) {
    val source=bitmap(context,item.uri,4096)
    var output=source
    try {
        if(rotation!=0) output=Bitmap.createBitmap(source,0,0,source.width,source.height,Matrix().apply{postRotate(rotation.toFloat())},true)
        if(watermark.isNotBlank()) {
            val copy=output.copy(Bitmap.Config.ARGB_8888,true)
            if(output!==source)output.recycle()
            output=copy
            val canvas=Canvas(output)
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=android.graphics.Color.WHITE;alpha=115;textSize=(minOf(output.width,output.height)/16f).coerceAtLeast(16f);setShadowLayer(2f,1f,1f,android.graphics.Color.BLACK)}
            canvas.save();canvas.rotate(-25f,output.width/2f,output.height/2f)
            val stepX=(paint.measureText(watermark)+paint.textSize*3).coerceAtLeast(1f)
            val stepY=(paint.textSize*4).toInt().coerceAtLeast(1)
            for(y in -output.height/2..output.height*3/2 step stepY) {
                var x=-output.width/2f
                while(x<output.width*1.5f){canvas.drawText(watermark,x,y.toFloat(),paint);x+=stepX}
            }
            canvas.restore()
        }
        saveMedia(context,"Galeria_${System.currentTimeMillis()}.jpg","image/jpeg","Galería"){check(output.compress(Bitmap.CompressFormat.JPEG,95,it))}
    }finally{if(output!==source)output.recycle();source.recycle()}
}

private fun openLens(context:Context,item:Medium):Boolean {
    fun intent(pkg:String)=Intent(Intent.ACTION_SEND).apply {
        setPackage(pkg);type=item.mime.ifBlank{"image/*"};putExtra(Intent.EXTRA_STREAM,item.uri)
        clipData=ClipData.newRawUri(item.name,item.uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        val lens=intent("com.google.ar.lens")
        val google=intent("com.google.android.googlequicksearchbox")
        val candidate=context.packageManager.queryIntentActivities(lens,0).firstOrNull()?.let{lens.setClassName(it.activityInfo.packageName,it.activityInfo.name)}
            ?:context.packageManager.queryIntentActivities(google,0).firstOrNull{it.activityInfo.name.contains("lens",true)||it.loadLabel(context.packageManager).contains("Lens",true)}?.let{google.setClassName(it.activityInfo.packageName,it.activityInfo.name)}
        if(candidate==null) false else {context.startActivity(candidate);true}
    }catch(_:Exception){false}
}
