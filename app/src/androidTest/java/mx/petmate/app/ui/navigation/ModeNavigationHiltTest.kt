package mx.petmate.app.ui.navigation

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
    private fun present(id: Int) = presentText(text(id))
    private fun presentText(label: String) =
        runCatching { compose.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    /** El panel del negocio es lo que identifica al modo negocio: ya no hay una barra superior con su nombre. */
    private fun inBusinessMode() = presentText(SCAN_BUTTON)

    /** El cambio de modo vive solo en Perfil, en la tarjeta "Ir a mis mascotas". */
    private fun goToOwnerFromProfile() {
        compose.onAllNodesWithText("Perfil").onFirst().performClick()
        compose.waitUntil(20_000) { presentText(TO_OWNER) }
        compose.onNodeWithText(TO_OWNER).performClick()
        compose.waitUntil(20_000) { present(R.string.tab_pets) }
    }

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
        compose.waitUntil(20_000) { present(R.string.tab_pets) }
        auth.setBusinessMode(true)
    }

    @Test
    fun una_cuenta_con_negocio_en_modo_negocio_ve_su_panel_y_no_la_barra_de_mascotas() {
        launchInBusinessMode()

        compose.waitUntil(20_000) { inBusinessMode() }
        assertEquals(false, present(R.string.tab_pets))
    }

    @Test
    fun ir_a_mis_mascotas_desde_perfil_lleva_al_modo_dueno_con_su_barra() {
        launchInBusinessMode()
        compose.waitUntil(20_000) { inBusinessMode() }

        goToOwnerFromProfile()

        assertEquals(false, inBusinessMode())
    }

    @Test
    fun el_boton_central_del_panel_abre_el_escaner() {
        launchInBusinessMode()
        compose.waitUntil(20_000) { inBusinessMode() }

        compose.onNodeWithText(SCAN_BUTTON).performClick()

        compose.waitUntil(20_000) {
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
        compose.waitUntil(20_000) { inBusinessMode() }

        goToOwnerFromProfile()
        compose.onNodeWithText(text(R.string.tab_pets)).performClick()

        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText("Nube", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val SCAN_BUTTON = "Escanear QR de mascota"
        const val TO_OWNER = "Ir a mis mascotas"
    }
}
