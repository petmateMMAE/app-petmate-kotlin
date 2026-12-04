package mx.petmate.app.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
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

/** Enlaces `petmate://` que abren la app con sesion (spec 006, T-006, C-05, C-06). */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class DeepLinkHiltTest {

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
        store.save(User("u1", "Mariana", "mariana@correo.com"), "a", "r")
    }

    @After
    fun tearDown() {
        scenario?.close()
        store.clear()
    }

    private fun open(link: String) {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(link)
        ).setClassName(context.packageName, MainActivity::class.java.name)
        scenario = ActivityScenario.launch(intent)
    }

    @Test
    fun un_destino_desconocido_abre_el_inicio_sin_cerrar_la_app() {
        open("petmate://nada/123")

        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        assertTrue(scenario!!.state.isAtLeast(Lifecycle.State.STARTED))
    }

    @Test
    fun el_enlace_del_mapa_abre_el_inicio() {
        open("petmate://map")

        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        assertTrue(scenario!!.state.isAtLeast(Lifecycle.State.STARTED))
    }

    @Test
    fun un_enlace_de_mascota_sale_del_inicio_y_la_app_sigue_viva() {
        open("petmate://pet/abc-123")

        compose.waitUntil(10_000) { !present(R.string.tab_pets) }
        assertEquals(false, present(R.string.welcome_login))
        assertTrue(scenario!!.state.isAtLeast(Lifecycle.State.STARTED))
    }

    @Test
    fun un_enlace_de_chat_sale_del_inicio_y_la_app_sigue_viva() {
        open("petmate://chat/abc-123")

        compose.waitUntil(10_000) { !present(R.string.tab_pets) }
        assertEquals(false, present(R.string.welcome_login))
        assertTrue(scenario!!.state.isAtLeast(Lifecycle.State.STARTED))
    }
}
