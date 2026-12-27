package com.rawr.camera.storage

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class GalleryMediaStoreTest {
    private fun file(name: String, time: Long, folder: String = "primary/DCIM") =
        CaptureFile(Uri.parse("content://media/external/images/media/$time"), folder, name, 100, time)

    @Test fun pairsInEitherOrderAndKeepsRawOnlyShots() {
        val jpg = file("PRISM_1.JPG", 8)
        val raw = file("PRISM_1.dng", 4)
        val only = file("RAWR_2.DNG", 6)
        for (rows in listOf(listOf(jpg, only, raw), listOf(raw, only, jpg))) {
            val page = pairCaptures(rows, 60)
            assertEquals(2, page.size)
            assertEquals(jpg, page.first().preview)
            assertEquals(listOf(jpg, raw), page.first().files)
            assertEquals("DNG + JPG", page.first().format)
            assertEquals(only, page.last().preview)
            assertNull(page.last().jpg)
        }
    }

    @Test fun neverPairsAcrossFoldersOrWithAmbiguousDuplicates() {
        val raw = file("PRISM_a.dng", 5)
        val jpg = file("PRISM_a.jpg", 6)
        assertEquals(2, pairCaptures(listOf(raw, jpg.copy(folder = "card/DCIM")), 60).size)
        val duplicates = pairCaptures(listOf(raw, jpg, jpg.copy(time = 7)), 60)
        assertEquals(listOf(1, 1, 1), duplicates.map { it.files.size })
    }

    @Test fun filtersForeignMediaAndLimitsShotsAfterPairing() {
        val rows = (1L..80L).flatMap { listOf(file("PRISM_$it.jpg", it), file("PRISM_$it.dng", it)) } +
            listOf(file("PRISMXother.jpg", 101), file("PRISM_clip.mp4", 102))
        val page = pairCaptures(rows, 60)
        assertEquals(60, page.size)
        assertEquals(80L, page.first().preview.time)
        assertEquals(21L, page.last().preview.time)
        assertEquals(0, pairCaptures(rows, 0).size)
    }
}
