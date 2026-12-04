package mx.petmate.app.domain.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.AccountRepository
import mx.petmate.app.domain.repository.AuthRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Orden de la baja de cuenta (spec 017, T-010; C-07, C-08, C-12).
 *
 * Lo que de verdad se prueba aqui es que nada local se borra antes de que el servidor confirme
 * (RT-04). Es la clase de error que no se nota en la demo y deja al usuario sin sus datos y con la
 * cuenta viva.
 */
class DeleteAccountUseCaseTest {

    private val accounts: AccountRepository = mockk()
    private val wiper: LocalDataWiper = mockk(relaxed = true)
    private val authRepository: AuthRepository = mockk(relaxed = true)

    private val useCase = DeleteAccountUseCase(accounts, WipeLocalDataUseCase(wiper), authRepository)

    @Test
    fun `con la contrasena correcta borra, limpia el telefono y cierra la sesion en ese orden`() = runTest {
        coEvery { accounts.deleteAccount(CONTRASENA) } returns AppResult.Success(Unit)

        val result = useCase(CONTRASENA)

        assertEquals(AppResult.Success(Unit), result)
        coVerifyOrder {
            // El estado de sesion se apaga al final: es lo que dispara la navegacion.
            wiper.wipeAll()
            authRepository.expireSession()
        }
    }

    @Test
    fun `una contrasena incorrecta cancela y no toca nada del telefono`() = runTest {
        // 403 del backend: la contrasena no coincide y el servidor no borro nada.
        coEvery { accounts.deleteAccount(any()) } returns AppResult.Failure(AppError.Server(403))

        val result = useCase("otra-contrasena-123")

        assertEquals(AppResult.Failure(AppError.Server(403)), result)
        coVerify(exactly = 0) { wiper.wipeAll() }
        verify(exactly = 0) { authRepository.expireSession() }
    }

    @Test
    fun `si el servidor falla no se borra nada local`() = runTest {
        coEvery { accounts.deleteAccount(any()) } returns AppResult.Failure(AppError.Server(500))

        val result = useCase(CONTRASENA)

        assertEquals(AppResult.Failure(AppError.Server(500)), result)
        coVerify(exactly = 0) { wiper.wipeAll() }
        verify(exactly = 0) { authRepository.expireSession() }
    }

    @Test
    fun `sin red se rechaza y no queda nada pendiente`() = runTest {
        coEvery { accounts.deleteAccount(any()) } returns AppResult.Failure(AppError.Network)

        val result = useCase(CONTRASENA)

        assertEquals(AppResult.Failure(AppError.Network), result)
        // D-04: no se encola para reintentar despues. Aqui no hay outbox de por medio, a proposito.
        coVerify(exactly = 0) { wiper.wipeAll() }
        verify(exactly = 0) { authRepository.expireSession() }
    }

    private companion object {
        const val CONTRASENA = "contrasena-segura-123"
    }
}
