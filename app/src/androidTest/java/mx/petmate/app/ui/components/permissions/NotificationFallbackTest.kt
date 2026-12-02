package mx.petmate.app.ui.components.permissions

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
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
 * Degradación de notificaciones (spec 003, T-008, C-06 y R-08).
 *
 * Lo que de verdad hay que demostrar es que **sin el permiso la app sigue usable**: el aviso es una
 * fila en línea, no un diálogo, así que el contenido que tiene debajo se sigue viendo y se puede
 * tocar. Y que **el permiso no se pide al dibujarse**: solo si el usuario toca la acción. Eso se
 * comprueba contando las llamadas, no mirando el texto.
 */
@RunWith(AndroidJUnit4::class)
class NotificationFallbackTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Muestra el aviso con contenido debajo, para poder comprobar que no tapa nada. */
    private fun show(): () -> Int {
        var enables = 0
        compose.setContent {
            PetMateEdelTheme {
                Column {
                    NotificationFallback(onEnable = { enables += 1 })
                    Text("recordatorio de vacuna")
                }
            }
        }
        return { enables }
    }

    @Test
    fun explica_que_los_avisos_se_ven_dentro_de_la_app() {
        show()

        compose.onNodeWithText(context.getString(R.string.permission_fallback_notifications_title))
            .assertIsDisplayed()
        // El cuerpo es el que dice donde quedan los recordatorios: en la pantalla de inicio.
        compose.onNodeWithText(context.getString(R.string.permission_fallback_notifications_body))
            .assertIsDisplayed()
    }

    @Test
    fun dibujarse_no_pide_el_permiso() {
        // C-06 y R-08: el permiso se pide cuando la pantalla activa notificaciones, nunca al
        // aparecer. Si algun dia alguien mete la solicitud en un LaunchedEffect, esto falla solo.
        val enables = show()

        compose.onNodeWithTag(PermissionFallbackTags.NOTICE).assertIsDisplayed()
        assertEquals(0, enables())
    }

    @Test
    fun ofrece_activarlas_y_avisa_una_sola_vez_por_toque() {
        val enables = show()

        compose.onNodeWithTag(PermissionFallbackTags.ACTION).performClick()
        assertEquals(1, enables())

        // Un segundo toque es un segundo aviso, no uno acumulado ni ninguno: quien lo consume
        // decide si vuelve a pedir el permiso o manda a ajustes (T-004 cuenta las negativas).
        compose.onNodeWithTag(PermissionFallbackTags.ACTION).performClick()
        assertEquals(2, enables())
    }

    @Test
    fun la_app_sigue_usable_con_el_aviso_puesto() {
        // R-08: sin el permiso la app no se bloquea. El aviso es una fila en linea, asi que el
        // contenido de la pantalla se sigue viendo debajo; un dialogo lo habria tapado.
        show()

        compose.onNodeWithTag(PermissionFallbackTags.NOTICE).assertIsDisplayed()
        compose.onNodeWithText("recordatorio de vacuna").assertIsDisplayed()
    }
}
