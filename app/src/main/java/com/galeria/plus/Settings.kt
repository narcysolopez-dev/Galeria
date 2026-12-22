package com.galeria.plus

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.launch

private val settingsBlue = Color(0xFF2979FF)
private val sectionGray = Color(0xFF8E8E93)

@Composable fun SettingsScreen(settings:Preferences,back:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val lifecycleOwner=LocalLifecycleOwner.current
    var mediaManagement by remember { mutableStateOf(hasMediaManagement(context)) }
    DisposableEffect(lifecycleOwner,context) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_RESUME) mediaManagement=hasMediaManagement(context) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun openMediaManagement() {
        if(Build.VERSION.SDK_INT<31) return
        val action=Settings.ACTION_REQUEST_MANAGE_MEDIA
        try { context.startActivity(Intent(action,Uri.parse("package:${context.packageName}"))) }
        catch(_:android.content.ActivityNotFoundException) {
            try { context.startActivity(Intent(action)) }
            catch(_:android.content.ActivityNotFoundException) { Toast.makeText(context,"Este dispositivo no permite gestionar el permiso desde Ajustes",Toast.LENGTH_LONG).show() }
        }
    }
    var dialog by rememberSaveable { mutableStateOf("") }
    val dark=MaterialTheme.colorScheme.background==Color.Black
    val line=if(dark) Color(0xFF1F1F1F) else Color(0xFFE5E5E5)
    fun <T> set(key:Preferences.Key<T>,value:T){scope.launch{context.prefs.edit{it[key]=value}}}

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(back){ Icon(Icons.AutoMirrored.Filled.ArrowBack,"Volver") }
            Text("Galería",fontSize=21.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=8.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Heading("APARIENCIA")
            ChoiceRow("Tema",themeLabel(settings[Pref.theme])) { dialog="Tema" }
            Rule(line)
            Heading("SELECCIONES DE LA GALERÍA")
            SwitchRow("Seleccionar mejor foto",settings[Pref.best]?:false,dark){set(Pref.best,it)}
            Rule(line)
            if(Build.VERSION.SDK_INT>=31) {
                ChoiceRow("Eliminar sin confirmación del sistema",if(mediaManagement)"Activado" else "Desactivado",::openMediaManagement)
                Text(if(mediaManagement)"Se mostrará la confirmación de Galería." else "Activa el permiso de administración de medios para confirmar solo en Galería.",
                    color=sectionGray,fontSize=12.sp,modifier=Modifier.padding(start=20.dp,end=20.dp,bottom=12.dp))
                Rule(line)
            }
            Heading("EXPLORAR")
            ChoiceRow("Mostrar cada diapositiva durante","${settings[Pref.seconds]?:3} segundos"){dialog="Duración"}
            Rule(line)
            SwitchRow("Bucle todas las diapositivas",settings[Pref.loop]?:false,dark){set(Pref.loop,it)}
            Rule(line)
            Heading("ENVIAR")
            SwitchRow("Convertir a HEIF antes de enviar",settings[Pref.heif]?:false,dark){set(Pref.heif,it)}
            Rule(line)
        }
    }
    if(dialog.isNotEmpty()) {
        val theme=dialog=="Tema"
        val options=if(theme) listOf("system" to "Automático","dark" to "Oscuro","light" to "Claro")
            else listOf(1,2,3,5,10).map { it.toString() to if(it==1) "1 segundo" else "$it segundos" }
        val current=if(theme) themeMode(settings[Pref.theme]) else (settings[Pref.seconds]?:3).toString()
        Dialog(onDismissRequest={dialog=""}) {
            Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.widthIn(max=340.dp)) {
                Column(Modifier.padding(vertical=12.dp)) {
                    Text(if(theme)"Tema" else "Duración de diapositivas",fontWeight=FontWeight.Medium,fontSize=17.sp,modifier=Modifier.padding(horizontal=20.dp,vertical=8.dp))
                    options.forEach { (value,label) ->
                        val chosen=value==current
                        val select={if(theme)set(Pref.theme,value) else set(Pref.seconds,value.toInt()); dialog=""}
                        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).selectable(chosen,role=Role.RadioButton,onClick=select).padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(label,modifier=Modifier.weight(1f),color=if(chosen)settingsBlue else MaterialTheme.colorScheme.onSurface,fontSize=15.sp)
                            if(chosen) Box(Modifier.size(18.dp).border(2.dp,settingsBlue,CircleShape),contentAlignment=Alignment.Center){Box(Modifier.size(8.dp).background(settingsBlue,CircleShape))}
                            else Box(Modifier.size(18.dp).border(1.dp,sectionGray,CircleShape))
                        }
                    }
                    TextButton({dialog=""},modifier=Modifier.align(Alignment.End).padding(end=8.dp)){Text("Cancelar")}
                }
            }
        }
    }
}
@Composable private fun Heading(text:String) {
    Text(text,color=sectionGray,fontSize=12.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=20.dp,end=20.dp,top=24.dp,bottom=7.dp))
}
@Composable private fun Rule(color:Color) { HorizontalDivider(Modifier.fillMaxWidth(),thickness=0.5.dp,color=color) }

@Composable private fun SwitchRow(title:String,checked:Boolean,dark:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=58.dp).toggleable(value=checked,role=Role.Switch,onValueChange=change).padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f).padding(end=16.dp),fontSize=15.sp)
        val x by animateDpAsState(if(checked)20.dp else 3.dp,label="switch")
        Box(Modifier.width(44.dp).height(26.dp).background(if(checked)settingsBlue else if(dark)Color(0xFF3B3B3E) else Color(0xFFC5C5CA),CircleShape)) {
            Box(Modifier.align(Alignment.CenterStart).offset(x=x).size(21.dp).background(Color.White,CircleShape))
        }
    }
}
@Composable private fun ChoiceRow(title:String,value:String,click:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=58.dp).clickable(onClick=click).padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f).padding(end=8.dp),fontSize=15.sp)
        Text(value,color=sectionGray,fontSize=14.sp,modifier=Modifier.padding(end=5.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,tint=sectionGray,modifier=Modifier.size(20.dp))
    }
}
