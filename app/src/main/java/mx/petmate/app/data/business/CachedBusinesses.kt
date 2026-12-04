package mx.petmate.app.data.business

import mx.petmate.app.domain.model.NearbyBusiness

/** El directorio de un centro del mapa tal como se guardó, con el instante en que se guardó (spec 010, T-004). */
data class CachedBusinesses(val businesses: List<NearbyBusiness>, val storedAtMillis: Long)
