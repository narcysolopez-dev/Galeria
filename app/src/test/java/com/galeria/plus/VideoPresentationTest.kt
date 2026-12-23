package com.galeria.plus

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class VideoPresentationTest {
    @Test fun countLabels(){
        assertEquals("0 vídeos",videoCountLabel(0,0))
        assertEquals("1 vídeo",videoCountLabel(1,1))
        assertEquals("22 vídeos",videoCountLabel(22,22))
        assertEquals("7 de 22 vídeos",videoCountLabel(7,22))
    }
    @Test fun sizeLabels(){
        assertEquals("—",videoSizeLabel(-1))
        assertEquals("0 B",videoSizeLabel(0))
        assertEquals("12,4 MB",videoSizeLabel(12_400_000))
        assertEquals("1,5 GB",videoSizeLabel(1_500_000_000))
    }
    @Test fun creationDateIncludesYear(){
        assertEquals("19 de Dic. de 2024",videoDateLabel(LocalDate.of(2024,12,19)))
    }
    @Test fun scrollDirection(){
        val top=VideoScrollPosition(0,0,false)
        val first=VideoScrollPosition(0,90,true)
        val second=VideoScrollPosition(4,12,true)
        assertFalse(videoPillVisible(top,first,true))
        assertFalse(videoPillVisible(first,second,true))
        assertTrue(videoPillVisible(second,first,false))
        assertTrue(videoPillVisible(first,top,false))
        assertFalse(videoPillVisible(second,second,false))
    }
}