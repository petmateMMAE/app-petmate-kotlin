package mx.petmate.app.data.classifier

import mx.petmate.app.domain.model.PetSpecies
import org.junit.Assert.assertEquals
import org.junit.Test

/** Lectura de la salida del modelo de razas (spec 018, T-004). */
class BreedOutputsTest {

    private val names = List(BreedOutputs.NAME_COUNT) { "r$it" }

    /** Un perro (primera clase), un gato (ultima) y una clase que no es raza (lobo, 269). */
    private val scores = mapOf(151 to 0.6f, 285 to 0.3f, 269 to 0.9f)

    private fun breeds(species: PetSpecies?) = BreedOutputs.breeds(names, species) { scores[it] ?: 0f }.map { it.breed }

    @Test
    fun `solo cuentan las razas y respetan la especie`() {
        assertEquals(listOf("r0", "r120"), breeds(null))
        assertEquals(listOf("r0"), breeds(PetSpecies.Dog))
        assertEquals(listOf("r120"), breeds(PetSpecies.Cat))
    }

    @Test
    fun `la entrada usa la cuantizacion del modelo sin salirse del byte`() {
        assertEquals(131.toByte(), BreedOutputs.quantize(127, 0.012566f, 131))
        assertEquals(52.toByte(), BreedOutputs.quantize(0, 0.012566f, 131))
        assertEquals(255.toByte(), BreedOutputs.quantize(255, 0.001f, 131))
    }
}
