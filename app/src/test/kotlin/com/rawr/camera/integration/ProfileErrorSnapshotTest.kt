package com.rawr.camera.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ProfileErrorSnapshotTest {
    // The smallest control state the parser accepts, plus the field under test.
    private fun parse(extra: String): NativeCameraUiSnapshot? = NativeCameraUiSnapshot.parse(
        """{"generation":1,"cameraId":"2","lensId":"L1","sensitivityMin":50,"sensitivityMax":6400,""" +
            """"exposureTimeMinNs":1000,"exposureTimeMaxNs":1000000000$extra}"""
    )

    @Test
    fun aRefusedProfileReachesTheSnapshot() {
        val refused = assertNotNull(parse(""","profileError":"invalid \"opMode\" for lens X""""))
        assertEquals("invalid \"opMode\" for lens X", refused.profileError)
    }

    @Test
    fun noErrorMeansAnEmptyString() {
        assertEquals("", assertNotNull(parse("")).profileError)
        assertEquals("", assertNotNull(parse(""","profileError":""""")).profileError)
    }

    @Test
    fun zslRingAndRawDimensionsParseCleanly() {
        val parsed = assertNotNull(
            parse(""","rawWidth":4096,"rawHeight":3072,"keptWidth":4080,"keptHeight":3060,"zslRingTotal":39,"zslRingReady":34,"zslRingPinned":5,"zslRingFree":34,"zslRingUsedBytes":981467136""")
        )
        assertEquals(4096, parsed.rawWidth)
        assertEquals(3072, parsed.rawHeight)
        assertEquals(4080, parsed.keptWidth)
        assertEquals(3060, parsed.keptHeight)
        assertEquals(39, parsed.zslRingTotal)
        assertEquals(34, parsed.zslRingReady)
        assertEquals(5, parsed.zslRingPinned)
        assertEquals(34, parsed.zslRingFree)
        assertEquals(981467136L, parsed.zslRingUsedBytes)
    }
}
