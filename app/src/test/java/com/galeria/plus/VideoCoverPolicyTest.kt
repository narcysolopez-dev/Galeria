package com.galeria.plus

import org.junit.Assert.*
import org.junit.Test

class VideoCoverPolicyTest {
    @Test fun seeksInsideShortVideo(){
        assertEquals(500L,videoCoverTimes(1000L).first())
        for(d in listOf(1L,2L,40L,1000L,2000L,4000L,445000L,6377000L)){
            val times=videoCoverTimes(d)
            assertTrue(times.all{it>=0&&it<d})
            assertEquals(times.distinct(),times)
            if(d>1)assertTrue(times.all{it>0})
        }
    }
    @Test fun seeksAfterOpeningOfLongVideos(){
        assertEquals(2000L,videoCoverTimes(445000L).first())
        assertEquals(2000L,videoCoverTimes(6377000L).first())
        assertTrue(videoCoverTimes(6377000L).any{it>60_000L})
        assertEquals(2000L,videoCoverTimes(0L).first())
    }
    @Test fun blackFramesRejectedButDetailsRemain(){
        assertTrue(isBlackCover(IntArray(81){0xFF000000.toInt()}))
        assertTrue(isBlackCover(IntArray(81){0xFF08080A.toInt()}))
        assertFalse(isBlackCover(IntArray(81){0xFF303030.toInt()}))
        assertFalse(isBlackCover(IntArray(81){if(it%9==0)0xFFE0E0E0.toInt() else 0xFF040404.toInt()}))
    }
}