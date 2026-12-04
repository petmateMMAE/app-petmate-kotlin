package mx.petmate.app.ui.ia

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.AssistantConsent
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn
import mx.petmate.app.domain.model.GenerationRequest
import mx.petmate.app.domain.model.GenerationResult
import mx.petmate.app.domain.model.LoginCredentials
import mx.petmate.app.domain.model.RegisterData
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.model.UserProfile
import mx.petmate.app.domain.repository.AiRepository
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.usecase.AskAssistantUseCase
import mx.petmate.app.domain.usecase.GetAssistantConsentUseCase
import mx.petmate.app.domain.usecase.ObserveSessionUseCase
import mx.petmate.app.domain.usecase.SetAssistantConsentUseCase
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla del asistente con el ViewModel real y un repositorio de prueba (spec 019, marca de IA y consentimiento). */
@RunWith(AndroidJUnit4::class)
class AssistantScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)
    private fun present(id: Int) = compose.onAllNodes(hasText(text(id))).fetchSemanticsNodes().isNotEmpty()

    private class FakeAi(var accepted: Boolean, var answer: AssistantResult, val consentError: AppError? = null) :
        AiRepository {
        val asked = mutableListOf<Pair<String, List<AssistantTurn>>>()
        override suspend fun generate(request: GenerationRequest, forceRegenerate: Boolean): GenerationResult =
            error("no se usa")
        override suspend fun getConsent(): AppResult<AssistantConsent> =
            consentError?.let { AppResult.Failure(it) } ?: AppResult.Success(AssistantConsent(accepted, null))
        override suspend fun setConsent(accepted: Boolean): AppResult<AssistantConsent> {
            this.accepted = accepted
            return AppResult.Success(AssistantConsent(accepted, "2026-12-02T00:00:00Z"))
        }
        override suspend fun ask(petId: String, question: String, history: List<AssistantTurn>): AssistantResult {
            asked += question to history
            return answer
        }
    }

    private class FakeAuth : AuthRepository {
        override val sessionState: Flow<SessionState> = emptyFlow()
        override suspend fun restoreSession() = Unit
        override suspend fun register(data: RegisterData): AppResult<User> = error("no")
        override suspend fun login(credentials: LoginCredentials): AppResult<User> = error("no")
        override suspend fun logout(): AppResult<Unit> = error("no")
        override fun enterGuestMode() = Unit
        override fun exitGuestMode() = Unit
        override suspend fun loadProfile(): AppResult<UserProfile> = error("no")
        override suspend fun updateName(name: String): AppResult<UserProfile> = error("no")
        override fun expireSession() = Unit
        override suspend fun refreshSession(): AppResult<User> = error("no")
        override fun setBusinessMode(enabled: Boolean) = Unit
        override fun isBusinessMode() = false
    }

    private fun show(ai: FakeAi) {
        val vm = AssistantViewModel(
            GetAssistantConsentUseCase(ai),
            SetAssistantConsentUseCase(ai),
            AskAssistantUseCase(ai),
            ObserveSessionUseCase(FakeAuth())
        )
        compose.setContent { PetMateEdelTheme { AssistantScreen("p1", "Nube", onBackClick = {}, viewModel = vm) } }
    }

    private fun ask(question: String) {
        compose.waitUntil(15_000) { present(R.string.assistant_ask) }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(question)
        compose.onNodeWithText(text(R.string.assistant_ask)).performScrollTo().performClick()
    }

    @Test
    fun sin_consentimiento_muestra_el_aviso_completo_y_no_deja_preguntar() {
        show(FakeAi(accepted = false, answer = AssistantResult.Unavailable))

        compose.waitUntil(15_000) { present(R.string.assistant_needs_consent) }
        compose.onNodeWithText(text(R.string.assistant_consent_title)).assertExists()
        compose.onNodeWithText(text(R.string.assistant_consent_body)).assertExists()
        compose.onNodeWithText(text(R.string.assistant_question)).assertDoesNotExist()
    }

    @Test
    fun aceptar_exige_marcar_la_casilla_y_luego_habilita_las_preguntas() {
        val ai = FakeAi(accepted = false, answer = AssistantResult.Unavailable)
        show(ai)
        compose.waitUntil(15_000) { present(R.string.assistant_consent_accept) }

        compose.onNodeWithText(text(R.string.assistant_consent_accept)).performScrollTo().assertIsNotEnabled()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.assistant_consent_accept)).assertIsEnabled().performClick()

        compose.waitUntil(15_000) { present(R.string.assistant_ask) }
        assertEquals(true, ai.accepted)
    }

    @Test
    fun la_respuesta_lleva_la_marca_de_ia_y_la_advertencia_del_backend() {
        show(FakeAi(true, AssistantResult.Answer("Le toca en enero.", "No sustituye a un veterinario.")))

        ask("¿Cuándo le toca vacuna?")

        compose.waitUntil(15_000) { present(R.string.assistant_generated) }
        compose.onNodeWithText("¿Cuándo le toca vacuna?").assertIsDisplayed()
        compose.onNodeWithText("Le toca en enero.").assertIsDisplayed()
        compose.onNodeWithText("No sustituye a un veterinario.").assertIsDisplayed()
    }

    @Test
    fun la_segunda_pregunta_manda_la_conversacion_anterior() {
        val ai = FakeAi(true, AssistantResult.Answer("Respuesta uno", "Aviso"))
        show(ai)

        ask("Primera")
        compose.waitUntil(15_000) { present(R.string.assistant_generated) }
        ask("Segunda")
        compose.waitUntil(15_000) { ai.asked.size == 2 }

        assertEquals(listOf(AssistantTurn(true, "Primera"), AssistantTurn(false, "Respuesta uno")), ai.asked[1].second)
    }

    @Test
    fun el_limite_diario_el_apagado_y_sin_red_muestran_su_mensaje_y_conservan_la_pregunta() {
        val ai = FakeAi(true, AssistantResult.DailyLimit)
        show(ai)

        ask("Hola")
        compose.waitUntil(15_000) { present(R.string.assistant_daily_limit) }

        ai.answer = AssistantResult.Offline
        compose.onNodeWithText(text(R.string.assistant_ask)).performScrollTo().performClick()
        compose.waitUntil(15_000) { present(R.string.assistant_offline) }

        ai.answer = AssistantResult.Unavailable
        compose.onNodeWithText(text(R.string.assistant_ask)).performScrollTo().performClick()
        compose.waitUntil(15_000) { present(R.string.assistant_unavailable) }
        compose.onNodeWithText("Hola").assertExists()
    }

    @Test
    fun si_el_servidor_dice_que_no_hay_consentimiento_vuelve_a_pedirlo() {
        show(FakeAi(true, AssistantResult.NoConsent))

        ask("Hola")

        compose.waitUntil(15_000) { present(R.string.assistant_needs_consent) }
    }

    @Test
    fun sin_red_al_leer_el_consentimiento_ofrece_reintentar() {
        show(FakeAi(false, AssistantResult.Unavailable, consentError = AppError.Network))

        compose.waitUntil(15_000) { present(R.string.assistant_retry) }
        compose.onNodeWithText(text(R.string.assistant_offline)).assertIsDisplayed()
    }
}
