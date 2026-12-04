package mx.petmate.app.ui.auth

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Bienvenida (spec 002, T-011): crear cuenta, entrar y "probar sin cuenta" solo si se ofrece. */
@RunWith(AndroidJUnit4::class)
class WelcomeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    @Test
    fun ofrece_crear_cuenta_y_entrar_y_cada_boton_avisa() {
        var register = 0
        var login = 0
        compose.setContent {
            PetMateEdelTheme { WelcomeScreen(onLoginClick = { login++ }, onRegisterClick = { register++ }) }
        }

        compose.onNodeWithText(text(R.string.welcome_register)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.welcome_login)).performScrollTo().performClick()

        assertEquals(1, register)
        assertEquals(1, login)
    }

    @Test
    fun sin_callback_de_demo_no_muestra_probar_sin_cuenta() {
        compose.setContent { PetMateEdelTheme { WelcomeScreen(onLoginClick = {}, onRegisterClick = {}) } }

        compose.onNodeWithText(text(R.string.welcome_demo)).assertDoesNotExist()
    }

    @Test
    fun con_callback_de_demo_lo_muestra_y_avisa() {
        var demo = 0
        compose.setContent {
            PetMateEdelTheme { WelcomeScreen(onLoginClick = {}, onRegisterClick = {}, onDemoClick = { demo++ }) }
        }

        compose.onNodeWithText(text(R.string.welcome_demo)).performScrollTo().performClick()

        assertEquals(1, demo)
    }

    @Test
    fun la_primera_pantalla_explica_el_carnet() {
        compose.setContent { PetMateEdelTheme { WelcomeScreen(onLoginClick = {}, onRegisterClick = {}) } }

        compose.onNodeWithText(text(R.string.welcome_slide1_title)).assertExists()
    }
}
