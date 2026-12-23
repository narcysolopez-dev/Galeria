package com.galeria.plus

/** Preferir un fotograma posterior a la apertura y nunca rebasar la duración conocida. */
internal fun videoCoverTimes(durationMs:Long):List<Long> {
    if(durationMs<=0L)return listOf(2000L,500L,50L)
    val end=(durationMs-1L).coerceAtLeast(0L)
    val first=if(durationMs<=2000L)durationMs/2 else 2000L
    return listOf(first,durationMs/20,durationMs/10,durationMs/2)
        .map{it.coerceIn(if(end>0)1L else 0L,end)}.distinct()
}

/** Solo rechazar un cuadro casi uniforme negro; respetar una escena oscura con detalle. */
internal fun isBlackCover(samples:IntArray):Boolean {
    if(samples.isEmpty())return true
    var dark=0
    var sum=0L
    for(color in samples){
        val brightest=maxOf((color ushr 16) and 255,(color ushr 8) and 255,color and 255)
        if(brightest<=18)dark++
        sum+=brightest
    }
    return dark*100L>=samples.size*95L && sum<=samples.size*12L
}
