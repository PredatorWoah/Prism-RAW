package com.rawr.camera.storage

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GalleryMediaStoreTest {
    private fun file(name: String, time: Long, folder: String = "external_primary/DCIM/Camera") =
        CaptureFile(Uri.parse("content://media/$folder/$name"), folder, name, 10_000L, time, 8192, 6144)

    @Test
    fun pairsMatchingJpgAndDngInSameFolder() {
        val paired = pairCaptures(
            listOf(
                file("PRISM_20261228_120000_001.jpg", 1000),
                file("PRISM_20261228_120000_001.dng", 1000)
            ),
            limit = 20
        )
        assertEquals(1, paired.size)
        assertTrue(paired.first().isPaired)
        assertEquals("RAW + JPG", paired.first().format)
    }

    @Test
    fun neverPairsFilesAcrossDifferentFolders() {
        val paired = pairCaptures(
            listOf(
                file("PRISM_20261228_120000_001.jpg", 1000, "external_primary/DCIM/Camera"),
                file("PRISM_20261228_120000_001.dng", 1000, "external_primary/Pictures/RAW")
            ),
            limit = 20
        )
        assertEquals(2, paired.size)
        assertTrue(paired.none { it.isPaired })
    }

    @Test
    fun groupsConsecutiveBurstCapturesWithinWindow() {
        val entries = listOf(
            RawrCaptureMedia(file("PRISM_20261228_120000_001.jpg", 5000), null),
            RawrCaptureMedia(file("PRISM_20261228_120000_002.jpg", 5400), null),
            RawrCaptureMedia(file("PRISM_20261228_120000_003.jpg", 5800), null),
            RawrCaptureMedia(file("PRISM_20261228_120100_001.jpg", 65000), null)
        )
        val grouped = groupBursts(entries, windowMs = 900L)
        assertEquals(2, grouped.size)
        assertFalse(grouped[0].isBurst)
        assertTrue(grouped[1].isBurst)
        assertEquals(3, grouped[1].burstCount)
    }

    @Test
    fun isDngFallsBackToFileExtensionWhenMimeMissing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = GalleryMediaStore(context)
        assertTrue(store.isDng(Uri.parse("content://media/external/images/media/PRISM_20261228_142133_227.dng")))
        assertFalse(store.isDng(Uri.parse("content://media/external/images/media/PRISM_20261228_142133_227.jpg")))
    }

    @Test
    fun rememberPublishedCapturePersistsLatestUriFallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = GalleryMediaStore(context)
        val tmp = File(context.cacheDir, "PRISM_20261228_142133_227.dng").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            val uri = Uri.fromFile(tmp)
            store.rememberPublishedCapture(uri)
            assertEquals(uri, store.findLatestRawrImage())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun pairCapturesPreservesDngOnlyCapture() {
        val paired = pairCaptures(
            listOf(file("PRISM_20261228_142133_227.dng", 2000)),
            limit = 20
        )
        assertEquals(1, paired.size)
        assertTrue(paired.first().isRawOnly)
        assertEquals("RAW", paired.first().format)
    }
}
