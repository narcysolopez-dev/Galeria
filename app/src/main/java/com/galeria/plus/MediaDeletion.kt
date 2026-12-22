package com.galeria.plus

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal fun hasMediaManagement(context:Context):Boolean =
    Build.VERSION.SDK_INT>=31 && MediaStore.canManageMedia(context)

internal fun openMediaManagement(context:Context):Boolean {
    if(Build.VERSION.SDK_INT<31)return false
    for(intent in listOf(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA,Uri.parse("package:"+context.packageName)),
        Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA))) {
        try { context.startActivity(intent);return true } catch(_:Exception){}
    }
    return false
}

internal fun ensureMediaManagement(context:Context):Boolean {
    if(Build.VERSION.SDK_INT<31 || hasMediaManagement(context))return true
    Toast.makeText(context,"Activa el permiso de gestión multimedia para eliminar con una sola confirmación. Después, vuelve a Galería.",Toast.LENGTH_LONG).show()
    openMediaManagement(context)
    return false
}

// MANAGE_MEDIA permite solicitudes silenciosas, pero no concede escritura directa
// sobre medios ajenos. El llamador solicita solo los URI rechazados.
internal fun tryTrashDirectly(context:Context,item:Medium):Boolean {
    if(!hasMediaManagement(context))return false
    return try {
        if(item.trashed) context.contentResolver.delete(item.uri,null,null)>0
        else context.contentResolver.update(item.uri,ContentValues().apply {
            put(MediaStore.MediaColumns.IS_TRASHED,1)
        },null,null)>0
    } catch(_:SecurityException){false}
      catch(_:IllegalArgumentException){false}
      catch(_:UnsupportedOperationException){false}
}

@Composable internal fun DeletePhotoConfirmation(count:Int,permanent:Boolean,onDismiss:()->Unit,onConfirm:()->Unit) {
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal=18.dp,vertical=20.dp),contentAlignment=Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().clickable(interactionSource=remember { MutableInteractionSource() },indication=null,onClick=onDismiss))
            Surface(color=Color(0xFF202124),shape=RoundedCornerShape(28.dp),modifier=Modifier.widthIn(max=420.dp).fillMaxWidth()) {
                Column(Modifier.padding(horizontal=22.dp,vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(18.dp)) {
                    Text("Eliminar",fontSize=18.sp,fontWeight=FontWeight.Medium,color=Color.White)
                    Text(if(count==1)"¿Eliminar 1 elemento?" else "¿Eliminar $count elementos?",fontSize=15.sp,color=Color(0xFFA0A0A5),textAlign=TextAlign.Center)
                    if(permanent) Text("Se eliminará de forma definitiva.",fontSize=13.sp,color=Color(0xFFA0A0A5))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Button(onClick=onDismiss,modifier=Modifier.weight(1f).height(50.dp),shape=RoundedCornerShape(50),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF343438),contentColor=Color(0xFFE5E5EA))) {Text("Cancelar",fontSize=15.sp)}
                        Button(onClick=onConfirm,modifier=Modifier.weight(1f).height(50.dp),shape=RoundedCornerShape(50),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF0A74E6),contentColor=Color.White)) {Text("Eliminar",fontSize=15.sp)}
                    }
                }
            }
        }
    }
}
