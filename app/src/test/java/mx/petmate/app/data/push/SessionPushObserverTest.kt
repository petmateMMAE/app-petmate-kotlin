package mx.petmate.app.data.push

import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.log.Logger
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.push.PushTokenProvider
import mx.petmate.app.util.AuthRepositoryFalso
import mx.petmate.app.util.testDispatcherProvider
import mx.petmate.app.util.usuarioFalso
import org.junit.Test

/** Registro de push por transicion de sesion (spec 002, T-017, C-16). */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionPushObserverTest {

    private val auth = AuthRepositoryFalso()
    private val registrar = mockk<PushRegistrar>(relaxed = true)
    private val tokens = mockk<PushTokenProvider>(relaxed = true)
    private val logger = mockk<Logger>(relaxed = true)

    private fun observer() = SessionPushObserver(auth, registrar, tokens, testDispatcherProvider(), logger)

    @Test
    fun `al autenticarse se registra el dispositivo, sin importar que pantalla lo provoco`() = runTest {
        observer().start()

        auth.emitir(SessionState.SignedIn(usuarioFalso()))

        coVerify(exactly = 1) { registrar.register() }
    }

    @Test
    fun `una sesion restaurada al arrancar tambien registra`() = runTest {
        auth.emitir(SessionState.SignedIn(usuarioFalso()))

        observer().start()

        coVerify(exactly = 1) { registrar.register() }
    }

    @Test
    fun `el mismo usuario reemitido no vuelve a registrar`() = runTest {
        observer().start()

        auth.emitir(SessionState.SignedIn(usuarioFalso()))
        auth.emitir(SessionState.SignedIn(usuarioFalso()))

        coVerify(exactly = 1) { registrar.register() }
    }

    @Test
    fun `al perder la sesion se borra el token del telefono`() = runTest {
        observer().start()
        auth.emitir(SessionState.SignedIn(usuarioFalso()))

        auth.emitir(SessionState.SignedOut)

        coVerify(exactly = 1) { tokens.deleteToken() }
    }

    @Test
    fun `sin haber tenido sesion no hay nada que borrar`() = runTest {
        observer().start()

        auth.emitir(SessionState.SignedOut)
        auth.emitir(SessionState.Guest)

        coVerify(exactly = 0) { tokens.deleteToken() }
        coVerify(exactly = 0) { registrar.register() }
    }

    @Test
    fun `mientras se comprueba la sesion no se hace nada`() = runTest {
        observer().start()

        auth.emitir(SessionState.Checking)

        coVerify(exactly = 0) { registrar.register() }
        coVerify(exactly = 0) { tokens.deleteToken() }
    }

    @Test
    fun `si borrar el token falla se registra el error y no se cae`() = runTest {
        io.mockk.coEvery { tokens.deleteToken() } throws IllegalStateException("sin Firebase")
        observer().start()
        auth.emitir(SessionState.SignedIn(usuarioFalso()))

        auth.emitir(SessionState.SignedOut)

        verify { logger.error(any(), any(), any()) }
    }
}
