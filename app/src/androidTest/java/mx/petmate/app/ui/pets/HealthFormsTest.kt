package mx.petmate.app.ui.pets

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.health.ConditionSince
import mx.petmate.app.domain.model.Allergy
import mx.petmate.app.domain.model.AllergyDraft
import mx.petmate.app.domain.model.AllergyKind
import mx.petmate.app.domain.model.Carnet
import mx.petmate.app.domain.model.Deworming
import mx.petmate.app.domain.model.DewormingDraft
import mx.petmate.app.domain.model.DewormingType
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.model.PetDraft
import mx.petmate.app.domain.model.PetQr
import mx.petmate.app.domain.model.PetSex
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.model.RecordOrigin
import mx.petmate.app.domain.model.Vaccine
import mx.petmate.app.domain.model.VaccineDraft
import mx.petmate.app.domain.model.WeightRecord
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Formularios de vacuna, desparasitacion, peso y alergia (spec 008, T-008, T-009 y T-010), con el ViewModel real. */
@RunWith(AndroidJUnit4::class)
class HealthFormsTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private class FakeRepo(var carnet: Carnet = Carnet()) : PetRepository {
        val vaccines = mutableListOf<VaccineDraft>()
        val dewormings = mutableListOf<DewormingDraft>()
        val weights = mutableListOf<Double>()
        val allergies = mutableListOf<Pair<String?, AllergyDraft>>()
        private val pet = Pet("p1", "Nube", PetSpecies.Dog, "Criollo", "2023-01-15", PetSex.Female)

