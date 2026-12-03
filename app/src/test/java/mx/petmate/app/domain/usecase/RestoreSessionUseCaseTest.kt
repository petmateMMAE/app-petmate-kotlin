package mx.petmate.app.domain.usecase

import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.AuthRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** Restaurar la sesion al arrancar (spec 002, T-004): delega una sola vez y devuelve `AppResult`. */
class RestoreSessionUseCaseTest {

    @Test
    fun `restaura la sesion guardada una vez y devuelve exito`() = runTest {
        val repository = mockk<AuthRepository>(relaxed = true)

        val result = RestoreSessionUseCase(repository)()

        assertEquals(AppResult.Success(Unit), result)
        coVerify(exactly = 1) { repository.restoreSession() }
    }
}
