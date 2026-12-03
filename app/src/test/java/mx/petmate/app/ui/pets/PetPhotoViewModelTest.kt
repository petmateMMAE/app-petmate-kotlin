package mx.petmate.app.ui.pets

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Fotos de las mascotas: subida directa y cola sin red (spec 007, T-005 y T-006). */
class PetPhotoViewModelTest {

    private val moderation = mockk<ModerationGateway> {
        coEvery { moderateImage(any(), any()) } returns ModerationVerdict.Approved
    }

    @get:Rule
    val main = MainDispatcherRule()

    private val repo = mockk<PhotoRepository>(relaxed = true)
    private val jpeg = byteArrayOf(1, 2, 3)

    @Test
    fun `cargar guarda la URL y sin URL no cambia nada`() = runTest {
        coEvery { repo.petPhotoUrl("p1") } returns AppResult.Success("https://f/p1")
        coEvery { repo.petPhotoUrl("p2") } returns AppResult.Failure(AppError.Network)
        val vm = PetPhotoViewModel(repo, moderation)

        vm.load("p1")
        vm.load("p2")

        assertEquals(mapOf("p1" to "https://f/p1"), vm.state.value.urls)
    }

    @Test
    fun `una subida correcta deja la URL y apaga el estado de subiendo`() = runTest {
        coEvery { repo.uploadPetPhoto("p1", any(), any()) } returns AppResult.Success("https://f/nueva")
        val vm = PetPhotoViewModel(repo, moderation)

        vm.upload("p1", jpeg)

        assertEquals("https://f/nueva", vm.state.value.urls["p1"])
        assertFalse(vm.state.value.isUploading)
    }

    @Test
    fun `sin red la foto queda en cola y con otro error se marca fallida`() = runTest {
        coEvery { repo.uploadPetPhoto(any(), any(), any()) } returns AppResult.Failure(AppError.Network)
        coEvery { repo.queuePetPhoto("p1", any()) } returns AppResult.Success(Unit)
        val vm = PetPhotoViewModel(repo, moderation)
        vm.upload("p1", jpeg)
        assertTrue(vm.state.value.queued)
        assertFalse(vm.state.value.failed)

        coEvery { repo.uploadPetPhoto(any(), any(), any()) } returns AppResult.Failure(AppError.Server(400))
        vm.upload("p1", jpeg)
        assertTrue(vm.state.value.failed)
        assertFalse(vm.state.value.queued)
    }

    @Test
    fun `una mascota que aun no llega al servidor siempre va a la cola`() = runTest {
        coEvery { repo.uploadPetPhoto(any(), any(), any()) } returns AppResult.Failure(AppError.Server(404))
        coEvery { repo.queuePetPhoto("local-1", any()) } returns AppResult.Success(Unit)
        val vm = PetPhotoViewModel(repo, moderation)

        vm.upload("local-1", jpeg)

        assertTrue(vm.state.value.queued)
    }

    @Test
    fun `la foto del alta espera a que la mascota exista y luego sigue`() = runTest {
        coEvery { repo.uploadPetPhoto("p9", any(), any()) } returns AppResult.Success("https://f/9")
        val vm = PetPhotoViewModel(repo, moderation)
        vm.chooseForNewPet(jpeg)
        assertArrayEquals(jpeg, vm.state.value.forNewPet)

        var next = 0
        vm.attachToNewPet("p9") { next++ }

        assertEquals(1, next)
        assertNull(vm.state.value.forNewPet)
        coVerify(exactly = 1) { repo.uploadPetPhoto("p9", any(), any()) }
    }

    @Test
    fun `sin foto elegida en el alta continua directo`() = runTest {
        val vm = PetPhotoViewModel(repo, moderation)
        var next = 0

        vm.attachToNewPet("p9") { next++ }

        assertEquals(1, next)
        coVerify(exactly = 0) { repo.uploadPetPhoto(any(), any(), any()) }
    }

    @Test
    fun `una foto rechazada no se sube ni se encola`() {
        val repo = mockk<PhotoRepository>()
        coEvery { moderation.moderateImage(any(), any()) } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        val vm = PetPhotoViewModel(repo, moderation)

        vm.upload("p1", byteArrayOf(1))

        assertTrue(vm.state.value.rejected)
        coVerify(exactly = 0) { repo.uploadPetPhoto(any(), any(), any()) }
        coVerify(exactly = 0) { repo.queuePetPhoto(any(), any()) }
    }

    @Test
    fun `sin poder revisarla queda en la cola sin subirse`() {
        val repo = mockk<PhotoRepository>()
        coEvery { moderation.moderateImage(any(), any()) } returns ModerationVerdict.NotValidated
        coEvery { repo.queuePetPhoto(any(), any()) } returns AppResult.Success(Unit)
        val vm = PetPhotoViewModel(repo, moderation)

        vm.upload("p1", byteArrayOf(1))

        assertTrue(vm.state.value.queued)
        coVerify(exactly = 0) { repo.uploadPetPhoto(any(), any(), any()) }
    }
}
