package mx.petmate.app.ui.components.permissions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Degradación de ubicación (spec 003, T-006, R-05): sin permiso el mapa sigue servible.
 *
 * El componente es puro: recibe una función y la llama. No pide el permiso al dibujarse, y eso es
 * justamente la mitad del criterio, así que se comprueba contando las llamadas.
 */
@RunWith(AndroidJUnit4::class)
class LocationFallbackTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(): () -> Int {
        var clicks = 0
        compose.setContent {
            PetMateEdelTheme {
                LocationFallback(onUseLocation = { clicks += 1 })
            }
        }
        return { clicks }
    }

    @Test
    fun explica_que_se_pierde_y_que_queda_disponible() {
        show()

        compose.onNodeWithText(context.getString(R.string.permission_fallback_location_title)).assertIsDisplayed()
        // El cuerpo es el que nombra las alternativas: moverse, buscar por nombre y la lista.
        compose.onNodeWithText(context.getString(R.string.permission_fallback_location_body)).assertIsDisplayed()
    }

    @Test
    fun ofrece_activar_la_ubicacion_y_avisa_al_tocarla() {
        val clicks = show()

        compose.onNodeWithTag(PermissionFallbackTags.ACTION).assertIsDisplayed()
        compose.onNodeWithTag(PermissionFallbackTags.ACTION).performClick()

        assertEquals(1, clicks())
    }

    @Test
    fun dibujarse_no_pide_el_permiso() {
        // R-05: el aviso no vuelve a pedir el permiso en cada intento, solo si el usuario lo toca.
        val clicks = show()

        compose.onNodeWithTag(PermissionFallbackTags.NOTICE).assertIsDisplayed()
        assertEquals(0, clicks())
    }

    @Test
    fun el_aviso_no_bloquea_la_pantalla() {
        // No es un diálogo: es un aviso en línea, así que no hay nada modal que tapar.
        show()

        compose.onNodeWithTag(PermissionFallbackTags.NOTICE).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.permission_fallback_location_action)).assertIsDisplayed()
    }
}
