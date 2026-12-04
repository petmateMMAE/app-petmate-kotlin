package mx.petmate.app.ui.sharing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.NearbyBusiness
import mx.petmate.app.domain.model.PetQr
import mx.petmate.app.domain.model.ShareDuration
import mx.petmate.app.domain.model.SharedData
import mx.petmate.app.ui.business.ShareUiState
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Selector de negocio y pantalla de compartir sin ViewModel (spec 009, T-004 y T-008). */
@RunWith(AndroidJUnit4::class)
class ShareScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private val vet = NearbyBusiness("b1", "Vet San Marcos", BusinessKind.Veterinary, true, emptyList(), 600.0, null)
    private val vet2 = NearbyBusiness("b2", "Vet Centro", BusinessKind.Veterinary, false, emptyList(), 1200.0, null)
    private val pets = listOf(ShareablePet("p1", "Nube"), ShareablePet("p2", "Toby"))
    private val qr = PetQr("p1", "token-123", "PM-7K3Q")

    private fun selector(
        businesses: List<NearbyBusiness> = listOf(vet, vet2),
        selected: String? = null,
        loading: Boolean = false,
        failed: Boolean = false,
        onSelect: (String?) -> Unit = {},
        onRetry: () -> Unit = {}
    ) = compose.setContent {
        PetMateEdelTheme { BusinessSelector(businesses, selected, loading, failed, onSelect, onRetry) }
    }

    private fun content(
        state: ShareUiState,
        callbacks: ShareCallbacks = ShareCallbacks(),
        petId: String = "p1",
        qr: PetQr? = null
    ) = compose.setContent { PetMateEdelTheme { ShareContent(state, petId, pets, qr, callbacks) } }

    @Test
    fun el_selector_muestra_los_negocios_y_la_opcion_de_cualquier_veterinaria() {
        selector()

        compose.onNodeWithText("Vet San Marcos").assertIsDisplayed()
        compose.onNodeWithText("Vet Centro").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.share_any_title)).assertIsDisplayed()
    }

    @Test
    fun elegir_un_negocio_o_la_opcion_de_cualquiera_avisa_con_su_id() {
        val chosen = mutableListOf<String?>()
        selector(onSelect = { chosen += it })

        compose.onNodeWithText("Vet Centro").performClick()
        compose.onNodeWithText(text(R.string.share_any_title)).performClick()

        assertEquals(listOf<String?>("b2", null), chosen)
    }

    @Test
    fun un_directorio_vacio_lo_dice_y_sigue_ofreciendo_cualquiera() {
        selector(businesses = emptyList())

        compose.onNodeWithText(text(R.string.share_vets_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.share_any_title)).assertIsDisplayed()
    }

    @Test
    fun un_error_de_directorio_muestra_el_aviso_y_reintentar_funciona() {
        var retries = 0
        selector(businesses = emptyList(), failed = true, onRetry = { retries++ })

        compose.onNodeWithText(text(R.string.share_vets_error)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.share_vets_retry)).performClick()

        assertEquals(1, retries)
        compose.onNodeWithText(text(R.string.share_vets_empty)).assertDoesNotExist()
    }

    @Test
    fun con_dos_mascotas_se_puede_elegir_otra() {
        val picked = mutableListOf<String>()
        content(ShareUiState(loadingVets = false), ShareCallbacks(onSelectPet = { picked += it }))

        compose.onNodeWithText(text(R.string.share_step_pet)).assertIsDisplayed()
        compose.onNodeWithText("Toby").performClick()

        assertEquals(listOf("p2"), picked)
    }

    @Test
    fun el_formulario_deja_alternar_lo_que_se_comparte_y_compartir() {
        val toggled = mutableListOf<SharedData>()
        var shared = 0
        content(ShareUiState(loadingVets = false), ShareCallbacks(onToggle = { toggled += it }, onShare = { shared++ }))

        compose.onNodeWithText(text(R.string.share_item_consultations)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.share_action)).performClick()

        assertEquals(listOf(SharedData.Consultations), toggled)
        assertEquals(1, shared)
    }

    @Test
    fun la_duracion_se_elige_entre_las_tres_que_acepta_el_backend() {
        val picked = mutableListOf<ShareDuration>()
        content(ShareUiState(loadingVets = false), ShareCallbacks(onDuration = { picked += it }))

        compose.onNodeWithText(text(R.string.share_duration_30_minutes)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.share_duration_7_days)).performScrollTo().performClick()

        assertEquals(listOf(ShareDuration.ThirtyMinutes, ShareDuration.SevenDays), picked)
    }

    @Test
    fun sin_red_explica_el_error_y_ofrece_mostrar_el_qr_vigente() {
        var current = 0
        content(
            ShareUiState(loadingVets = false, offline = true, error = "Sin conexion"),
            ShareCallbacks(onShowCurrentQr = { current++ })
        )

        compose.onNodeWithText("Sin conexion").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.share_show_current_qr)).performClick()

        assertEquals(1, current)
    }

    @Test
    fun al_compartir_muestra_el_qr_con_su_codigo_corto_y_la_cuenta_regresiva() {
        content(
            ShareUiState(loadingVets = false, sharedWith = "Vet Centro", expiresAt = "2099-01-01T00:00:00Z"),
            qr = qr
        )

        compose.onNodeWithText("PM-7K3Q").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.share_done_title)).assertIsDisplayed()
        compose.onNodeWithTag(ShareCountdownTags.LABEL).assertExists()
    }

    @Test
    fun una_autorizacion_vencida_deja_de_mostrar_el_qr() {
        content(
            ShareUiState(loadingVets = false, sharedWith = "Vet Centro", expiresAt = "2000-01-01T00:00:00Z"),
            qr = qr
        )

        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("PM-7K3Q")).fetchSemanticsNodes().isEmpty()
        }
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("PM-7K3Q")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun sin_qr_cargado_avisa_que_se_abra_desde_el_carnet() {
        content(
            ShareUiState(loadingVets = false, sharedWith = "Vet Centro", expiresAt = "2099-01-01T00:00:00Z"),
            qr = null
        )

        compose.onNodeWithText(text(R.string.share_qr_unavailable)).assertIsDisplayed()
    }
}
