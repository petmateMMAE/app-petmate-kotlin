package mx.petmate.app.domain.health

import org.junit.Assert.assertEquals
import org.junit.Test

/** "Desde cuando" de una condicion dentro de las notas (spec 008, T-010). */
class ConditionSinceTest {

    @Test
    fun `la fecha va en la primera linea y se recupera con las notas`() {
        val stored = ConditionSince.compose("2024-03-05", " Dieta especial ")

        assertEquals("Desde: 05/03/2024\nDieta especial", stored)
        assertEquals(ConditionNotes("2024-03-05", "Dieta especial"), ConditionSince.split(stored))
    }

    @Test
    fun `sin fecha o sin notas no queda texto de mas`() {
        assertEquals("Dieta", ConditionSince.compose(null, "Dieta"))
        assertEquals("Desde: 05/03/2024", ConditionSince.compose("2024-03-05", ""))
        assertEquals(ConditionNotes("2024-03-05", ""), ConditionSince.split("Desde: 05/03/2024"))
    }

    @Test
    fun `unas notas cualesquiera se dejan como estan`() {
        assertEquals(ConditionNotes(null, "Desde: siempre"), ConditionSince.split("Desde: siempre"))
        assertEquals(ConditionNotes(null, ""), ConditionSince.split(null))
    }
}
