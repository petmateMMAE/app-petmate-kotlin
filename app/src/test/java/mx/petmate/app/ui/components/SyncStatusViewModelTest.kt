package mx.petmate.app.ui.components

import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncStatus
import mx.petmate.app.domain.sync.SyncStatusRepository
import mx.petmate.app.ui.components.sync.SyncStatusViewModel
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Indicador de cambios pendientes (spec 005, T-008). */
class SyncStatusViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val ref = SyncEntityRef(SyncEntityType.Pet, "p-1")
    private val repo = mockk<SyncStatusRepository>(relaxed = true)

    @Test
    fun `observar entrega el estado que da el repositorio`() = runTest {
        every { repo.observeStatus(ref) } returns flowOf(SyncStatus.Synced)

        assertEquals(SyncStatus.Synced, SyncStatusViewModel(repo).observe(ref).first())
    }

    @Test
    fun `reintentar le pide al repositorio volver a poner en espera`() = runTest {
        SyncStatusViewModel(repo).retry(ref)

        coVerify(exactly = 1) { repo.retry(ref) }
    }
}
