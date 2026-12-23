package com.galeria.plus

import kotlin.math.*

internal enum class EditTool(val label:String,val glyph:String) {
    BEAUTY("Modo belleza","✧"), CROP("Cortar","⌗"), FILTER("Filtro","◉"), ADJUST("Ajustar","☷"),
    SKY("Cielo","☁"), ERASE("Borrar","▱"), STICKER("Calcomanía","☆"), DRAW("Garabato","✎"),
    TEXT("Texto","T"), FRAME("Marco","□"), MOSAIC("Mosaico","▦")
}
internal data class EditPoint(val x:Float,val y:Float)
internal data class EditStroke(val points:List<EditPoint>,val color:Int,val width:Float,val shape:Int=0,val pattern:Int=0)
internal data class EditLayer(val id:Int,val value:String,val style:Int=0,val sticker:Boolean=false,val x:Float=.5f,val y:Float=.5f,val scale:Float=1f,val angle:Float=0f,val color:Int=-1)
internal data class EditOp(
    val tool:EditTool, val values:Map<String,Float> = emptyMap(), val choice:Int=0,
    val amount:Float=0f,val angle:Float=0f,val turns:Int=0,val mirror:Boolean=false,
    val ratio:Float=0f,val cropW:Float=1f,val cropH:Float=1f,val cropX:Float=.5f,val cropY:Float=.5f,
    val strokes:List<EditStroke> = emptyList(),val layers:List<EditLayer> = emptyList(),val color:Int=-1
)
internal val editRatios=listOf("Personalizar" to -1f,"Original" to 0f,"Pantalla completa" to 9f/20f,"1:1" to 1f,"3:4" to .75f,"4:3" to 4f/3f,"16:9" to 16f/9f,"9:16" to 9f/16f,"2:3" to 2f/3f,"3:2" to 1.5f,"18:9" to 2f,"9:18" to .5f,"2.39:1" to 2.39f)
internal val frameRatios=editRatios.filter{it.first in listOf("1:1","3:4","4:3","16:9","9:16","2:3","3:2")}+("Película" to 2.39f)
internal val beautyNames=listOf("Suavizado de piel","Iluminar","Contraste facial","Calidez")
internal val adjustNames=listOf("Brillo","Exposición","Contraste","Saturación","Nitidez","Calidez","Matiz","Luces","Sombras","Viñeta","Grano")
internal val skyNames=listOf("Atardecer","Nublado","Azul despejado","Estrellado","Aurora","Nubes rosas")
internal val mosaicNames=listOf("Desenfoque","Degradado","Semitono cian","Corazones","Puntos verdes","Triángulos rosas","Otoño","Confeti oscuro","Puntos rosas","Confeti azul/coral")
internal val textTemplates=listOf("Introducir texto","YE","HI","BYE","HERE","HOLIDAYS","FIND HAPPINESS","HELLO WORLD 2021","PERFECT 2021 HOLIDAYS","HELLO SPRING")
internal val filterGroups=linkedMapOf(
    "Popular" to listOf("Ninguno","Resplandor","Blues","Agave","Polvo","Perla","Armada"),
    "Clásico" to listOf("Ninguno","Vintage","Sepia","Mate"),"Retrato" to listOf("Ninguno","Perla","Suave","Rosado"),
    "Comida" to listOf("Ninguno","Miel","Cálido","Delicia"),"Película" to listOf("Ninguno","Cine","Polvo","Retro"),
    "Viajes" to listOf("Ninguno","Agave","Océano","Arena"),"Noche" to listOf("Ninguno","Armada","Neón","Luna"),
    "Vívido" to listOf("Ninguno","Vibrante","Sol","Verde"),"B/N" to listOf("Ninguno","Mono","Noir","Plata"),
    "Fresco" to listOf("Ninguno","Blues","Menta","Brisa"))
internal val filterNames=filterGroups.values.flatten().distinct()
internal val stickerGroups=linkedMapOf("◷" to emptyList(),"Pastel" to listOf("Corazón","Estrella","Flor","Brillo"),"Moños" to listOf("Moño","Lazo"),"Naturaleza" to listOf("Hoja","Flor","Sol","Nube"),"Corona" to listOf("Corona","Estrella"),"Animales" to listOf("Gato","Conejo","Oso"),"Frutas" to listOf("Cereza","Limón","Sandía"))
internal fun cropDimensions(w:Int,h:Int,ratio:Float,cw:Float,ch:Float):Pair<Int,Int>{
    if(ratio<0f)return (w*cw.coerceIn(.1f,1f)).toInt().coerceAtLeast(1) to (h*ch.coerceIn(.1f,1f)).toInt().coerceAtLeast(1)
    val r=if(ratio==0f)w.toFloat()/h else ratio
    return if(w.toFloat()/h>r)(h*r).toInt().coerceAtLeast(1) to h else w to (w/r).toInt().coerceAtLeast(1)
}
internal fun normalized(p:EditPoint)=EditPoint(p.x.coerceIn(0f,1f),p.y.coerceIn(0f,1f))
internal fun editDefaults(tool:EditTool)=EditOp(tool,amount=when(tool){EditTool.FILTER,EditTool.SKY->.8f;EditTool.FRAME->.045f;else->0f},ratio=if(tool==EditTool.FRAME)1f else 0f)
