package mx.petmate.app.data.business

import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import mx.petmate.app.core.time.Clock
import mx.petmate.app.data.cache.CacheDecision
import mx.petmate.app.data.cache.CachePolicy
import mx.petmate.app.data.cache.CachedData
import mx.petmate.app.domain.model.NearbyBusiness

/**
 * Caché del directorio del mapa (spec 010, T-004, C-10).
 *
 * Vive en memoria: sirve a la navegación y a perder la red durante la sesión, no sobrevive a que el
 * sistema mate el proceso. La vigencia (5 minutos, igual que la del servidor) la decide
 * [CachePolicy] con el reloj inyectado; esta clase solo guarda y compara.
 */
@Singleton
class BusinessCache @Inject constructor(private val policy: CachePolicy, private val clock: Clock) {

    private val entries = HashMap<String, CachedBusinesses>()

    /** Lo guardado para ese centro, vigente o no; null si nunca se guardó. */
    @Synchronized
    fun get(latitude: Double, longitude: Double): CachedBusinesses? = entries[keyOf(latitude, longitude)]

    @Synchronized
    fun put(latitude: Double, longitude: Double, businesses: List<NearbyBusiness>) {
        entries[keyOf(latitude, longitude)] = CachedBusinesses(businesses, clock.nowMillis())
    }

    /** `true` si [entry] sigue dentro de la vigencia: se usa tal cual, sin tocar la red. */
    fun isFresh(entry: CachedBusinesses): Boolean =
        policy.decide(entry.storedAtMillis, CachedData.NearbyBusinesses) == CacheDecision.ServeCache

    // Tres decimales son ~110 m: moverse menos que eso reutiliza la caché, más pide de nuevo.
    private fun keyOf(latitude: Double, longitude: Double) = String.format(Locale.US, "%.3f,%.3f", latitude, longitude)
}
