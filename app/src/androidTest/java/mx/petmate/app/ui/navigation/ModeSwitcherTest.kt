package mx.petmate.app.ui.navigation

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

/** Indicador del modo negocio y vuelta a las mascotas (spec 011, T-013). */
@RunWith(AndroidJUnit4::class)
class ModeSwitcherTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun el_indicador_dice_que_el_modo_negocio_esta_activo() {
        compose.setContent { PetMateEdelTheme { ModeSwitcher(onSwitchToOwner = {}) } }

        compose.onNodeWithText(context.getString(R.string.mode_business)).assertExists()
    }

    @Test
    fun con_mensajes_sin_leer_los_cuenta_junto_al_modo() {
        compose.setContent { PetMateEdelTheme { ModeSwitcher(onSwitchToOwner = {}, unread = 3) } }

        compose.onNodeWithText(
            context.getString(R.string.mode_business) + " · " + context.getString(R.string.mode_unread, 3)
        ).assertExists()
    }

    @Test
    fun mis_mascotas_vuelve_al_modo_dueno() {
        var switched = 0
        compose.setContent { PetMateEdelTheme { ModeSwitcher(onSwitchToOwner = { switched++ }) } }

        compose.onNodeWithText(context.getString(R.string.mode_to_owner)).performClick()

        assertEquals(1, switched)
    }
}
