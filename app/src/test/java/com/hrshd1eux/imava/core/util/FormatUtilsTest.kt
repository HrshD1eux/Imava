package com.hrshd1eux.imava.core.util

import android.net.Uri
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.formattedDuration
import com.hrshd1eux.imava.ui.viewer.formatVideoTime
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FormatUtilsTest {

    private lateinit var previousLocale: Locale

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
    }

    @Test
    fun testFormatDuration_underOneHour_respectsPaddingAndTenths() {
        assertEquals("0:00", FormatUtils.formatDuration(0L))
        assertEquals("0:00", FormatUtils.formatDuration(-500L))
        assertEquals("0:45", FormatUtils.formatDuration(45_000L))
        assertEquals("5:07", FormatUtils.formatDuration((5 * 60 + 7) * 1000L))
        assertEquals("59:59", FormatUtils.formatDuration((59 * 60 + 59) * 1000L))

        assertEquals("00:00", FormatUtils.formatDuration(0L, padMinutes = true))
        assertEquals("05:07", FormatUtils.formatDuration((5 * 60 + 7) * 1000L, padMinutes = true))
        assertEquals("05:07.4", FormatUtils.formatDuration((5 * 60 + 7) * 1000L + 450L, padMinutes = true, includeTenths = true))
    }

    @Test
    fun testFormatDuration_oneHourAndLonger_formatsAsHoursMinutesSeconds() {
        assertEquals("1:00:00", FormatUtils.formatDuration(3600_000L))
        assertEquals("2:36:05", FormatUtils.formatDuration((2 * 3600 + 36 * 60 + 5) * 1000L))
        assertEquals("3:05:09", FormatUtils.formatDuration((3 * 3600 + 5 * 60 + 9) * 1000L))
        assertEquals("12:04:08.3", FormatUtils.formatDuration((12 * 3600 + 4 * 60 + 8) * 1000L + 320L, padMinutes = true, includeTenths = true))
    }

    @Test
    fun testMediaItemFormattedDuration_longVideoNeverExceeds59MinutesColumn() {
        val mockUri = mockk<Uri>(relaxed = true)
        val threeHoursFiveMinsNineSecs = (3 * 3600L + 5 * 60L + 9L) * 1000L
        val longVideo = MediaItem.Video(
            id = 1L,
            uri = mockUri,
            path = "/dcim/long.mp4",
            mimeType = "video/mp4",
            dateTaken = 1000L,
            size = 1000L,
            width = 1920,
            height = 1080,
            durationMs = threeHoursFiveMinsNineSecs,
            bucketId = 1L,
            bucketName = "Camera"
        )
        val shortVideo = longVideo.copy(durationMs = (12 * 60L + 4L) * 1000L)
        val photo = MediaItem.Photo(
            id = 2L,
            uri = mockUri,
            path = "/dcim/photo.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 1000L,
            width = 1000,
            height = 1000,
            bucketId = 1L,
            bucketName = "Camera"
        )

        assertEquals("3:05:09", longVideo.formattedDuration)
        assertEquals("12:04", shortVideo.formattedDuration)
        assertEquals("", photo.formattedDuration)
        assertEquals("3:05:09", formatVideoTime(threeHoursFiveMinsNineSecs))
        assertEquals("05:07", formatVideoTime((5 * 60L + 7L) * 1000L))
    }
}
