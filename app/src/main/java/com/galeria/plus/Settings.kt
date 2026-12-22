package com.galeria.plus

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsScreen(settings:Preferences,back:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var dialog by remember{mutableStateOf("")}
    fun <T> set(key:Preferences.Key<T>,value:T){scope.launch{context.prefs.edit{it[key]=value}}}
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopAppBar(title={Text("Ajustes")},navigationIcon={IconButton(back){Icon(Icons.Default.ArrowBack,"Volver")}},colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            SectionCard { ChoiceRow("Tema",settings[Pref.theme]?:"Automático"){dialog="Tema"} }
            Heading("SELECCIONES DE LA GALERÍA")
            SectionCard { SwitchRow("Seleccionar mejor foto",settings[Pref.best]?:false){set(Pref.best,it)} }
            Heading("EXPLORAR")
            SectionCard {
                ChoiceRow("Mostrar cada diapositiva durante","${settings[Pref.seconds]?:3} segundos"){dialog="Duración"}
                HorizontalDivider(Modifier.padding(horizontal=14.dp),color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.15f))
                SwitchRow("Bucle todas las diapositivas",settings[Pref.loop]?:false){set(Pref.loop,it)}
            }
            Heading("ENVIAR")
            SectionCard { SwitchRow("Convertir a HEIF antes de enviar",settings[Pref.heif]?:false){set(Pref.heif,it)} }
        }
    }
    if(dialog.isNotEmpty()) {
        val theme=dialog=="Tema";val options=if(theme)listOf("Automático","Oscuro","Claro")else listOf("1 segundo","2 segundos","3 segundos","5 segundos","10 segundos")
        AlertDialog(onDismissRequest={dialog=""},title={Text(if(theme)"Tema" else "Mostrar cada diapositiva durante")},text={Column{options.forEach{label->
            val checked=if(theme)label==(settings[Pref.theme]?:"Automático")else label.substringBefore(" ").toInt()==(settings[Pref.seconds]?:3)
            val choose={if(theme)set(Pref.theme,label)else set(Pref.seconds,label.substringBefore(" ").toInt());dialog=""}
            Row(Modifier.fillMaxWidth().clickable(onClick=choose),verticalAlignment=Alignment.CenterVertically){RadioButton(checked,onClick=choose);Text(label)}
        }}},confirmButton={TextButton({dialog=""}){Text("Cancelar")}})
    }
}
@Composable private fun Heading(text:String){Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(start=4.dp,top=10.dp))}
@Composable private fun SectionCard(content:@Composable ColumnScope.()->Unit){Surface(shape=RoundedCornerShape(15.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth(),content=content)}}
@Composable private fun SwitchRow(title:String,checked:Boolean,change:(Boolean)->Unit){Row(Modifier.fillMaxWidth().clickable{change(!checked)}.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Text(title,Modifier.weight(1f));Switch(checked,change)}}
@Composable private fun ChoiceRow(title:String,value:String,click:()->Unit){Row(Modifier.fillMaxWidth().clickable(onClick=click).padding(16.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(title);Text(value,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)};Icon(Icons.Default.KeyboardArrowRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)}}
