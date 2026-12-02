package mx.petmate.app.ui.components

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Componentes base: boton primario, campo de texto y estados de carga, vacio y error con reintento
 * (spec 001, T-021).
 */
@RunWith(AndroidJUnit4::class)
class BaseComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // ---- Boton primario ----

    @Test
    fun el_boton_responde_al_toque() {
        var toques = 0
        compose.setContent { PetMateEdelTheme { PetMateButton(text = "Guardar", onClick = { toques++ }) } }

        compose.onNodeWithText("Guardar").performClick()

        assertEquals(1, toques)
    }

    @Test
    fun un_boton_deshabilitado_no_dispara_la_accion() {
        var toques = 0
        compose.setContent {
            PetMateEdelTheme { PetMateButton(text = "Guardar", onClick = { toques++ }, enabled = false) }
        }

        compose.onNodeWithText("Guardar").assertIsNotEnabled()
        compose.onNodeWithText("Guardar").performClick()

        // Es lo que impide mandar dos veces un formulario mientras la primera peticion sigue en vuelo.
        assertEquals(0, toques)
    }

    @Test
    fun el_boton_cumple_el_area_tactil_minima() {
        compose.setContent { PetMateEdelTheme { PetMateButton(text = "Guardar", onClick = {}) } }

        // 48 dp es el minimo de accesibilidad de Android: por debajo, quien tiene el pulso inseguro falla el
        // toque una y otra vez.
        compose.onNodeWithText("Guardar").assertHeightIsAtLeast(48.dp)
    }

    // ---- Campo de texto ----

    @Test
    fun el_campo_muestra_su_etiqueta_y_su_error() {
        compose.setContent {
            PetMateEdelTheme {
                PetMateTextField(
                    value = "",
                    onValueChange = {},
                    label = "Correo",
                    error = UiText.Dynamic("Correo invalido"),
                )
            }
        }

        // Coincidencia EXACTA: como subcadena casaria tambien con "Correo invalido" y habria dos nodos.
        compose.onNodeWithText("Correo").assertIsDisplayed()
        compose.onNodeWithText("Correo invalido").assertIsDisplayed()
    }

    @Test
    fun el_campo_sin_error_no_muestra_mensaje() {
        compose.setContent {
            PetMateEdelTheme { PetMateTextField(value = "ana@example.com", onValueChange = {}, label = "Correo") }
        }

        compose.onNodeWithText("Correo invalido").assertDoesNotExist()
        compose.onNodeWithText("ana@example.com").assertIsEnabled()
    }

    // ---- Estados compartidos (carga, vacio y error con reintento) ----

    @Test
    fun estado_de_carga_anuncia_contenido_para_accesibilidad() {
        compose.setContent { PetMateEdelTheme { LoadingState() } }

        val descripcion = context.getString(R.string.state_loading_description)
        compose.onNodeWithContentDescription(descripcion).assertIsDisplayed()
    }

    @Test
    fun estado_vacio_muestra_titulo_mensaje_y_accion() {
        var toques = 0
        compose.setContent {
            PetMateEdelTheme {
                EmptyState(
                    title = "Sin mascotas",
                    message = "Agrega una mascota para empezar.",
                    actionLabel = "Agregar",
                    onAction = { toques++ },
                )
            }
        }

        compose.onNodeWithText("Sin mascotas").assertIsDisplayed()
        compose.onNodeWithText("Agrega una mascota para empezar.").assertIsDisplayed()
        compose.onNodeWithText("Agregar").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Agregar").performClick()

        assertEquals(1, toques)
    }

    @Test
    fun estado_de_error_muestra_mensaje_y_dispara_reintento() {
        var reintentos = 0
        compose.setContent {
            PetMateEdelTheme {
                RetryErrorState(
                    message = "Sin conexion al servidor.",
                    onRetry = { reintentos++ },
                )
            }
        }

        val reintentar = context.getString(R.string.action_retry)
        compose.onNodeWithText(context.getString(R.string.state_error_title)).assertIsDisplayed()
        compose.onNodeWithText("Sin conexion al servidor.").assertIsDisplayed()
        compose.onNodeWithText(reintentar).performClick()

        assertEquals(1, reintentos)
    }

    @Test
    fun boton_de_reintento_cumple_el_area_tactil_minima() {
        compose.setContent {
            PetMateEdelTheme {
                RetryErrorState(message = "Fallo temporal", onRetry = {})
            }
        }

        val reintentar = context.getString(R.string.action_retry)
        compose.onNodeWithText(reintentar).assertHeightIsAtLeast(48.dp)
    }
}
