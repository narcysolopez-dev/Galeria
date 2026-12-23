package com.galeria.plus
import org.junit.Assert.*
import org.junit.Test
class ImageEditModelTest {
    @Test fun toolsInOrder(){assertEquals(listOf("Modo belleza","Cortar","Filtro","Ajustar","Cielo","Borrar","Calcomanía","Garabato","Texto","Marco","Mosaico"),EditTool.entries.map{it.label})}
    @Test fun cropRatiosFit(){ for(w in listOf(400,720,1920))for(h in listOf(400,1080,2500))for((_,ratio) in editRatios){
        val (cw,ch)=cropDimensions(w,h,ratio,.6f,.9f)
        assertTrue(cw in 1..w && ch in 1..h)
        if(ratio>0)assertEquals(ratio,cw.toFloat()/ch,.02f)
    }}
    @Test fun customCropAndLimits(){assertEquals(500 to 250,cropDimensions(1000,500,-1f,.5f,.5f));assertEquals(EditPoint(0f,1f),normalized(EditPoint(-1f,2f)))}
    @Test fun categoriesAndPatterns(){assertEquals(10,filterGroups.size);assertEquals(10,mosaicNames.size);assertEquals(6,skyNames.size);assertEquals(13,editRatios.size);assertEquals("Ninguno",filterNames.first())}
}