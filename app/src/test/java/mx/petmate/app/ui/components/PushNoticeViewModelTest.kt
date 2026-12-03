package mx.petmate.app.ui.components

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import mx.petmate.app.domain.push.ForegroundNotice
import mx.petmate.app.domain.push.ForegroundNotices
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Avisos internos con la app abierta (spec 006, T-003). */
class PushNoticeViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    @Test
    fun `un aviso que llega con la pantalla abierta se entrega con su enlace`() = runTest {
        val source = ForegroundNotices()
        val vm = PushNoticeViewModel(source)
        var received: ForegroundNotice? = null
        val job = launch { received = vm.notices.first() }

        runCurrent()
        source.offer(ForegroundNotice("Hola", "Cuerpo", "petmate://chat/c1"))
        job.join()

        assertEquals("petmate://chat/c1", received?.link)
    }
}
