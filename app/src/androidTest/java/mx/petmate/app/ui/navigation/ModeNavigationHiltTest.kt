package mx.petmate.app.ui.navigation

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import mx.petmate.app.MainActivity
import mx.petmate.app.R
import mx.petmate.app.data.local.PetDao
import mx.petmate.app.data.local.PetEntity
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.ui.business.ScanTags
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Alternancia real entre modo dueño y modo negocio con la actividad completa (spec 011, T-013, C-09, C-10). */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ModeNavigationHiltTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @Inject lateinit var store: SessionStore

    @Inject lateinit var auth: AuthRepository

    @Inject lateinit var petDao: PetDao

    private var scenario: ActivityScenario<MainActivity>? = null
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)
    private fun present(id: Int) =
        runCatching { compose.onAllNodes(hasText(text(id))).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Before
    fun setUp() {
        hilt.inject()
        store.clear()
        store.save(
            User("u1", "Mariana", "mariana@correo.com", isAffiliate = true, businessType = "veterinary"),
            "a",
            "r"
        )
    }

    @After
    fun tearDown() {
        scenario?.close()
        store.clear()
    }

    /** Abre la app con sesion y pasa al modo negocio como lo hace el boton de Perfil. */
    private fun launchInBusinessMode() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        auth.setBusinessMode(true)
    }

    @Test
    fun una_cuenta_con_negocio_en_modo_negocio_ve_el_indicador_y_no_la_barra_de_mascotas() {
        launchInBusinessMode()

        compose.waitUntil(10_000) { present(R.string.mode_to_owner) }
        assertEquals(false, present(R.string.tab_pets))
    }

    @Test
    fun mis_mascotas_lleva_al_modo_dueno_con_su_barra() {
        launchInBusinessMode()
        compose.waitUntil(10_000) { present(R.string.mode_to_owner) }

        compose.onNodeWithText(text(R.string.mode_to_owner)).performClick()
        compose.waitForIdle()
        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        assertEquals(false, present(R.string.mode_to_owner))
    }

    @Test
    fun el_boton_central_del_panel_abre_el_escaner() {
        launchInBusinessMode()
        compose.waitUntil(10_000) { present(R.string.mode_to_owner) }

        compose.onNodeWithText("Escanear QR de mascota").performClick()

        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(ScanTags.SCANNER)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun las_mascotas_siguen_ahi_despues_de_ir_al_modo_negocio_y_volver() {
        runBlocking {
            petDao.upsertAll(
                listOf(PetEntity("u1", "p-modo", "Nube", "dog", null, null, "female", syncedAtMillis = 1L))
            )
        }
        launchInBusinessMode()
        compose.waitUntil(10_000) { present(R.string.mode_to_owner) }

        compose.onNodeWithText(text(R.string.mode_to_owner)).performClick()
        compose.waitUntil(10_000) { present(R.string.tab_pets) }
        compose.onNodeWithText(text(R.string.tab_pets)).performClick()

        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Nube", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
