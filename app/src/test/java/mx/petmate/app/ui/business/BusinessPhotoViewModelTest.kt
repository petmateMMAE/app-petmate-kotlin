package mx.petmate.app.ui.business

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Foto del local (spec 011, A-11): moderada antes de subir, con su URL publica. */
class BusinessPhotoViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val moderation = mockk<ModerationGateway> {
        coEvery { moderateImage(any(), any()) } returns ModerationVerdict.Approved
    }
    private val repo = mockk<PhotoRepository>(relaxed = true) {
        every { savedBusinessPhoto() } returns null
    }
    private val jpeg = byteArrayOf(1, 2, 3)

    @Test
    fun `arranca con la ultima foto que se subio desde este telefono`() {
        every { repo.savedBusinessPhoto() } returns "https://f/guardada.jpg"

        assertEquals("https://f/guardada.jpg", BusinessPhotoViewModel(repo, moderation).state.value.url)
    }

    @Test
    fun `una subida correcta deja la URL y apaga el estado de subiendo`() = runTest {
        coEvery { repo.uploadBusinessPhoto(any(), any()) } returns AppResult.Success("https://f/nueva.jpg")
        val vm = BusinessPhotoViewModel(repo, moderation)

        vm.upload(jpeg)

        assertEquals("https://f/nueva.jpg", vm.state.value.url)
        assertFalse(vm.state.value.isUploading)
        assertFalse(vm.state.value.failed)
    }

    @Test
    fun `una foto que el moderador rechaza no se sube y se avisa`() = runTest {
        coEvery { moderation.moderateImage(any(), any()) } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        val vm = BusinessPhotoViewModel(repo, moderation)

        vm.upload(jpeg)

        assertTrue(vm.state.value.rejected)
        assertNull(vm.state.value.url)
        assertFalse(vm.state.value.isUploading)
    }

    @Test
    fun `un error del servidor marca la subida como fallida`() = runTest {
        coEvery { repo.uploadBusinessPhoto(any(), any()) } returns AppResult.Failure(AppError.Server(500))
        val vm = BusinessPhotoViewModel(repo, moderation)

        vm.upload(jpeg)

        assertTrue(vm.state.value.failed)
        assertFalse(vm.state.value.rejected)
    }
}
