package com.galeria.plus

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import coil.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val selectionBlue=Color(0xFF0A74E6)

@Composable
internal fun MultiSelectionScreen(source:List<Medium>,initial:Uri?,cols:Int,loader:ImageLoader,settings:Preferences,onClose:()->Unit,onChanged:()->Unit,collageSource:List<Medium> = source) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val dark=MaterialTheme.colorScheme.background==Color.Black
    val foreground=if(dark)Color(0xFFE5E5EA) else Color(0xFF252528)
    var selected by remember { mutableStateOf(initial?.let{setOf(it)} ?: emptySet()) }
    var recent by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var albumName by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var collageOpen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var directlyRemoved by remember { mutableStateOf(false) }
    var legacyQueue by remember { mutableStateOf<List<Medium>>(emptyList()) }
    var legacyAuthorized by remember { mutableStateOf<Uri?>(null) }
    var legacyRemoved by remember { mutableIntStateOf(0) }
    val visible by rememberComputedState(source,source,recent) { withContext(Dispatchers.IO){if(recent)source.filter{!it.day.isBefore(LocalDate.now().minusDays(29))} else source} }
    val chosen=remember(source,selected){source.filter{it.uri in selected}}
    val locked=busy || pending
    if(collageOpen) {
        CollageFlow(collageSource,cols,loader,onClose={collageOpen=false},onSaved=onChanged,initial=chosen)
        return
    }
    fun toggle(items:List<Medium>) {
        if(locked)return
        val ids=items.map{it.uri}.toSet()
        selected=if(ids.all{it in selected})selected-ids else selected+ids
    }
    fun work(action:suspend ()->Unit) {
        if(locked)return
        busy=true
        scope.launch {
            try{action()}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){notice="No se pudo completar la operación"}
            finally{busy=false}
        }
    }
    val resultLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        pending=false
        if(legacyQueue.isNotEmpty()) {
            if(result.resultCode==Activity.RESULT_OK) legacyAuthorized=legacyQueue.first().uri
            else {legacyQueue=emptyList();busy=false;if(legacyRemoved>0)onChanged()}
        } else {
            if(result.resultCode==Activity.RESULT_OK || directlyRemoved)onChanged()
            directlyRemoved=false
        }
    }
    // Android 10 necesita autorización recuperable por archivo ajeno.
    LaunchedEffect(legacyQueue,pending) {
        if(legacyQueue.isEmpty() || pending)return@LaunchedEffect
        val item=legacyQueue.first()
        try {
            val removed=withContext(Dispatchers.IO){context.contentResolver.delete(item.uri,null,null)}
            check(removed>0)
            legacyRemoved++;legacyAuthorized=null;legacyQueue=legacyQueue.drop(1)
            if(legacyQueue.isEmpty()){busy=false;onChanged()}
        } catch(e:SecurityException) {
            if(Build.VERSION.SDK_INT>=29 && e is RecoverableSecurityException && legacyAuthorized!=item.uri) {
                try {
                    pending=true
                    resultLauncher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                } catch(_:Exception) {
                    pending=false;legacyQueue=emptyList();busy=false
                    if(legacyRemoved>0)onChanged() else notice="No se pudo autorizar la eliminación"
                }
            } else {legacyQueue=emptyList();busy=false;if(legacyRemoved>0)onChanged() else notice="No hay permiso para eliminar"}
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){legacyQueue=emptyList();busy=false;if(legacyRemoved>0)onChanged() else notice="No se pudo eliminar"}
    }
    fun remove(confirmedInApp:Boolean=false) {
        if(locked || chosen.isEmpty())return
        if(Build.VERSION.SDK_INT>=30) {
            if(chosen.size>2000) {notice="Selecciona como máximo 2000 elementos por eliminación.";return}
            work {
                if(!confirmedInApp && hasMediaManagement(context)) {dialog="delete";return@work}
                if(confirmedInApp && !hasMediaManagement(context)) {notice="El permiso de gestión ha cambiado. Vuelve a pulsar Eliminar.";return@work}
                if(chosen.any{it.trashed} && chosen.any{!it.trashed}) {
                    notice="Selecciona elementos de la papelera o de la galería, no ambos.";return@work
                }
                val remaining=if(confirmedInApp) withContext(Dispatchers.IO) {
                    chosen.filterNot{tryTrashDirectly(context,it)}
                } else chosen
                directlyRemoved=remaining.size<chosen.size
                if(remaining.isEmpty()){directlyRemoved=false;onChanged();return@work}
                if(confirmedInApp && !hasMediaManagement(context)) {
                    if(directlyRemoved){directlyRemoved=false;onChanged()}
                    else notice="El permiso de gestión ha cambiado. Vuelve a pulsar Eliminar."
                    return@work
                }
                try {
                    val uris=remaining.map{it.uri}
                    val request=if(remaining.all{it.trashed}) MediaStore.createDeleteRequest(context.contentResolver,uris)
                    else MediaStore.createTrashRequest(context.contentResolver,uris,true)
                    pending=true
                    resultLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } catch(_:Exception){
                    pending=false
                    if(directlyRemoved){directlyRemoved=false;onChanged()} else notice="No se pudo solicitar la eliminación"
                }
            }
        } else {
            busy=true;legacyRemoved=0;legacyAuthorized=null;legacyQueue=chosen
        }
    }
    BackHandler { if(!locked)onClose() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onClose,enabled=!locked){Icon(Icons.Default.Close,"Salir de selección",tint=foreground)}
            Text(if(chosen.size==1)"1 elemento seleccionado" else "${chosen.size} elementos seleccionados",modifier=Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center,color=foreground)
            IconButton(onClick={toggle(visible)},enabled=!locked&&visible.isNotEmpty()){
                Icon(Icons.Default.Checklist,if(visible.isNotEmpty()&&visible.all{it.uri in selected})"Deseleccionar lista" else "Seleccionar lista",tint=foreground)
            }
        }
        HorizontalDivider(thickness=.5.dp,color=MaterialTheme.colorScheme.surface)
        Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=9.dp).clip(RoundedCornerShape(16.dp))
            .background(if(dark)Color(0xFF1F1F1F) else Color(0xFFE9E9EB)).padding(4.dp),verticalAlignment=Alignment.CenterVertically) {
            listOf("Todos","Reciente").forEachIndexed { i,label ->
                val active=recent==(i==1)
                Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(12.dp))
                    .background(if(active)if(dark)Color(0xFF3A3A3C) else Color.White else Color.Transparent)
                    .clickable(enabled=!locked){recent=i==1},contentAlignment=Alignment.Center) {
                    Text(label,fontSize=14.sp,color=foreground)
                }
            }
        }
        PhotoGrid(visible,cols,loader,bottom=8,selected=selected,selecting=true,modifier=Modifier.weight(1f),onDayToggle=::toggle,onClick={toggle(listOf(it))})
        Row(Modifier.fillMaxWidth().background(if(dark)Color(0xFF141416) else Color(0xFFF4F4F5)).padding(horizontal=8.dp,vertical=6.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
            SelectionAction(Modifier.weight(1f),R.drawable.photo_share,"Enviar",foreground,chosen.isNotEmpty()&&!locked) {
                try{shareSelection(context,chosen)}catch(_:Exception){notice="No se pudo compartir la selección"}
            }
            SelectionAction(Modifier.weight(1f),R.drawable.selection_flower,"Creatividad",foreground,chosen.isNotEmpty()&&!locked) {dialog="create"}
            SelectionAction(Modifier.weight(1f),R.drawable.selection_album,"Añadir al álbum",foreground,chosen.isNotEmpty()&&!locked) {albumName="";dialog="album"}
            SelectionAction(Modifier.weight(1f),R.drawable.photo_delete,"Eliminar",foreground,chosen.isNotEmpty()&&!locked) {
                if(hasMediaManagement(context) || Build.VERSION.SDK_INT<29)dialog="delete" else remove()
            }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth(),color=selectionBlue)
    }
    if(dialog=="delete") DeletePhotoConfirmation(chosen.size,chosen.all{it.trashed},{dialog=""},{dialog="";remove(confirmedInApp=true)})
    if(dialog=="album") {
        val safe=albumName.trim().isNotBlank() && albumName.trim() !in listOf(".","..") && albumName.none{it=='/'||it=='\\'||it.isISOControl()}
        AlertDialog(onDismissRequest={dialog=""},title={Text("Añadir al álbum")},text={
            Column(Modifier.heightIn(max=320.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Se guardará una copia de los elementos seleccionados.")
                settings[Pref.albums].orEmpty().sorted().forEach { name ->
                    Text(name,modifier=Modifier.fillMaxWidth().clickable{albumName=name}.padding(vertical=8.dp),color=MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(albumName,{albumName=it},label={Text("Nombre del álbum")},singleLine=true)
            }
        },confirmButton={TextButton(enabled=safe,onClick={
            val name=albumName.trim();dialog=""
            work {chosen.forEach{copyToAlbum(context,it,name)};context.prefs.edit{it[Pref.albums]=it[Pref.albums].orEmpty()+name};onChanged()}
        }){Text("Añadir")}},dismissButton={TextButton({dialog=""}){Text("Cancelar")}})
    }
    if(dialog=="create") AlertDialog(onDismissRequest={dialog=""},title={Text("Creatividad")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Selecciona solo fotos para crear un collage o un clip.")
            TextButton(enabled=chosen.size in 1..6 && chosen.none{it.video},onClick={
                dialog="";collageOpen=true
            }){Text("Collage (1–6 fotos)")}
            TextButton(enabled=chosen.size in 1..30 && chosen.none{it.video},onClick={
                dialog="";work {createClip(context,chosen,settings[Pref.seconds]?:3);onChanged()}
            }){Text("Clip (1–30 fotos)")}
        }
    },confirmButton={TextButton({dialog=""}){Text("Cerrar")}})
    if(notice.isNotEmpty()) AlertDialog(onDismissRequest={notice=""},text={Text(notice)},confirmButton={TextButton({notice=""}){Text("Aceptar")}})
}

@Composable private fun SelectionAction(modifier:Modifier,icon:Int,label:String,tint:Color,enabled:Boolean,click:()->Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled=enabled,onClick=click).padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
        val color=tint.copy(alpha=if(enabled)1f else .35f)
        Icon(painterResource(icon),label,tint=color,modifier=Modifier.size(24.dp))
        Text(label,color=color,fontSize=11.sp,textAlign=TextAlign.Center,maxLines=2,lineHeight=13.sp)
    }
}

private fun shareSelection(context:Context,items:List<Medium>) {
    if(items.isEmpty())return
    val uris=ArrayList(items.map{it.uri})
    val mime=when{items.all{it.video}->"video/*";items.none{it.video}->"image/*";else->"*/*"}
    val clip=ClipData.newUri(context.contentResolver,"Elementos seleccionados",uris.first())
    uris.drop(1).forEach{clip.addItem(ClipData.Item(it))}
    val intent=Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type=mime;putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);clipData=clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent,"Enviar"))
}
