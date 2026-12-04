package mx.petmate.app.data.repository

import kotlinx.coroutines.test.runTest
import mx.petmate.app.domain.model.AllergyDraft
import mx.petmate.app.domain.model.AllergyKind
import mx.petmate.app.domain.model.DewormingDraft
import mx.petmate.app.domain.model.DewormingType
import mx.petmate.app.domain.model.PetDraft
import mx.petmate.app.domain.model.VaccineDraft
import mx.petmate.app.util.PetRepositoryFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El enrutador elige demo o servidor en cada llamada, sin que las pantallas lo sepan (constitucion P3). */
class PetRepositoryRouterTest {

    private val remote = PetRepositoryFalso()
    private val demo = PetRepositoryFalso()
    private var guest = false
    private val router = PetRepositoryRouter(remote, demo) { guest }

    private suspend fun callEverything() {
        router.getPets()
        router.getPet("p1")
        router.getQr("p1")
        router.regenerateQr("p1")
        router.getCarnet("p1")
        router.deleteVaccine("v1")
        router.deleteDeworming("d1")
        router.deleteAllergy("a1")
        router.deletePet("p1")
        router.addWeight("p1", "2026-01-01", 5.0)
        router.refreshPets()
        router.refreshCarnet("p1")
        router.observePets()
        router.observeCarnet("p1")
        runCatching { router.createPet(PetDraft("Nube", null, "", null, mx.petmate.app.domain.model.PetSex.Male)) }
        runCatching {
            router.updatePet("p1", PetDraft("Nube", null, "", null, mx.petmate.app.domain.model.PetSex.Male))
        }
        runCatching { router.addVaccine("p1", VaccineDraft("Rabia", "2026-01-01", "", "", null)) }
        runCatching {
            router.addDeworming("p1", DewormingDraft("Pipeta", "2026-01-01", DewormingType.Internal, "", null))
        }
        runCatching { router.addAllergy("p1", AllergyDraft("Pollo", AllergyKind.Allergy, "", true)) }
        runCatching { router.updateAllergy("a1", AllergyDraft("Pollo", AllergyKind.Allergy, "", true)) }
    }

    @Test
    fun `con sesion real todas las llamadas van al servidor`() = runTest {
        guest = false

        callEverything()

        assertTrue(
            remote.llamadas.containsAll(listOf("getPets", "getCarnet", "refreshPets", "refreshCarnet", "deleteAllergy"))
        )
        assertTrue(demo.llamadas.isEmpty())
    }

    @Test
    fun `en modo demo todas las llamadas van a las mascotas de ejemplo`() = runTest {
        guest = true

        callEverything()

        assertTrue(
            demo.llamadas.containsAll(listOf("getPets", "getCarnet", "refreshPets", "refreshCarnet", "deleteAllergy"))
        )
        assertTrue(remote.llamadas.isEmpty())
    }

    @Test
    fun `cambiar de modo entre llamadas cambia de destino`() = runTest {
        guest = false
        router.getPets()
        guest = true
        router.getPets()

        assertEquals(1, remote.vecesQueSeLlamo("getPets"))
        assertEquals(1, demo.vecesQueSeLlamo("getPets"))
    }
}
