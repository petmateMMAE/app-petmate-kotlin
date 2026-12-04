package mx.petmate.app.ui.map

import androidx.annotation.DrawableRes
import mx.petmate.app.core.ui.UiText

/** Tipos de negocio afiliado que filtra el mapa (spec 010, A-02 y A-03). */
enum class BusinessType { Vet, Shop, Spa }

/**
 * Negocio tal como lo pinta el mapa.
 *
 * [latitude] y [longitude] son coordenadas reales; el mapa las traduce a
 * pixeles en cada movimiento. Antes eran una posicion fija sobre el mapa
 * ilustrado de la maqueta.
 */
data class MapBusiness(
    val id: String,
    val name: String,
    val type: BusinessType,
    val latitude: Double,
    val longitude: Double,
    /** Distancia ya formateada, por ejemplo "600 m" o "1.1 km". */
    val distance: String,
    val isOpen: Boolean,
    /** Hora de cierre si esta abierto, o de apertura si esta cerrado; null = 24 horas. */
    val scheduleTime: String?,
    val phone: String,
    val hasWhatsApp: Boolean,
    /** Foto provisional desde recursos; con el backend sera una URL. */
    @DrawableRes val photo: Int? = null,
    /** Numero de WhatsApp si es distinto del telefono. */
    val whatsApp: String? = null
) {
    /**
     * Posicion sobre el mapa ilustrado de la maqueta (800 × 1000 dp).
     *
     * Solo la usan las previsualizaciones, que no pueden cargar el mapa real.
     * El mapa de verdad proyecta [latitude] y [longitude] a pixeles.
     */
    val previewX: Float get() = (PREVIEW_CENTER_X + (longitude - PREVIEW_LON) / PREVIEW_SCALE).toFloat()
    val previewY: Float get() = (PREVIEW_CENTER_Y - (latitude - PREVIEW_LAT) / PREVIEW_SCALE).toFloat()

    private companion object {
        const val PREVIEW_CENTER_X = 400.0
        const val PREVIEW_CENTER_Y = 450.0
        const val PREVIEW_LAT = 19.4326
        const val PREVIEW_LON = -99.1332
        const val PREVIEW_SCALE = 0.00018
    }
}

/**
 * Estado de la pantalla de inicio con el mapa (spec 010).
 *
 * - Cargando: [isLoading] con el mapa de fondo y los marcadores ocultos.
 * - Vacio: sin error, sin carga y sin negocios visibles (A-10).
 * - Error: [error] distinto de null, con opcion de reintentar (A-10).
 * - Desactualizado: [isStale], con los negocios de la ultima consulta buena y opcion de reintentar.
 */
data class MapUiState(
    val isLoading: Boolean = false,
    val businesses: List<MapBusiness> = emptyList(),
    val visibleTypes: Set<BusinessType> = BusinessType.entries.toSet(),
    val query: String = "",
    val selectedBusinessId: String? = null,
    /** false cuando el permiso de ubicacion se nego o no se ha dado (A-07). */
    val isLocationAvailable: Boolean = true,
    val isHelpVisible: Boolean = false,
    val remindersCount: Int = 0,
    val error: UiText? = null,
    /** true si la red falló y se muestra la copia guardada del directorio (T-004 y T-008, C-10). */
    val isStale: Boolean = false,
    /** Detalle de cada negocio que se abrio, por id (T-009): llega de `get-by-id`, no de `get-nearby`. */
    val details: Map<String, BusinessDetailState> = emptyMap()
) {
    val visibleBusinesses: List<MapBusiness> =
        businesses.filter { business ->
            business.type in visibleTypes &&
                (query.isBlank() || business.name.contains(query.trim(), ignoreCase = true))
        }

    val selectedBusiness: MapBusiness? =
        visibleBusinesses.firstOrNull { it.id == selectedBusinessId }

    val isEmpty: Boolean = !isLoading && error == null && visibleBusinesses.isEmpty()
}

/**
 * Elige un negocio. Es **la** selección del mapa: marcador, carrusel y tarjeta la leen de aquí
 * (spec 010, T-009, D-04); ninguno guarda una copia propia.
 */
fun MapUiState.select(id: String?): MapUiState = copy(selectedBusinessId = id, isHelpVisible = false)

/** Lo que `get-by-id` agrega a la tarjeta: dirección, horario completo, teléfono y servicios (T-009). */
sealed interface BusinessDetailState {
    data object Loading : BusinessDetailState

    data object Failed : BusinessDetailState

    data class Loaded(
        val address: String,
        val phone: String?,
        val schedule: List<ScheduleLine>,
        val services: List<String>
    ) : BusinessDetailState
}

/** Un día con sus franjas, por ejemplo `Lunes · 09:00–14:00, 16:00–19:00`. [dayIndex] va de 0 (lunes) a 6. */
data class ScheduleLine(val dayIndex: Int, val hours: String)