        override suspend fun getPets() = AppResult.Success(listOf(pet))
        override suspend fun getPet(id: String) = AppResult.Success(pet)
        override suspend fun createPet(draft: PetDraft): AppResult<Pet> = error("no se usa")
        override suspend fun updatePet(id: String, draft: PetDraft): AppResult<Pet> = error("no se usa")
        override suspend fun deletePet(id: String): AppResult<Unit> = error("no se usa")
        override suspend fun getQr(petId: String): AppResult<PetQr> = error("no se usa")
        override suspend fun regenerateQr(petId: String): AppResult<PetQr> = error("no se usa")
        override suspend fun getCarnet(petId: String) = AppResult.Success(carnet)
        override suspend fun addVaccine(petId: String, draft: VaccineDraft): AppResult<Vaccine> {
            vaccines += draft
            return AppResult.Success(
                Vaccine("v", draft.name, draft.appliedOn, null, null, draft.nextDoseOn, RecordOrigin.Owner)
            )
        }
        override suspend fun deleteVaccine(id: String): AppResult<Unit> = error("no se usa")
        override suspend fun addDeworming(petId: String, draft: DewormingDraft): AppResult<Deworming> {
            dewormings += draft
            return AppResult.Success(
                Deworming("d", draft.product, draft.appliedOn, draft.type, null, null, RecordOrigin.Owner)
            )
        }
        override suspend fun deleteDeworming(id: String): AppResult<Unit> = error("no se usa")
        override suspend fun addWeight(petId: String, measuredOn: String, kilograms: Double): AppResult<WeightRecord> {
            weights += kilograms
            return AppResult.Success(WeightRecord("w", measuredOn, kilograms, RecordOrigin.Owner))
        }
        override suspend fun addAllergy(petId: String, draft: AllergyDraft): AppResult<Allergy> {
            allergies += null to draft
            return AppResult.Success(Allergy("a", draft.name, draft.kind, null, draft.active, RecordOrigin.Owner))
        }
        override suspend fun updateAllergy(id: String, draft: AllergyDraft): AppResult<Allergy> {
            allergies += id to draft
            return AppResult.Success(Allergy(id, draft.name, draft.kind, null, draft.active, RecordOrigin.Owner))
        }
    }

    private fun viewModel(repo: FakeRepo) =
        PetCarnetViewModel(repo, SavedStateHandle(mapOf(PetFormViewModel.ARG_PET_ID to "p1")))

    @Test
    fun la_vacuna_elegida_se_guarda_con_su_fecha_y_avisa_que_termino() {
        val repo = FakeRepo()
        var saved = 0
        compose.setContent { PetMateEdelTheme { VaccineFormScreen(viewModel(repo), {}, { saved++ }) } }

        compose.onNodeWithText("Rabia").performClick()
        compose.onNodeWithText(text(R.string.vaccine_save)).performClick()

        compose.waitUntil(5_000) { saved > 0 }
        assertEquals(listOf("Rabia"), repo.vaccines.map { it.name })
        assertTrue(repo.vaccines.single().appliedOn.isNotBlank())
    }

    @Test
    fun sin_elegir_vacuna_no_guarda_nada() {
        val repo = FakeRepo()
        var saved = 0
        compose.setContent { PetMateEdelTheme { VaccineFormScreen(viewModel(repo), {}, { saved++ }) } }

        compose.onNodeWithText(text(R.string.vaccine_save)).performClick()
        compose.waitForIdle()

        assertTrue(repo.vaccines.isEmpty())
        assertEquals(0, saved)
    }

    @Test
    fun otra_vacuna_pide_el_nombre_y_lo_guarda() {
        val repo = FakeRepo()
        var saved = 0
        compose.setContent { PetMateEdelTheme { VaccineFormScreen(viewModel(repo), {}, { saved++ }) } }

        compose.onNodeWithText(text(R.string.vaccine_other)).performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Leishmania")
        compose.onNodeWithText(text(R.string.vaccine_save)).performClick()

        compose.waitUntil(5_000) { saved > 0 }
        assertEquals("Leishmania", repo.vaccines.single().name)
    }

    @Test
    fun la_desparasitacion_distingue_el_tipo_y_guarda_el_producto() {
        val repo = FakeRepo()
        var saved = 0
        compose.setContent { PetMateEdelTheme { DewormFormScreen(viewModel(repo), {}, { saved++ }) } }

        compose.onNodeWithText(text(R.string.deworm_external)).performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Pipeta")
        compose.onNodeWithText(text(R.string.deworm_save)).performClick()

        compose.waitUntil(5_000) { saved > 0 }
        val draft = repo.dewormings.single()
        assertEquals("Pipeta", draft.product)
        assertEquals(DewormingType.External, draft.type)
    }

    @Test
    fun la_desparasitacion_sin_producto_no_se_guarda() {
        val repo = FakeRepo()
        compose.setContent { PetMateEdelTheme { DewormFormScreen(viewModel(repo), {}, {}) } }

        compose.onNodeWithText(text(R.string.deworm_save)).performClick()
        compose.waitForIdle()

        assertTrue(repo.dewormings.isEmpty())
    }

    @Test
    fun el_peso_arranca_en_el_ultimo_registro_y_se_guarda_con_lo_que_marca_el_selector() {
        val repo = FakeRepo(
            Carnet(
                weights = listOf(
                    WeightRecord("w1", "2026-01-10", 8.0, RecordOrigin.Owner),
                    WeightRecord("w2", "2026-03-10", 8.4, RecordOrigin.Owner)
                )
            )
        )
        compose.setContent { PetMateEdelTheme { WeightScreen(viewModel(repo), false, {}, {}) } }

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text(R.string.weight_save))).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(text(R.string.weight_more)).performClick()
        compose.onNodeWithText(text(R.string.weight_save)).performScrollTo().performClick()

        compose.waitUntil(5_000) { repo.weights.isNotEmpty() }
        assertEquals(8.5, repo.weights.single(), 0.001)
    }

    @Test
    fun la_alergia_se_guarda_con_su_nombre_y_tipo() {
        val repo = FakeRepo()
        var saved = 0
        compose.setContent { PetMateEdelTheme { AllergyFormScreen(viewModel(repo), null, {}, { saved++ }) } }

        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Pollo")
        compose.onNodeWithText(text(R.string.allergy_kind_condition)).performClick()
        compose.onNodeWithText(text(R.string.allergy_save)).performClick()

        compose.waitUntil(5_000) { saved > 0 }
        val (id, draft) = repo.allergies.single()
        assertEquals(null, id)
        assertEquals("Pollo", draft.name)
        assertEquals(AllergyKind.Condition, draft.kind)
    }

    @Test
    fun al_editar_una_alergia_se_carga_y_se_actualiza_la_misma() {
        val repo =
            FakeRepo(
                Carnet(allergies = listOf(Allergy("a9", "Polen", AllergyKind.Allergy, null, true, RecordOrigin.Owner)))
            )
        var saved = 0
        compose.setContent { PetMateEdelTheme { AllergyFormScreen(viewModel(repo), "a9", {}, { saved++ }) } }

        compose.onNodeWithText("Polen").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.allergy_save)).performClick()

        compose.waitUntil(5_000) { saved > 0 }
        assertEquals("a9", repo.allergies.single().first)
        assertEquals("Polen", repo.allergies.single().second.name)
    }

    @Test
    fun una_condicion_con_fecha_la_muestra_al_editar_y_la_conserva_al_guardar() {
        val stored = ConditionSince.compose("2025-03-01", "Cojea de atras")
        val repo = FakeRepo(
            Carnet(
                allergies = listOf(Allergy("c1", "Displasia", AllergyKind.Condition, stored, true, RecordOrigin.Owner))
            )
        )
        var saved = 0
        compose.setContent { PetMateEdelTheme { AllergyFormScreen(viewModel(repo), "c1", {}, { saved++ }) } }

        compose.onNodeWithText("Displasia").assertIsDisplayed()
        compose.onNodeWithText("Cojea de atras").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.allergy_save)).performClick()

        compose.waitUntil(5_000) { saved > 0 }
        val draft = repo.allergies.single().second
        assertEquals("2025-03-01", ConditionSince.split(draft.notes).since)
        assertEquals("Cojea de atras", ConditionSince.split(draft.notes).notes)
    }
}
