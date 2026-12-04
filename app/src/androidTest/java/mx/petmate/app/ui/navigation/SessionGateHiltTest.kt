package mx.petmate.app.ui.navigation

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import mx.petmate.app.MainActivity
import mx.petmate.app.R
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.User
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guardas de sesion con la actividad real y Hilt de pruebas (spec 002, T-016, C-07).
 * La sesion se guarda en el almacenamiento cifrado real; el servidor es el repositorio de ejemplo.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SessionGateHiltTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @Inject lateinit var store: SessionStore

    private var scenario: ActivityScenario<MainActivity>? = null
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)
    private fun present(id: Int) =
        runCatching { compose.onAllNodes(hasText(text(id))).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Before
    fun setUp() {
        hilt.inject()
        store.clear()
    }

    @After
    fun tearDown() {
        scenario?.close()
        store.clear()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun saveSession() = store.save(User("u1", "Mariana", "mariana@correo.com"), "access", "refresh")

    @Test
    fun una_sesion_guardada_entra_al_grafo_principal_sin_pasar_por_la_bienvenida() {
        saveSession()
        launch()

        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        assertEquals(false, present(R.string.welcome_login))
        assertEquals(false, present(R.string.splash_tap_to_start))
    }

    @Test
    fun sin_sesion_guardada_entra_al_grafo_de_identidad() {
        launch()

        compose.waitUntil(10_000) { present(R.string.splash_tap_to_start) }
        assertEquals(false, present(R.string.tab_pets))
    }

    @Test
    fun la_sesion_sobrevive_a_recrear_la_actividad_sin_mostrar_el_login() {
        saveSession()
        launch()
        compose.waitUntil(10_000) { present(R.string.tab_pets) }

        scenario!!.recreate()

        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        assertEquals(false, present(R.string.welcome_login))
    }

    @Test
    fun tras_autenticarse_atras_no_vuelve_al_login() {
        launch()
        compose.waitUntil(10_000) { present(R.string.splash_tap_to_start) }
        compose.onNodeWithText(text(R.string.splash_tap_to_start)).performClick()
        compose.waitUntil(10_000) { present(R.string.welcome_login) }
        compose.onNodeWithText(text(R.string.welcome_login)).performScrollTo().performClick()

        compose.waitUntil(10_000) { present(R.string.login_submit) }
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput(mx.petmate.app.domain.model.DemoAccount.EMAIL)
        fields[1].performTextInput(mx.petmate.app.domain.model.DemoAccount.PASSWORD)
        compose.onNodeWithText(text(R.string.login_submit)).performClick()
        compose.waitUntil(10_000) { present(R.string.tab_pets) }

        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(false, present(R.string.login_submit))
        assertEquals(false, present(R.string.welcome_login))
        assertTrue(scenario!!.state != Lifecycle.State.RESUMED || present(R.string.tab_pets))
    }
}
