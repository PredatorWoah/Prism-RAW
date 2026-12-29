package com.rawr.camera.ui

import androidx.compose.ui.geometry.Offset
import com.rawr.camera.model.PhotoAspect
import com.rawr.camera.ui.viewfinder.activePhotoRect
import org.junit.Test
import kotlin.test.*

class PhotoBoundsTest {
    @Test fun cropBarsAndOutsideTouchesAreExcluded() {
        val square = activePhotoRect(900f, 1200f, PhotoAspect.Square)
        assertFalse(square.contains(Offset(450f, 149f)))
        assertTrue(square.contains(Offset(450f, 150f)))
        assertFalse(square.contains(Offset(450f, 1050f)))
        val narrow = activePhotoRect(900f, 1200f, PhotoAspect.ThreeTwo)
        assertFalse(narrow.contains(Offset(49f, 600f)))
        assertFalse(narrow.contains(Offset(850f, 600f)))
        assertFalse(activePhotoRect(0f, 0f, PhotoAspect.Native).contains(Offset.Zero))
    }

    @Test fun allCropsStayCenteredAndInscribed() {
        for (aspect in PhotoAspect.entries) {
            val rect = activePhotoRect(1080f, 1440f, aspect)
            assertTrue(rect.contains(Offset(540f, 720f)))
            assertTrue(rect.left >= 0 && rect.top >= 0 && rect.right <= 1080 && rect.bottom <= 1440)
            assertEquals(if (aspect.num == 0) .75f else aspect.den.toFloat()/aspect.num, rect.width/rect.height, .001f)
        }
    }
}
