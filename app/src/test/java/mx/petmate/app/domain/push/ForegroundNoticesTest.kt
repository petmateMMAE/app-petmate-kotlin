package mx.petmate.app.domain.push

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Avisos con la app abierta (spec 006, T-003): si nadie escucha, toca la notificacion del sistema. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundNoticesTest {

    private val notice = ForegroundNotice("Vacuna", "Toca la rabia", "petmate://pet/p1")

    @Test
    fun `sin pantalla escuchando el aviso no se toma y toca la notificacion del sistema`() {
        assertFalse(ForegroundNotices().offer(notice))
    }

    @Test
    fun `con una pantalla escuchando el aviso llega y se toma`() = runTest(UnconfinedTestDispatcher()) {
        val notices = ForegroundNotices()
        var received: ForegroundNotice? = null
        val job = launch { received = notices.notices.first() }

        assertTrue(notices.offer(notice))

        assertEquals(notice, received)
        job.cancel()
    }
}
