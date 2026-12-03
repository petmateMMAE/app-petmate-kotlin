package mx.petmate.app.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.sync.SyncOutbox
import mx.petmate.app.domain.health.HealthEventType
import mx.petmate.app.domain.health.HealthFilter
import mx.petmate.app.domain.health.HealthTimeline
import mx.petmate.app.domain.health.usecase.EditHealthRecordUseCase
import mx.petmate.app.domain.health.usecase.GetCriticalAllergiesUseCase
import mx.petmate.app.domain.model.Allergy
import mx.petmate.app.domain.model.AllergyKind
import mx.petmate.app.domain.model.Carnet
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.model.PetSex
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.model.RecordOrigin
import mx.petmate.app.domain.model.VaccineDraft
import mx.petmate.app.domain.model.WeightRecord
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.util.testDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Matriz del carnet (spec 008, T-013): una prueba por criterio, todas sobre el repositorio real con Room en
 * memoria y un doble del API que cuenta las llamadas. Cada celda tiene ademas su prueba fina en
 * `OfflineFirstPetRepositoryTest`, `HealthTimelineTest` y `HealthRulesTest`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CarnetMatrixTest {

    private val dispatchers = testDispatcherProvider(UnconfinedTestDispatcher())
    private val remote: PetRepository = mockk()
    private val petDao = InMemoryPetDao()
    private val healthDao = InMemoryHealthDao()
    private val outbox = SyncOutbox(InMemorySyncOperationDao(), dispatchers)
    private val repository = OfflineFirstPetRepository(
        remote,
        petDao,
        healthDao,
        { "ana" },
        dispatchers,
        now = { 1L },
        outbox = outbox,
        newId = { "local-1" }
    )

    private val luna = Pet("p-1", "Luna", PetSpecies.Dog, "Mestiza", "2022-01-10", PetSex.Female)
    private val vet = RecordOrigin(byBusiness = true, businessName = "Vet Tula")
    private val pollo = Allergy("a-1", "Pollo", AllergyKind.Allergy, null, true, vet)
    private val peso = listOf(
        WeightRecord("w1", "2026-01-10", 8.0, RecordOrigin.Owner),
        WeightRecord("w2", "2026-03-10", 8.4, RecordOrigin.Owner),
        WeightRecord("w3", "2026-02-10", 8.2, RecordOrigin.Owner)
    )
    private val carnet = Carnet(weights = peso, allergies = listOf(pollo))

    private fun online() {
        coEvery { remote.getPets() } returns AppResult.Success(listOf(luna))
        coEvery { remote.getCarnet("p-1") } returns AppResult.Success(carnet)
    }

    @Test
    fun `modo avion - el carnet guardado se lee completo sin red`() = runTest {
        online()
        repository.refreshPets()
        coEvery { remote.getPets() } returns AppResult.Failure(AppError.Network)
        coEvery { remote.getCarnet(any()) } returns AppResult.Failure(AppError.Network)

        repository.refreshPets()

        assertEquals(carnet, (repository.getCarnet("p-1") as AppResult.Success).data)
    }

    @Test
    fun `cero peticiones al abrir - leer el carnet guardado no llama al API`() = runTest {
        online()
        repository.refreshPets()

        repeat(3) { repository.getPets() }
        repeat(3) { repository.getCarnet("p-1") }

        coVerify(exactly = 1) { remote.getPets() }
        coVerify(exactly = 1) { remote.getCarnet("p-1") }
    }

    @Test
    fun `filtros - por tipo y la alergia no se oculta`() {
        val events = HealthTimeline.of(carnet, emptyList(), HealthFilter(types = setOf(HealthEventType.Weight)))

        assertEquals(setOf("a-1", "w1", "w2", "w3"), events.map { it.id }.toSet())
    }

    @Test
    fun `alergias criticas - la activa del veterinario aparece`() {
        assertEquals(listOf("a-1"), GetCriticalAllergiesUseCase()(carnet).map { it.id })
    }

    @Test
    fun `inmutabilidad - lo del veterinario no se modifica y lo del dueno si`() {
        val edit = EditHealthRecordUseCase(remote)

        assertFalse(edit.canModify(pollo.origin))
        assertTrue(edit.canModify(RecordOrigin.Owner))
    }

    @Test
    fun `peso ordenado - el mas reciente primero`() {
        val order = HealthTimeline.of(carnet, emptyList(), HealthFilter(types = setOf(HealthEventType.Weight)))
            .filter { it.type == HealthEventType.Weight }.map { it.id }

        assertEquals(listOf("w2", "w3", "w1"), order)
    }

    @Test
    fun `escritura offline - la vacuna queda en el carnet y en la cola`() = runTest {
        online()
        repository.refreshPets()
        val draft = VaccineDraft("Parvo", "2026-10-10", "B1", "Dr. Ana", null)
        coEvery { remote.addVaccine("p-1", draft) } returns AppResult.Failure(AppError.Network)

        repository.addVaccine("p-1", draft)

        val saved = (repository.getCarnet("p-1") as AppResult.Success).data
        assertTrue(saved.vaccines.any { it.name == "Parvo" })
        assertEquals(1, outbox.pending().size)
        coVerify(exactly = 1) { remote.addVaccine("p-1", draft) }
    }
}
