package mx.petmate.app.ui.business

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.DashboardRepository
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** El aviso de datos desactualizados del panel (spec 012, T-013, C-11). */
class DashboardFreshnessViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val repository = mockk<DashboardRepository>()

    @Test
    fun `un refresco que sale bien no avisa nada`() = runTest {
        coEvery { repository.refreshDashboard() } returns AppResult.Success(Unit)
        val vm = DashboardFreshnessViewModel(repository)

        vm.refresh()

        assertFalse(vm.stale.value)
    }

    @Test
    fun `un refresco sin red avisa que puede estar desactualizado y uno bueno lo quita`() = runTest {
        coEvery { repository.refreshDashboard() } returns AppResult.Failure(AppError.Network)
        val vm = DashboardFreshnessViewModel(repository)

        vm.refresh()
        assertTrue(vm.stale.value)

        coEvery { repository.refreshDashboard() } returns AppResult.Success(Unit)
        vm.refresh()
        assertFalse(vm.stale.value)
    }
}
