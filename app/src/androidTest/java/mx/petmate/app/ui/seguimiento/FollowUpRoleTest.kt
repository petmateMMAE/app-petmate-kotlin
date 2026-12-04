package mx.petmate.app.ui.seguimiento

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import mx.petmate.app.R
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Followup
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.VeterinaryRepository
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Quien ve los controles del seguimiento: la veterinaria si, el duenio no (spec 015, T-009, C-11). */
@RunWith(AndroidJUnit4::class)
class FollowUpRoleTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val followup = Followup(
        "f1", "c1", "p1", "Nube", "InTreatment", "2026-12-20", false, emptyList(), null, "2026-12-01", "2026-12-02"
    )

    /** Repositorio que solo sabe devolver el seguimiento; cualquier otra llamada es un error de la prueba. */
    private val repository: VeterinaryRepository = Proxy.newProxyInstance(
        VeterinaryRepository::class.java.classLoader,
        arrayOf(VeterinaryRepository::class.java)
    ) { _, method, args ->
        if (method.name == "getFollowupByConsultation") {
            @Suppress("UNCHECKED_CAST")
            (args.last() as Continuation<Any?>).let { AppResult.Success(followup) }
        } else {
            error("llamada inesperada: ${method.name}")
        }
    } as VeterinaryRepository

    private val moderation = object : ModerationGateway {
        override suspend fun moderateText(text: String) = ModerationVerdict.Approved
        override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = ModerationVerdict.Approved
        override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.Approved
    }

    private fun show(canEdit: Boolean) {
        val viewModel = FollowUpViewModel(repository, moderation)
        compose.setContent {
            PetMateEdelTheme { FollowUpScreen("c1", "Nube", onClose = {}, viewModel = viewModel, canEdit = canEdit) }
        }
    }

    @Test
    fun la_veterinaria_ve_los_controles_de_cambio() {
        show(canEdit = true)

        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText(context.getString(R.string.followup_add_note)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.followup_change_to)).assertExists()
    }

    @Test
    fun el_duenio_ve_el_seguimiento_pero_no_los_controles() {
        show(canEdit = false)

        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Nube", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.followup_add_note)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.followup_change_to)).assertDoesNotExist()
    }
}
