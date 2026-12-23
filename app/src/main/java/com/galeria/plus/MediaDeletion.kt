package com.galeria.plus

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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

@Composable internal fun MediaManagementPrompt(onAllow:()->Unit,onDecline:()->Unit) {
    Dialog(onDismissRequest=onDecline,properties=DialogProperties(dismissOnClickOutside=false)) {
        Surface(color=Color(0xFF303134),shape=RoundedCornerShape(6.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Icon(Icons.Default.PhotoLibrary,contentDescription=null,tint=Color(0xFFF2B8B5),modifier=Modifier.size(30.dp))
                Spacer(Modifier.height(10.dp))
                Text("Gestión multimedia de Galería",color=Color(0xFFF2B8B5),fontSize=12.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(buildAnnotatedString {
                    append("¿Quieres permitir que ")
                    withStyle(SpanStyle(fontWeight=FontWeight.Bold)) { append("Galería") }
                    append(" administre y elimine fotos sin pedir confirmación adicional?")
                },color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center,lineHeight=22.sp)
                Spacer(Modifier.height(24.dp))
                val permissionColors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFADAD8),contentColor=Color(0xFF1F1F1F))
                Button(onClick=onAllow,modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),
                    shape=RoundedCornerShape(6.dp),colors=permissionColors) {
                    Text("PERMITIR",fontSize=14.sp,fontWeight=FontWeight.Medium)
                }
                Spacer(Modifier.height(4.dp))
                Button(onClick=onDecline,modifier=Modifier.fillMaxWidth().heightIn(min=52.dp),
                    shape=RoundedCornerShape(6.dp),colors=permissionColors) {
                    Text("NO PERMITIR",fontSize=14.sp,fontWeight=FontWeight.Medium)
                }
            }
        }
    }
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
