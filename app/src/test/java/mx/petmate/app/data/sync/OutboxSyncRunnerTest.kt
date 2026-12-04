package mx.petmate.app.data.sync

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.HealthDao
import mx.petmate.app.data.local.PetDao
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.model.RecordOrigin
import mx.petmate.app.domain.model.Vaccine
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncOperation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ejecutor de la cola sin conexion (spec 005): orden, remapeo de ids, fallos y borrados locales. */
@OptIn(ExperimentalCoroutinesApi::class)
class OutboxSyncRunnerTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val io = dispatcher
        override val default = dispatcher
        override val main = dispatcher
    }
    private val dao = InMemorySyncOperationDao()
    private val outbox = SyncOutbox(dao, dispatchers)
    private val remote = mockk<PetRepository>()
    private val petDao = mockk<PetDao>(relaxed = true)
    private val healthDao = mockk<HealthDao>(relaxed = true)
    private val logger = mockk<Logger>(relaxed = true)
    private var owner: String? = "u1"

    private fun runner() = OutboxSyncRunner(
        outbox = outbox,
        planner = SyncScheduler(),
        tombstones = TombstoneStore(InMemoryTombstoneDao(), dispatchers) { 1L },
        sender = PetSyncSender(remote),
        operations = dao,
        petDao = petDao,
        healthDao = healthDao,
        currentUserId = { owner },
        logger = logger
    )

    private val localPet = SyncEntityRef(SyncEntityType.Pet, "local-1")
    private val localVaccine = SyncEntityRef(SyncEntityType.Vaccine, "local-v1")

    private fun createPetOp(at: Long = 1L) = SyncOperation(localPet, SyncAction.Create, """{"name":"Luna"}""", null, at)

    private fun createVaccineOp(at: Long = 2L) = SyncOperation(
        localVaccine,
        SyncAction.Create,
        """{"petId":"local-1","name":"Rabia","appliedOn":"2026-01-01"}""",
        localPet,
        at
    )

    private fun serverPet(id: String) = mockk<Pet> { coEvery { this@mockk.id } returns id }

    private fun serverVaccine(id: String) = Vaccine(id, "Rabia", "2026-01-01", null, null, null, RecordOrigin.Owner)

    @Test
    fun `mascota y vacuna creadas sin red se mandan en orden y la vacuna usa el id del servidor`() =
        runTest(dispatcher) {
            outbox.enqueue(createPetOp())
            outbox.enqueue(createVaccineOp())
            coEvery { remote.createPet(any()) } returns AppResult.Success(serverPet("srv-1"))
            coEvery { remote.addVaccine("srv-1", any()) } returns AppResult.Success(serverVaccine("srv-v1"))

            val sent = runner().run()

            assertEquals(2, sent)
            coVerify(exactly = 1) { remote.createPet(any()) }
            coVerify(exactly = 1) { remote.addVaccine("srv-1", any()) }
            coVerify(exactly = 0) { remote.addVaccine("local-1", any()) }
            coVerify { petDao.changeId("u1", "local-1", "srv-1") }
            coVerify { healthDao.changePetId("u1", "local-1", "srv-1") }
            coVerify { healthDao.changeVaccineId("u1", "local-v1", "srv-v1") }
            assertTrue(outbox.pending().isEmpty())
        }

    @Test
    fun `si la mascota falla la vacuna que depende de ella no se manda y todo queda en cola`() = runTest(dispatcher) {
        outbox.enqueue(createPetOp())
        outbox.enqueue(createVaccineOp())
        coEvery { remote.createPet(any()) } returns AppResult.Failure(AppError.Network)

        val sent = runner().run()

        assertEquals(0, sent)
        coVerify(exactly = 0) { remote.addVaccine(any(), any()) }
        assertEquals(2, dao.observeAll().first().size)
    }

    @Test
    fun `borrar una mascota que nunca llego al servidor no hace ninguna llamada remota`() = runTest(dispatcher) {
        outbox.enqueue(SyncOperation(localPet, SyncAction.Delete, "", null, 1L))

        val sent = runner().run()

        assertEquals(1, sent)
        coVerify(exactly = 0) { remote.deletePet(any()) }
        assertTrue(outbox.pending().isEmpty())
    }

    @Test
    fun `sin sesion no se manda nada`() = runTest(dispatcher) {
        owner = null
        outbox.enqueue(createPetOp())

        val sent = runner().run()

        assertEquals(0, sent)
        coVerify(exactly = 0) { remote.createPet(any()) }
        assertEquals(1, outbox.pending().size)
    }

    @Test
    fun `un cuerpo ilegible es error permanente y no tumba el ejecutor`() = runTest(dispatcher) {
        outbox.enqueue(SyncOperation(localPet, SyncAction.Create, "{no es json", null, 1L))

        val sent = runner().run()

        assertEquals(0, sent)
        coVerify(exactly = 0) { remote.createPet(any()) }
        assertTrue(outbox.pending().isEmpty())
    }
}
