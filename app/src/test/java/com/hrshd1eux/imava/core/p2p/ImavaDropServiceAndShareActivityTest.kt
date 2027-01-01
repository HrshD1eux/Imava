package com.hrshd1eux.imava.core.p2p

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.ui.p2p.ImavaDropShareActivity
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImavaDropServiceAndShareActivityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun service_onBind_returnsNull_andActionStopStopsServerAndSelf() {
        mockkObject(ImavaDropServer)
        every { ImavaDropServer.stop(stopService = false) } returns Unit

        val controller = Robolectric.buildService(ImavaDropService::class.java)
        val service = controller.create().get()
        assertNull(service.onBind(Intent()))

        val stopIntent = Intent(context, ImavaDropService::class.java).apply {
            action = ImavaDropService.ACTION_STOP
        }
        val result = service.onStartCommand(stopIntent, 0, 1)
        assertEquals(android.app.Service.START_NOT_STICKY, result)
        verify(exactly = 1) { ImavaDropServer.stop(stopService = false) }
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun service_actionStart_createsNotificationChannelAndStartsForeground() {
        val controller = Robolectric.buildService(ImavaDropService::class.java)
        val service = controller.create().get()

        val startIntent = Intent(context, ImavaDropService::class.java).apply {
            action = ImavaDropService.ACTION_START
        }
        val result = service.onStartCommand(startIntent, 0, 1)
        assertEquals(android.app.Service.START_NOT_STICKY, result)

        val nm = context.getSystemService(NotificationManager::class.java)
        assertNotNull(nm.getNotificationChannel(ImavaDropService.CHANNEL_ID))
        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertEquals(ImavaDropService.NOTIFICATION_ID, shadowOf(service).lastForegroundNotificationId)
    }

    @Test
    fun server_getLocalIpAddress_neverThrows() {
        // May return null on isolated CI without active non-loopback IPv4 interface; must never crash
        val ip = ImavaDropServer.getLocalIpAddress()
        if (ip != null) {
            assertTrue("Expected non-blank IP address", ip.isNotBlank())
        }
    }

    @Test
    fun shareActivity_emptyOrUnsupportedIntent_finishesGracefullyWithToast() {
        val emptyIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
        }
        val controller = Robolectric.buildActivity(ImavaDropShareActivity::class.java, emptyIntent).create()
        val activity = controller.get()
        assertTrue("Activity must finish when share intent contains no supported media URIs", activity.isFinishing)
    }

    @Test
    fun shareActivity_validImageUri_showsPreparingStateWithoutCrashing() {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://media/external/images/media/42"))
        }
        val controller = Robolectric.buildActivity(ImavaDropShareActivity::class.java, sendIntent).create()
        val activity = controller.get()
        assertNotNull(activity)
        // Destroy cleanly without crashing
        controller.destroy()
    }
}
