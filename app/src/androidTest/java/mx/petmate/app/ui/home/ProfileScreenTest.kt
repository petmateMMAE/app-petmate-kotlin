package mx.petmate.app.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
 * Perfil con perfil de dueño y de afiliado (spec 017, T-012, C-13).
 *
 * El contador de «personas que vieron tu perfil» se retiró (Q-07, 01/12/2026): no hay endpoint que lo alimente.
 * La prueba comprueba lo que sí hay: los datos del usuario, la invitación a afiliarse solo para el dueño y el
 * cambio de modo solo para el afiliado.
 */
@RunWith(AndroidJUnit4::class)
class ProfileScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(isGuest: Boolean = false, isAffiliate: Boolean, actions: ProfileActions = ProfileActions()) {
        compose.setContent {
            PetMateEdelTheme {
                ProfileContent(
                    isGuest = isGuest,
                    name = "Ana Lopez",
                    email = "ana@correo.mx",
                    isAffiliate = isAffiliate,
                    isLoggingOut = false,
                    actions = actions,
                    onConfirmLogout = {}
                )
            }
        }
    }

    @Test
    fun un_dueno_ve_sus_datos_y_la_invitacion_a_afiliar_su_negocio() {
        var afiliar = 0
        show(isAffiliate = false, actions = ProfileActions(onAffiliateClick = { afiliar += 1 }))

        compose.onNodeWithText("Ana Lopez").assertIsDisplayed()
        compose.onNodeWithText("ana@correo.mx").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.profile_affiliate_title)).performClick()
        assertEquals(1, afiliar)
    }

    @Test
    fun un_afiliado_ve_el_cambio_de_modo_y_no_la_invitacion() {
        var cambios = 0
        show(isAffiliate = true, actions = ProfileActions(onSwitchModeClick = { cambios += 1 }))

        compose.onNodeWithText("Ana Lopez").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.profile_affiliate_title)).assertDoesNotExist()
        compose.onNodeWithText("Ir a mi negocio").performClick()
        assertEquals(1, cambios)
    }

    @Test
    fun un_dueno_no_ve_un_contador_de_visitas() = sinVisitas(afiliado = false)

    @Test
    fun un_afiliado_tampoco_lo_ve_porque_Q07_lo_quito() = sinVisitas(afiliado = true)

    // Q-07: se quito. Si alguien lo reintroduce sin endpoint, estas pruebas se lo recuerdan.
    private fun sinVisitas(afiliado: Boolean) {
        show(isAffiliate = afiliado)
        compose.onNodeWithText("vieron tu perfil", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("visitas", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun el_modo_demo_invita_a_crear_cuenta_en_lugar_de_mostrar_datos() {
        show(isGuest = true, isAffiliate = false)

        compose.onNodeWithText("ana@correo.mx").assertDoesNotExist()
    }
}
