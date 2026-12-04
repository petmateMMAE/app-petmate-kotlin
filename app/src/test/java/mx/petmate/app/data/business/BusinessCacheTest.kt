package mx.petmate.app.data.business

import mx.petmate.app.core.time.Clock
import mx.petmate.app.data.cache.CachePolicy
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.NearbyBusiness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Caché del directorio (spec 010, T-004, C-10): vigencia de 5 minutos con reloj inyectado. */
class BusinessCacheTest {

    private var ahora = 10_000_000L
    private val clock = Clock { ahora }
    private val cache = BusinessCache(CachePolicy(clock), clock)

    private val negocio = NearbyBusiness("b-1", "Vet", BusinessKind.Veterinary, true, emptyList(), 10.0, null)

    @Test
    fun `sin nada guardado no hay entrada`() {
        assertNull(cache.get(20.0, -99.0))
    }

    @Test
    fun `a los 4 minutos 59 sigue vigente y a los 5 minutos exactos vence`() {
        cache.put(20.0, -99.0, listOf(negocio))
        val entrada = cache.get(20.0, -99.0)!!

        ahora += 4 * 60_000L + 59_999L
        assertTrue(cache.isFresh(entrada))

        ahora += 1
        assertFalse(cache.isFresh(entrada))
    }

    @Test
    fun `una entrada vencida se sigue entregando para mostrarla mientras se refresca`() {
        cache.put(20.0, -99.0, listOf(negocio))
        ahora += 60 * 60_000L

        assertEquals(listOf(negocio), cache.get(20.0, -99.0)!!.businesses)
    }

    @Test
    fun `el reloj hacia atras se trata como vencido`() {
        cache.put(20.0, -99.0, listOf(negocio))
        val entrada = cache.get(20.0, -99.0)!!

        ahora -= 60_000L

        assertFalse(cache.isFresh(entrada))
    }

    @Test
    fun `moverse menos de 100 metros reutiliza la entrada y mas lejos no`() {
        cache.put(20.0539, -99.3417, listOf(negocio))

        assertEquals(listOf(negocio), cache.get(20.05394, -99.34168)!!.businesses)
        assertNull(cache.get(20.0600, -99.3417))
    }
}
