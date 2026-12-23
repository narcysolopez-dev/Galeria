package com.galeria.plus

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CollageLayoutTest {
    @Test fun allTemplatesHaveExactlyOneNonOverlappingCellPerPhoto() {
        val date=LocalDate.of(2026,12,22)
        for(n in 1..6) for(mode in CollageMode.entries) {
            val count=when(mode){CollageMode.POSTER->posterNames.size;CollageMode.DESIGN->designNames.size;CollageMode.FILM->filmNames.size}
            for(template in 0 until count) for((_,ratio) in collageRatios) for(margin in 0..2) {
                val layout=buildCollageLayout(mode,template,n,ratio,margin,date)
                assertEquals(n,layout.cells.size)
                for((i,a) in layout.cells.withIndex()) {
                    assertTrue(a.width>0f && a.height>0f)
                    assertTrue(a.left>=-0.0001f && a.top>=-0.0001f && a.right<=1.0001f && a.bottom<=layout.height+.0001f)
                    for(b in layout.cells.drop(i+1)) {
                        val overlapX=minOf(a.right,b.right)-maxOf(a.left,b.left)
                        val overlapY=minOf(a.bottom,b.bottom)-maxOf(a.top,b.top)
                        assertTrue("Cells overlap: $mode $n $template",overlapX<=.0001f || overlapY<=.0001f)
                    }
                }
            }
        }
    }
}
