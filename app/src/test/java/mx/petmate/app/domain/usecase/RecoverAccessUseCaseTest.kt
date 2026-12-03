package mx.petmate.app.domain.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.domain.repository.AuthRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** Recuperar el acceso y restaurar la sesion (spec 002, T-004). */
class RecoverAccessUseCaseTest {

    private val repository = mockk<AuthRepository>(relaxed = true)

    @Test
    fun `un correo valido se pide sin espacios`() = runTest {
        coEvery { repository.requestPasswordReset("ana@correo.com") } returns AppResult.Success(Unit)

        assertEquals(AppResult.Success(Unit), RecoverAccessUseCase(repository)("  ana@correo.com "))
    }

    @Test
    fun `un correo vacio o mal escrito no llega al servidor`() = runTest {
        val recover = RecoverAccessUseCase(repository)

        assertEquals(AppResult.Failure(AppError.Validation("email", ValidationReason.REQUIRED)), recover(" "))
        assertEquals(AppResult.Failure(AppError.Validation("email", ValidationReason.INVALID_EMAIL)), recover("ana"))
        coVerify(exactly = 0) { repository.requestPasswordReset(any()) }
    }

    @Test
    fun `restaurar la sesion delega en el repositorio`() = runTest {
        assertEquals(AppResult.Success(Unit), RestoreSessionUseCase(repository)())

        coVerify { repository.restoreSession() }
    }
}
