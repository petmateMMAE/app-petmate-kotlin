package mx.petmate.app.ui.sharing

import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.util.MainDispatcherRule
import mx.petmate.app.util.PetRepositoryFalso
import mx.petmate.app.util.qrFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** El QR que se muestra tras compartir (spec 009). */
class ShareQrViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val repo = PetRepositoryFalso()

    @Test
    fun `al cargar publica el QR de la mascota`() = runTest {
        repo.qr = AppResult.Success(qrFalso(petId = "p-9"))
        val vm = ShareQrViewModel(repo)

        assertNull(vm.qr.value)
        vm.load("p-9")

        assertEquals("p-9", vm.qr.value?.petId)
    }

    @Test
    fun `si falla deja el QR en blanco en vez de mostrar uno viejo`() = runTest {
        repo.qr = AppResult.Success(qrFalso(petId = "p-1"))
        val vm = ShareQrViewModel(repo)
        vm.load("p-1")

        repo.qr = AppResult.Failure(AppError.Network)
        vm.load("p-2")

        assertNull(vm.qr.value)
    }
}
