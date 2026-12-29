package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExifLocationUtilTest {

    @Test
    fun parseCoordinates_handlesDecimalCardinalLabelsAndRejectsOutOfRange() {
        val dec = ExifLocationUtil.parseCoordinates("37.4219, -122.0840")
        assertNotNull(dec)
        assertEquals(37.4219, dec!!.first, 0.0001)
        assertEquals(-122.0840, dec.second, 0.0001)

        val labeled = ExifLocationUtil.parseCoordinates("lat: 28.6139°; lng: 77.2090°")
        assertNotNull(labeled)
        assertEquals(28.6139, labeled!!.first, 0.0001)
        assertEquals(77.2090, labeled.second, 0.0001)

        val cardinal = ExifLocationUtil.parseCoordinates("33.8688 S, 151.2093 W")
        assertNotNull(cardinal)
        assertEquals(-33.8688, cardinal!!.first, 0.0001)
        assertEquals(-151.2093, cardinal.second, 0.0001)

        // Invalid / out-of-range / blank / garbage MUST return null
        assertNull(ExifLocationUtil.parseCoordinates("91.0, 0.0"))
        assertNull(ExifLocationUtil.parseCoordinates("0.0, 181.0"))
        assertNull(ExifLocationUtil.parseCoordinates("Paris, France"))
        assertNull(ExifLocationUtil.parseCoordinates(""))
        assertNull(ExifLocationUtil.parseCoordinates("12.34"))
    }
}
