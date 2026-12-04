package mx.petmate.app.ui.navigation

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import mx.petmate.app.MainActivity
import mx.petmate.app.R
import mx.petmate.app.data.session.SessionStore
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Navegacion entre dos destinos que sobrevive a un cambio de configuracion (spec 001, T-022, C-13): bienvenida ->
 * inicio de sesion, se recrea la actividad y la pila sigue igual; atras regresa a la bienvenida.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class NavigationTest {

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

    @Test
    fun la_pila_de_navegacion_sobrevive_a_recrear_la_actividad() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) { present(R.string.splash_tap_to_start) }
        compose.onNodeWithText(text(R.string.splash_tap_to_start)).performClick()
        compose.waitUntil(10_000) { present(R.string.welcome_login) }
        compose.onNodeWithText(text(R.string.welcome_login)).performScrollTo().performClick()
        compose.waitUntil(10_000) { present(R.string.login_submit) }

        scenario!!.recreate()

        compose.waitUntil(10_000) { present(R.string.login_submit) }
        assertFalse(present(R.string.splash_tap_to_start))
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(10_000) { present(R.string.welcome_login) }
        assertTrue(present(R.string.welcome_login))
    }
}
