package mx.petmate.app.data.push

import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.push.PushTokenProvider
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.util.testDispatcherProvider
import org.junit.Test

/** El push sigue a la sesion, sin depender de la pantalla de login (spec 002, T-017). */
class SessionPushObserverTest {

    private val session = MutableStateFlow<SessionState>(SessionState.Checking)
    private val auth = mockk<AuthRepository> { every { sessionState } returns session }
    private val registrar = mockk<PushRegistrar>(relaxed = true)
    private val tokens = mockk<PushTokenProvider>(relaxed = true)
    private val observer = SessionPushObserver(
        auth,
        registrar,
        tokens,
        testDispatcherProvider(UnconfinedTestDispatcher()),
        mockk(relaxed = true)
    )

    private val user = User(id = "u1", name = "Ana", email = "ana@correo.com")

    @Test
    fun `registra al entrar una sola vez y borra el token al salir`() {
        observer.start()
        session.value = SessionState.SignedOut
        coVerify(exactly = 0) { tokens.deleteToken() }

        session.value = SessionState.SignedIn(user)
        session.value = SessionState.SignedIn(user, businessMode = true)
        coVerify(exactly = 1) { registrar.register() }

        session.value = SessionState.SignedOut
        coVerify(exactly = 1) { tokens.deleteToken() }
    }
}
