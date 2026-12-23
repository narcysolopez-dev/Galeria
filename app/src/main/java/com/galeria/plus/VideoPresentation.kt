package com.galeria.plus

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal data class VideoScrollPosition(val index:Int,val offset:Int,val canScrollBack:Boolean)

internal fun videoPillVisible(previous:VideoScrollPosition?,current:VideoScrollPosition,visible:Boolean):Boolean {
    if(!current.canScrollBack || (current.index==0 && current.offset==0))return true
    if(previous==null)return visible
    if(current.index!=previous.index)return current.index<previous.index
    if(current.offset!=previous.offset)return current.offset<previous.offset
    return visible
}

internal fun videoCountLabel(visible:Int,total:Int):String =
    if(visible<total) "$visible de $total vídeos" else if(visible==1) "1 vídeo" else "$visible vídeos"

internal fun videoDateLabel(day:LocalDate):String {
    val month=day.month.getDisplayName(TextStyle.SHORT,Locale("es")).trimEnd('.').replaceFirstChar{it.uppercase()}
    return "${day.dayOfMonth} de $month. de ${day.year}"
}

internal fun videoSizeLabel(bytes:Long):String {
    if(bytes<0)return "—"
    if(bytes<1000)return "$bytes B"
    val units=listOf("KB","MB","GB","TB","PB","EB")
    var value=bytes.toDouble()/1000
    var index=0
    while(value>=1000 && index<units.lastIndex){value/=1000;index++}
    return String.format(Locale("es"),"%.1f %s",value,units[index])
}
