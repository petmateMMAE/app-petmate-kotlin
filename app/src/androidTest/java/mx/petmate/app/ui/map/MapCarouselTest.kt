package mx.petmate.app.ui.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Carrusel de negocios sincronizado con el marcador seleccionado y detalle de la tarjeta
 * (spec 010, T-009, C-04 y C-05).
 *
 * A diferencia de `MapContentTest`, aquí el estado **cambia**: la prueba aplica la selección con la
 * misma `MapUiState.select` que usa el `ViewModel`, así que lo que se comprueba es que mapa y
 * carrusel leen y escriben un solo id, no que dos copias coincidan.
 */
@RunWith(AndroidJUnit4::class)
class MapCarouselTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val negocios = MapSampleData.state.visibleBusinesses
    private val primero = negocios[0]
    private val segundo = negocios[1]

    private var ui by mutableStateOf(MapSampleData.state)
    private val reintentos = mutableListOf<String>()

    private fun show(inicial: MapUiState) {
        ui = inicial
        compose.setContent {
            PetMateEdelTheme {
                MapContent(
                    uiState = ui,
                    onQueryChange = {},
                    onTypeToggle = {},
                    onBusinessClick = {
                        reintentos += it
                        ui = ui.select(it)
                    },
                    onDismissBusiness = { ui = ui.select(null) },
                    onCallClick = {},
                    onWhatsAppClick = {},
                    onDirectionsClick = {},
                    onBusinessDetailsClick = {},
                    onZoomInClick = {},
                    onZoomOutClick = {},
                    onMyLocationClick = {},
                    onEnableLocationClick = {},
                    onHelpClick = {},
                    onRetryClick = {},
                    onTabSelected = {},
                    mapSurface = { surfaceState, mapModifier -> FakeMapSurface(surfaceState, mapModifier) }
                )
            }
        }
    }

    // ---- C-05, sentido 1: el marcador mueve el carrusel ----

    @Test
    fun tocar_un_marcador_abre_su_tarjeta_en_el_carrusel() {
        show(MapSampleData.state)
        compose.onNodeWithTag(MapScreenTags.CAROUSEL).assertDoesNotExist()

        compose.onNodeWithTag(FakeMapViewTags.marker(segundo.id)).performClick()

        compose.onNodeWithTag(MapScreenTags.CAROUSEL).assertIsDisplayed()
        compose.onNodeWithText(segundo.name).assertIsDisplayed()
    }

    @Test
    fun tocar_otro_marcador_con_el_carrusel_abierto_desliza_hasta_su_tarjeta() {
        show(MapSampleData.state.select(primero.id))
        compose.onNodeWithText(primero.name).assertIsDisplayed()

        compose.onNodeWithTag(FakeMapViewTags.marker(segundo.id)).performClick()

        compose.waitUntil(WAIT_MS) { compose.onAllNodesWithText(segundo.name).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(segundo.name).assertIsDisplayed()
    }

    // ---- C-05, sentido 2: el carrusel mueve el marcador ----

    @Test
    fun deslizar_el_carrusel_cambia_el_marcador_seleccionado() {
        show(MapSampleData.state.select(primero.id))
        compose.onNodeWithTag(FakeMapViewTags.marker(primero.id)).assertIsSelected()
        compose.onNodeWithTag(FakeMapViewTags.marker(segundo.id)).assertIsNotSelected()

        compose.onNodeWithTag(MapScreenTags.CAROUSEL).performTouchInput { swipeLeft() }

        compose.waitUntil(WAIT_MS) { ui.selectedBusinessId == segundo.id }
        compose.onNodeWithTag(FakeMapViewTags.marker(segundo.id)).assertIsSelected()
        compose.onNodeWithTag(FakeMapViewTags.marker(primero.id)).assertIsNotSelected()
    }

    @Test
    fun una_sola_seleccion_deslizar_no_se_devuelve_como_un_segundo_cambio() {
        show(MapSampleData.state.select(primero.id))

        compose.onNodeWithTag(MapScreenTags.CAROUSEL).performTouchInput { swipeLeft() }
        compose.waitUntil(WAIT_MS) { ui.selectedBusinessId == segundo.id }
        compose.waitForIdle()

        assertEquals("el carrusel avisa una vez y el marcador no lo rebota", listOf(segundo.id), reintentos)
    }

    // ---- T-009: el detalle de get-by-id en la tarjeta ----

    @Test
    fun la_tarjeta_muestra_direccion_horario_telefono_y_servicios() {
        val detalle = BusinessDetailState.Loaded(
            address = "Calle Hidalgo 12, Centro",
            phone = "7711234567",
            schedule = listOf(ScheduleLine(0, "09:00–18:00"), ScheduleLine(5, "10:00–14:00")),
            services = listOf("Vacunación", "Baño")
        )
        show(MapSampleData.state.select(primero.id).copy(details = mapOf(primero.id to detalle)))

        compose.onNodeWithTag(MapScreenTags.BUSINESS_DETAIL).assertIsDisplayed()
        compose.onNodeWithText("Calle Hidalgo 12, Centro", substring = true).assertIsDisplayed()
        compose.onNodeWithText("7711234567", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Lunes · 09:00–18:00", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Sábado · 10:00–14:00", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Vacunación, Baño", substring = true).assertIsDisplayed()
    }

    @Test
    fun mientras_llega_el_detalle_la_tarjeta_lo_dice_y_sigue_usable() {
        show(MapSampleData.state.select(primero.id).copy(details = mapOf(primero.id to BusinessDetailState.Loading)))

        compose.onNodeWithText(context.getString(R.string.map_detail_loading)).assertIsDisplayed()
        compose.onNodeWithText(primero.name).assertIsDisplayed()
    }

    @Test
    fun si_el_detalle_falla_la_tarjeta_ofrece_reintentar_y_pide_el_mismo_negocio() {
        show(MapSampleData.state.select(primero.id).copy(details = mapOf(primero.id to BusinessDetailState.Failed)))

        compose.onNodeWithText(context.getString(R.string.map_detail_failed)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_retry)).performClick()

        assertEquals(listOf(primero.id), reintentos)
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
