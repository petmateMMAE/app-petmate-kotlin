package mx.petmate.app.ui.panel

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.AttendedPet
import mx.petmate.app.ui.business.AttendedUiState
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Lista de mascotas atendidas sin ViewModel (spec 012, T-012). */
@RunWith(AndroidJUnit4::class)
class AttendedPetListTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private val nube = AttendedPet("Nube", "2026-12-01T15:30:00Z", "p1")
    private val toby = AttendedPet("Toby", "2026-12-01T16:00:00Z", "p2")

    private fun show(
        state: AttendedUiState,
        onPeriod: (String) -> Unit = {},
        onDay: (String) -> Unit = {},
        onPet: (AttendedPet) -> Unit = {},
    ) = compose.setContent {
        PetMateEdelTheme { AttendedPetList(state, onPeriod, onDay, onPet) }
    }

    @Test
    fun muestra_los_tres_filtros_y_el_selector_de_fecha() {
        show(AttendedUiState(loading = false))

        compose.onNodeWithText(text(R.string.attended_today)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.attended_yesterday)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.attended_week)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.attended_pick_day)).assertIsDisplayed()
    }

    @Test
    fun hoy_y_semana_avisan_su_periodo_y_ayer_avisa_un_dia_que_no_es_hoy() {
        val periods = mutableListOf<String>()
        val days = mutableListOf<String>()
        show(AttendedUiState(loading = false), onPeriod = { periods += it }, onDay = { days += it })

        compose.onNodeWithText(text(R.string.attended_today)).performClick()
        compose.onNodeWithText(text(R.string.attended_week)).performClick()
        compose.onNodeWithText(text(R.string.attended_yesterday)).performClick()

        assertEquals(listOf("day", "week"), periods)
        assertEquals(1, days.size)
        assertEquals(10, days.single().length)
        assertNotEquals(mx.petmate.app.domain.usecase.PetDates.today(), days.single())
    }

    @Test
    fun lista_las_mascotas_con_su_fecha_y_tocar_una_la_entrega() {
        val tapped = mutableListOf<AttendedPet>()
        show(AttendedUiState(loading = false, items = listOf(nube, toby)), onPet = { tapped += it })

        compose.onNodeWithText("Nube").assertIsDisplayed()
        compose.onNodeWithText("Toby").assertIsDisplayed()
        compose.onNodeWithText("Toby").performClick()

        assertEquals(listOf(toby), tapped)
    }

    @Test
    fun sin_resultados_hoy_muestra_el_vacio_de_hoy() {
        show(AttendedUiState(loading = false, period = "day"))

        compose.onNodeWithText(text(R.string.attended_empty_today)).assertIsDisplayed()
    }

    @Test
    fun sin_resultados_en_la_semana_muestra_el_vacio_de_la_semana() {
        show(AttendedUiState(loading = false, period = "week"))

        compose.onNodeWithText(text(R.string.attended_empty_week)).assertIsDisplayed()
    }

    @Test
    fun sin_resultados_en_un_dia_concreto_muestra_el_vacio_del_dia() {
        show(AttendedUiState(loading = false, period = "week", day = "2026-11-30", items = listOf(nube)))

        compose.onNodeWithText(text(R.string.attended_empty_day)).assertIsDisplayed()
        compose.onNodeWithText("Nube").assertDoesNotExist()
    }

    @Test
    fun mientras_carga_o_si_hubo_error_no_muestra_vacio_ni_lista() {
        show(AttendedUiState(loading = true, items = listOf(nube)))
        compose.onNodeWithText(text(R.string.attended_empty_today)).assertDoesNotExist()
        compose.onNodeWithText("Nube").assertDoesNotExist()
    }

    @Test
    fun con_error_no_muestra_el_vacio_ni_la_lista() {
        show(AttendedUiState(loading = false, error = "Sin conexion", items = listOf(nube)))

        compose.onNodeWithText(text(R.string.attended_empty_today)).assertDoesNotExist()
        compose.onNodeWithText("Nube").assertDoesNotExist()
    }
}
