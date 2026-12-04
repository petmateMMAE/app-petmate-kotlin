package mx.petmate.app.ui.ia

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.AssistantConsent
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.repository.AiRepository
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.AskAssistantUseCase
import mx.petmate.app.domain.usecase.GetAssistantConsentUseCase
import mx.petmate.app.domain.usecase.ObserveSessionUseCase
import mx.petmate.app.domain.usecase.SetAssistantConsentUseCase
import mx.petmate.app.util.MainDispatcherRule
import mx.petmate.app.util.usuarioFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Estado de la pantalla del asistente de IA (consentimiento, preguntas y errores). */
class AssistantViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val ai = mockk<AiRepository>(relaxed = true)
    private val session = MutableStateFlow<SessionState>(SessionState.SignedIn(usuarioFalso()))

    private fun vm(): AssistantViewModel {
        val auth = mockk<AuthRepository>(relaxed = true)
        io.mockk.every { auth.sessionState } returns session
        return AssistantViewModel(
            GetAssistantConsentUseCase(ai),
            SetAssistantConsentUseCase(ai),
            AskAssistantUseCase(ai),
            ObserveSessionUseCase(auth)
        )
    }

    private fun consent(accepted: Boolean) = AppResult.Success(AssistantConsent(accepted, null))

    @Test
    fun `leer el consentimiento lo deja en el estado`() = runTest {
        coEvery { ai.getConsent() } returns consent(true)
        val vm = vm()

        vm.loadConsent()

        assertEquals(true, vm.state.value.accepted)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `sin red el consentimiento avisa que no hay conexion y con otro fallo que no esta disponible`() = runTest {
        val vm = vm()
        coEvery { ai.getConsent() } returns AppResult.Failure(AppError.Network)
        vm.loadConsent()
        assertEquals(R.string.assistant_offline, vm.state.value.problem)

        coEvery { ai.getConsent() } returns AppResult.Failure(AppError.Server(500))
        vm.loadConsent()
        assertEquals(R.string.assistant_unavailable, vm.state.value.problem)
    }

    @Test
    fun `aceptar y retirar cambian el consentimiento`() = runTest {
        val vm = vm()
        coEvery { ai.setConsent(true) } returns consent(true)
        vm.changeConsent(true)
        assertEquals(true, vm.state.value.accepted)

        coEvery { ai.setConsent(false) } returns consent(false)
        vm.changeConsent(false)
        assertEquals(false, vm.state.value.accepted)
    }

    @Test
    fun `la pregunta se corta al largo maximo y solo se puede preguntar con consentimiento`() = runTest {
        val vm = vm()
        vm.onQuestion("a".repeat(AskAssistantUseCase.MAX_QUESTION_LENGTH + 10))
        assertEquals(AskAssistantUseCase.MAX_QUESTION_LENGTH, vm.state.value.question.length)
        assertFalse(vm.state.value.canAsk)

        coEvery { ai.getConsent() } returns consent(true)
        vm.loadConsent()
        assertTrue(vm.state.value.canAsk)
    }

    @Test
    fun `una respuesta se agrega con su advertencia y la siguiente pregunta lleva el historial`() = runTest {
        coEvery { ai.getConsent() } returns consent(true)
        coEvery { ai.ask("p1", "Hola", emptyList()) } returns AssistantResult.Answer("Respuesta", "Aviso")
        val vm = vm()
        vm.loadConsent()
        vm.onQuestion("Hola")

        vm.ask("p1")

        val exchange = vm.state.value.exchanges.single()
        assertEquals("Respuesta", exchange.answer)
        assertEquals("Aviso", exchange.disclaimer)
        assertNull(vm.state.value.pending)
        assertEquals("", vm.state.value.question)
    }

    @Test
    fun `cada resultado de error pone su mensaje y devuelve la pregunta al campo`() = runTest {
        coEvery { ai.getConsent() } returns consent(true)
        val vm = vm()
        vm.loadConsent()
        val cases = listOf(
            AssistantResult.DailyLimit to R.string.assistant_daily_limit,
            AssistantResult.Unavailable to R.string.assistant_unavailable,
            AssistantResult.Offline to R.string.assistant_offline
        )
        cases.forEach { (result, message) ->
            coEvery { ai.ask(any(), any(), any()) } returns result
            vm.onQuestion("Hola")
            vm.ask("p1")
            assertEquals(message, vm.state.value.problem)
            assertEquals("Hola", vm.state.value.question)
        }
    }

    @Test
    fun `un no hay consentimiento del servidor vuelve a pedirlo`() = runTest {
        coEvery { ai.getConsent() } returns consent(true)
        coEvery { ai.ask(any(), any(), any()) } returns AssistantResult.NoConsent
        val vm = vm()
        vm.loadConsent()
        vm.onQuestion("Hola")

        vm.ask("p1")

        assertEquals(false, vm.state.value.accepted)
        assertEquals("Hola", vm.state.value.question)
    }

    @Test
    fun `al cambiar de usuario no queda nada de la conversacion`() = runTest {
        coEvery { ai.getConsent() } returns consent(true)
        coEvery { ai.ask(any(), any(), any()) } returns AssistantResult.Answer("R", "A")
        val vm = vm()
        vm.loadConsent()
        vm.onQuestion("Hola")
        vm.ask("p1")

        session.value = SessionState.SignedOut

        assertEquals(AssistantUiState(), vm.state.value)
    }

    @Test
    fun `sin consentimiento o con la pregunta en blanco no sale nada`() = runTest {
        val vm = vm()
        vm.onQuestion("Hola")

        vm.ask("p1")

        assertTrue(vm.state.value.exchanges.isEmpty())
        assertEquals("Hola", vm.state.value.question)
    }

    @Test
    fun `la segunda pregunta manda la conversacion anterior`() = runTest {
        coEvery { ai.getConsent() } returns consent(true)
        coEvery { ai.ask(any(), any(), any()) } returns AssistantResult.Answer("Uno", "Aviso")
        val vm = vm()
        vm.loadConsent()
        vm.onQuestion("Primera")
        vm.ask("p1")
        vm.onQuestion("Segunda")

        vm.ask("p1")

        io.mockk.coVerify {
            ai.ask(
                "p1",
                "Segunda",
                listOf(
                    mx.petmate.app.domain.model.AssistantTurn(true, "Primera"),
                    mx.petmate.app.domain.model.AssistantTurn(false, "Uno")
                )
            )
        }
    }
}
