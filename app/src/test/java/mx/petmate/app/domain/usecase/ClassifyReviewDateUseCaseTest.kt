package mx.petmate.app.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test

/** Fronteras de la fecha de revision con reloj fijo (spec 015, T-003, C-08, C-09). */
class ClassifyReviewDateUseCaseTest {

    private val classify = ClassifyReviewDateUseCase(today = { "2026-11-17" })

    @Test
    fun `vencida`() {
        assertEquals(ReviewDateClass.Overdue, classify("2026-11-16"))
    }

    @Test
    fun `hoy cuenta como urgente`() {
        assertEquals(ReviewDateClass.Urgent, classify("2026-11-17"))
    }

    @Test
    fun `a 3 dias es urgente y a 4 ya no`() {
        assertEquals(ReviewDateClass.Urgent, classify("2026-11-20"))
        assertEquals(ReviewDateClass.Soon, classify("2026-11-21"))
    }

    @Test
    fun `a 14 dias es pronto y a 15 ya es normal`() {
        assertEquals(ReviewDateClass.Soon, classify("2026-12-01"))
        assertEquals(ReviewDateClass.Normal, classify("2026-12-02"))
    }

    @Test
    fun `sin fecha o con fecha ilegible no se clasifica`() {
        assertEquals(ReviewDateClass.None, classify(null))
        assertEquals(ReviewDateClass.None, classify(""))
        assertEquals(ReviewDateClass.None, classify("17/11/2026"))
    }

    @Test
    fun `los umbrales salen de la constante compartida`() {
        assertEquals(3, DueThresholds.URGENT_DAYS)
        assertEquals(14, DueThresholds.SOON_DAYS)
    }

    /**
     * 012/T-003 y 015/T-011 (C-15): el panel, el seguimiento, el carnet y el inicio clasifican con la
     * misma regla. Se barren 25 dias, de 5 vencidos a 19 por venir, contra `DueThresholds.level`,
     * que es lo que usan `nearestHealthEvent` (010) y `dueColors` (008, 012).
     */
    @Test
    fun `una sola regla para panel, seguimiento, carnet e inicio en cada dia del barrido`() {
        for (days in -5..19) {
            val date = PetDates.fromMillisUtc(PetDates.toMillisUtc("2026-11-17")!! + days * DAY_MS)
            assertEquals("a $days dias", DueThresholds.level(days), classify(date))
        }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
