package com.galeria.plus
import org.junit.Assert.*
import org.junit.Test
class VideoEditEffectsTest {
    @Test fun presetsAreDistinctAndFinite() {
        assertEquals(23,movieLooks.size)
        assertEquals(23,movieLooks.map{it.matrix().toList()}.distinct().size)
        movieLooks.forEach { assertTrue(it.matrix().all(Float::isFinite));assertEquals(20,it.thumbnailMatrix().size) }
    }
    @Test fun originalMatrixIsIdentity() {
        assertArrayEquals(floatArrayOf(1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f),movieLooks.first().matrix(),0.00001f)
    }
    @Test fun formatsAndTitlesAreAvailable(){
        assertEquals(8,movieRatios.size)
        assertEquals(13,movieTitles.size)
        assertEquals(16f/9,movieRatios[1].second,0.0001f)
    }
}
