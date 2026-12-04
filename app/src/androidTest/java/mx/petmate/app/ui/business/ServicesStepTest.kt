package mx.petmate.app.ui.business

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Paso 2 de la afiliacion, sin ViewModel (spec 011, T-011). */
@RunWith(AndroidJUnit4::class)
class ServicesStepTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private val services = listOf(
        DraftService("Consulta general", "350", true),
        DraftService("Vacunación", "250", false),
        DraftService("Baño", "80.50", true)
    )

    private fun show(state: AffiliateUiState, callbacks: ServicesCallbacks = ServicesCallbacks()) = compose.setContent {
        PetMateEdelTheme { ServicesStep(state, callbacks) }
    }

    private fun stateOf(list: List<DraftService> = services) =
        AffiliateUiState(step = 2, form = BusinessForm(kind = BusinessKind.Veterinary), services = list)

    @Test
    fun el_total_suma_solo_los_servicios_marcados() {
        show(stateOf())

        // 350 + 80.50; la vacunacion no esta marcada.
        compose.onNodeWithText(text(R.string.affiliate_services_total, "430.50")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun marcar_y_cambiar_el_precio_avisan_con_el_indice() {
        val toggled = mutableListOf<Int>()
        val prices = mutableListOf<Pair<Int, String>>()
        show(stateOf(), ServicesCallbacks(onToggle = { toggled += it }, onPrice = { i, p -> prices += i to p }))

        compose.onNodeWithText("Vacunación").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction())[1].performScrollTo().performTextInput("9")

        assertEquals(listOf(1), toggled)
        assertEquals(1, prices.single().first)
        assertEquals("9250", prices.single().second)
    }

    @Test
    fun eliminar_un_servicio_avisa_con_su_indice() {
        val removed = mutableListOf<Int>()
        show(stateOf(), ServicesCallbacks(onRemove = { removed += it }))

        compose.onNodeWithContentDescription(
            text(R.string.affiliate_service_remove, "Vacunación")
        ).performScrollTo().performClick()

        assertEquals(listOf(1), removed)
    }

    @Test
    fun agregar_otro_servicio_manda_nombre_y_precio_y_avisa() {
        val names = mutableListOf<String>()
        val newPrices = mutableListOf<String>()
        var added = 0
        show(
            stateOf(),
            ServicesCallbacks(onNewName = { names += it }, onNewPrice = { newPrices += it }, onAdd = { added++ })
        )

        val fields = compose.onAllNodes(hasSetTextAction())
        fields[3].performScrollTo().performTextInput("Hotel")
        fields[4].performScrollTo().performTextInput("500")
        compose.onNodeWithText(text(R.string.affiliate_service_add)).performScrollTo().performClick()

        assertTrue(names.toString(), "Hotel" in names)
        assertTrue(newPrices.toString(), "500" in newPrices)
        assertEquals(1, added)
    }

    @Test
    fun sin_servicios_elegidos_muestra_el_error_que_manda_el_estado() {
        show(stateOf(emptyList()).copy(servicesError = R.string.error_required))

        compose.onNodeWithText(text(R.string.error_required)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun una_lista_vacia_sigue_ofreciendo_agregar_y_muestra_total_cero() {
        show(stateOf(emptyList()))

        compose.onNodeWithText(text(R.string.affiliate_service_add)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.affiliate_services_total, "0.00")).performScrollTo().assertIsDisplayed()
    }
}
