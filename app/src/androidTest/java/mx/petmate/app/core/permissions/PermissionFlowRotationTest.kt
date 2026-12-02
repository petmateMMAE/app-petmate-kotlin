package mx.petmate.app.core.permissions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import mx.petmate.app.domain.permissions.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El estado del flujo de permisos sobrevive a la rotación (spec 003, T-004, R-10).
 *
 * `rememberPermissionRequest` depende de Hilt para su gateway, así que aquí no se dibuja esa función: se
 * ejercita lo único que la rotación puede romper, el **contrato de guardado** de [PermissionFlowState]
 * (`toSaved`/`fromSaved`), con el mismo `Saver` que usa la producción y con `StateRestorationTester`, que
 * recrea la composición igual que un cambio de configuración.
 */
@RunWith(AndroidJUnit4::class)
class PermissionFlowRotationTest {

    @get:Rule
    val compose = createComposeRule()

    /** El mismo saver que `PermissionRequest.kt` usa en producción, que allí es privado. */
    private val saver = Saver<PermissionFlowState, List<Any>>(
        save = { it.toSaved() },
        restore = { PermissionFlowState.fromSaved(it) },
    )

    private fun restorationOf(initial: PermissionFlowState): Pair<StateRestorationTester, () -> PermissionFlowState> {
        val tester = StateRestorationTester(compose)
        lateinit var current: PermissionFlowState
        tester.setContent {
            var state by rememberSaveable(stateSaver = saver) { mutableStateOf(initial) }
            current = state
            // Un texto cualquiera para que haya algo que mirar y la composición no quede vacía.
            Text("paso=${state.step.name} negativas=${state.denials}")
        }
        return tester to { current }
    }

    @Test
    fun el_paso_y_el_contador_sobreviven_a_la_rotacion() {
        val (tester, state) = restorationOf(PermissionFlowState(PermissionStep.OfferSettings, denials = 2))

        compose.onNodeWithText("paso=OfferSettings negativas=2").assertIsDisplayed()
        tester.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("paso=OfferSettings negativas=2").assertIsDisplayed()
        assertEquals(PermissionFlowState(PermissionStep.OfferSettings, 2), state())
    }

    @Test
    fun tras_dos_negativas_al_rotar_sigue_ofreciendo_ajustes_y_no_un_tercer_dialogo() {
        // Dos negativas seguidas son el caso que R-04 protege: al rotar no se puede volver a empezar.
        var flow = PermissionFlowState()
        flow = PermissionFlow.onSystemResult(flow, granted = false, canAskAgain = true)
        flow = PermissionFlow.onSystemResult(flow, granted = false, canAskAgain = true)
        assertEquals(PermissionStep.OfferSettings, flow.step)

        val (tester, state) = restorationOf(flow)
        tester.emulateSavedInstanceStateRestore()

        assertEquals(PermissionStep.OfferSettings, state().step)
        assertEquals(PermissionFlow.MAX_SYSTEM_DIALOGS, state().denials)
        // Y al volver a arrancar desde ese estado sigue mandando a ajustes, no al diálogo del sistema.
        assertEquals(PermissionStep.OfferSettings, PermissionFlow.start(state(), PermissionStatus.Denied).step)
    }

    @Test
    fun el_estado_inicial_tambien_sobrevive_sin_inventar_negativas() {
        val (tester, state) = restorationOf(PermissionFlowState())

        tester.emulateSavedInstanceStateRestore()

        assertEquals(PermissionStep.Idle, state().step)
        assertEquals(0, state().denials)
    }

    @Test
    fun todos_los_pasos_se_guardan_y_se_recuperan_iguales() {
        // Si alguien agrega un paso al enum y olvida el guardado, esto lo caza.
        PermissionStep.entries.forEach { step ->
            val original = PermissionFlowState(step, denials = 1)
            assertEquals(original, PermissionFlowState.fromSaved(original.toSaved()))
        }
    }
}
