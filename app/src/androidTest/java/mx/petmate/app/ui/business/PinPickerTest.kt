package mx.petmate.app.ui.business

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import mx.petmate.app.ui.map.MapCommands
import mx.petmate.app.ui.map.MapSurface
import mx.petmate.app.ui.map.MapSurfaceState
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Paso 3 de la afiliacion: el selector de pin con un mapa falso (spec 011, T-012). */
@RunWith(AndroidJUnit4::class)
class PinPickerTest {

    @get:Rule
    val compose = createComposeRule()

    private class FakeCommands(var center: Pair<Double, Double>? = null) : MapCommands {
        override fun zoomIn() = Unit
        override fun zoomOut() = Unit
        override fun center() = center
        override fun centerOn(latitude: Double, longitude: Double) = Unit
    }

    private val received = mutableListOf<MapSurfaceState>()
    private val fakeMap: MapSurface = { state, _ ->
        received += state
        Text("MAPA-FALSO")
    }

    private fun show(lat: Double, lng: Double, address: String, commands: MapCommands = FakeCommands()) =
        compose.setContent {
            PetMateEdelTheme { PinPicker(lat, lng, address, commands, hint = "Mueve el mapa", mapSurface = fakeMap) }
        }

    @Test
    fun monta_el_mapa_en_modo_seleccion_centrado_en_el_punto_recibido() {
        val commands = FakeCommands()
        show(19.4326, -99.1332, "Av. Reforma 10", commands)

        compose.onNodeWithText("MAPA-FALSO").assertIsDisplayed()
        val state = received.last()
        assertEquals(19.4326, state.camera.latitude, 0.0)
        assertEquals(-99.1332, state.camera.longitude, 0.0)
        assertFalse(state.showUserLocation)
        assertEquals(emptyList<Any>(), state.businesses)
        assertEquals(commands, state.commands)
    }

    @Test
    fun muestra_la_indicacion_y_la_direccion_para_que_el_usuario_la_verifique() {
        show(19.4, -99.1, "Av. Reforma 10, Centro")

        compose.onNodeWithText("Mueve el mapa").assertIsDisplayed()
        compose.onNodeWithText("Av. Reforma 10, Centro").assertIsDisplayed()
    }

    @Test
    fun sin_direccion_no_dibuja_la_fila_de_direccion_y_el_mapa_sigue_usable() {
        show(19.4, -99.1, "   ")

        compose.onNodeWithText("MAPA-FALSO").assertIsDisplayed()
        compose.onNodeWithText("Av. Reforma 10, Centro").assertDoesNotExist()
    }
}
