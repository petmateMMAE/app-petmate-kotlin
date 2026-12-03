package mx.petmate.app.ui.reminders

import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.util.MainDispatcherRule
import mx.petmate.app.util.PetRepositoryFalso
import mx.petmate.app.util.carnetFalso
import mx.petmate.app.util.desparasitacionFalsa
import mx.petmate.app.util.mascotaFalsa
import mx.petmate.app.util.vacunaFalsa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Pestana de avisos: proximas vacunas y desparasitaciones (spec 007/008). */
class RemindersViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val repo = PetRepositoryFalso()

    @Test
    fun `solo cuentan las fechas de hoy en adelante y salen ordenadas`() {
        val carnet = carnetFalso(
            vaccines = listOf(
                vacunaFalsa(name = "Rabia", nextDoseOn = "2099-03-01"),
                vacunaFalsa(id = "v2", name = "Vieja", nextDoseOn = "2000-01-01")
            ),
            dewormings = listOf(desparasitacionFalsa(product = "Antiparasitario", nextOn = "2099-02-01"))
        )

        val items = carnet.upcoming("2026-12-02")

        assertEquals(listOf("Antiparasitario", "Rabia"), items.map { it.name })
        assertEquals(listOf(false, true), items.map { it.isVaccine })
    }

    @Test
    fun `refrescar arma los avisos por mascota con el contador`() = runTest {
        repo.mascotas =
            AppResult.Success(listOf(mascotaFalsa(id = "p-1", name = "Nube"), mascotaFalsa(id = "p-2", name = "Toby")))
        repo.carnetPorMascota["p-1"] =
            AppResult.Success(carnetFalso(vaccines = listOf(vacunaFalsa(nextDoseOn = "2099-05-01"))))
        repo.carnetPorMascota["p-2"] = AppResult.Success(carnetFalso())
        val vm = RemindersViewModel(repo)

        vm.refresh()

        val state = vm.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf("Nube"), state.pets.map { it.petName })
        assertEquals(1, state.count)
    }

    @Test
    fun `sin mascotas guardadas y con fallo de red muestra el error`() = runTest {
        repo.mascotas = AppResult.Success(emptyList())
        repo.recarga = AppResult.Failure(AppError.Network)
        val vm = RemindersViewModel(repo)

        vm.refresh()

        assertFalse(vm.state.value.isLoading)
        assertNotNull(vm.state.value.error)
    }

    @Test
    fun `recargar lo guardado recalcula el contador sin salir a la red`() = runTest {
        repo.mascotas = AppResult.Success(listOf(mascotaFalsa(id = "p-1")))
        repo.carnetPorMascota["p-1"] =
            AppResult.Success(carnetFalso(dewormings = listOf(desparasitacionFalsa(nextOn = "2099-06-01"))))
        val vm = RemindersViewModel(repo)

        vm.reloadSaved()

        assertTrue(vm.state.value.count == 1)
    }
}
