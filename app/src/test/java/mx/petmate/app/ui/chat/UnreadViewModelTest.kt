package mx.petmate.app.ui.chat

import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Contador de mensajes sin leer, con un solo origen (spec 016, T-007). */
class UnreadViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val repo = mockk<ChatRepository>(relaxed = true)

    @Test
    fun `el total y el de una conversacion salen del mismo repositorio`() = runTest {
        every { repo.observeUnreadCount() } returns flowOf(5)
        every { repo.observeUnread("c1") } returns flowOf(2)
        val vm = UnreadViewModel(repo)

        assertEquals(5, vm.total().first())
        assertEquals(2, vm.of("c1").first())
    }

    @Test
    fun `refrescar pide los no leidos al repositorio`() = runTest {
        UnreadViewModel(repo).refresh()

        coVerify(exactly = 1) { repo.refreshUnread() }
    }
}
