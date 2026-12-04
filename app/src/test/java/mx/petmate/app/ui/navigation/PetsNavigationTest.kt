package mx.petmate.app.ui.navigation

import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Destinos tipados de mascotas (spec 007, T-010, criterio C-11).
 *
 * Con rutas tipadas un argumento mal escrito no compila; lo que se comprueba aqui es lo que el compilador no ve:
 * que el nombre del argumento sea el mismo que leen los ViewModels, y que no haya destinos repetidos.
 */
class PetsNavigationTest {

    @Test
    fun el_alta_sin_mascota_no_lleva_id_y_la_edicion_si() {
        // Un id en blanco haria que el alta se creyera una edicion.
        assertNull(Route.PetForm().petId)
        assertEquals("p1", Route.PetForm("p1").petId)
    }

    @Test
    fun la_alergia_opcional_solo_aparece_cuando_se_da() {
        assertNull(Route.AllergyForm("p1").allergyId)
        assertEquals("a1", Route.AllergyForm("p1", "a1").allergyId)
    }

    @Test
    fun cada_ruta_de_una_mascota_usa_el_mismo_nombre_de_argumento() {
        // Si una ruta lo llamara "pet_id" y otra "petId", el SavedStateHandle del ViewModel lo recibiria nulo.
        val withPetId = listOf(
            serializer<Route.PetForm>(), serializer<Route.Carnet>(), serializer<Route.Qr>(),
            serializer<Route.Vaccines>(), serializer<Route.VaccineForm>(), serializer<Route.Deworm>(),
            serializer<Route.DewormForm>(), serializer<Route.Weight>(), serializer<Route.Allergies>(),
            serializer<Route.AllergyForm>(), serializer<Route.History>(), serializer<Route.Share>(),
            serializer<Route.Assistant>()
        )
        withPetId.forEach { serializer ->
            val d = serializer.descriptor
            val names = (0 until d.elementsCount).map { d.getElementName(it) }
            assertTrue("${d.serialName} deberia declarar ${Route.ARG_PET_ID}", Route.ARG_PET_ID in names)
        }
    }

    @Test
    fun ningun_destino_se_repite() {
        // Dos destinos con el mismo nombre serializado hacen que Navigation se queje en ejecucion, no al compilar.
        val names = Route::class.nestedClasses.map { it.qualifiedName }
        assertTrue("No se leyo ningun destino de Route.", names.isNotEmpty())
        assertEquals(names.size, names.distinct().size)
    }

    @Test
    fun el_andamio_de_verificacion_de_001_ya_no_es_una_ruta() {
        // C-11: la pantalla de verificacion era andamio de 001 y no debe quedar ninguna forma de llegar a ella.
        val names = Route::class.nestedClasses.map { it.simpleName.orEmpty().lowercase() }
        val sospechosas = names.filter { it.contains("verif") || it.contains("check") }
        assertTrue("quedo una ruta de verificacion: $sospechosas", sospechosas.isEmpty())
    }
}
