package mx.petmate.app.ui.business

import androidx.annotation.StringRes
import mx.petmate.app.R
import mx.petmate.app.domain.model.ShareDuration

/**
 * Duraciones legibles para compartir el historial (001/T-026).
 *
 * ## Por que vive aqui y no en `data`
 *
 * Estaba en `data/repository/BusinessRepositoryImpl.kt`, y era una de las dos violaciones de la
 * regla «ui no importa data» que tenia abierta 001/T-026. Convertir un valor del dominio en texto
 * para mostrarlo es **presentacion**, no acceso a datos: no tiene nada que hacer junto a un
 * repositorio. `ShareDuration` vive en `domain`, asi que la extension puede estar en `ui` sin
 * invertir ninguna dependencia.
 *
 * ## Por que devuelve un id y no una cadena
 *
 * La version anterior devolvia el texto en espanol incrustado en el codigo. Devolver
 * `@StringRes` sigue el precedente de `FollowUpStatus.label()` en `ui/seguimiento/StatusTimeline.kt`
 * y cumple la regla de que el texto visible vive en `strings.xml`: quien lo muestra resuelve el
 * recurso con `stringResource`, y una traduccion futura no obliga a tocar codigo.
 */
@StringRes
fun ShareDuration.label(): Int = when (this) {
    ShareDuration.ThirtyMinutes -> R.string.share_duration_30_minutes
    ShareDuration.OneDay -> R.string.share_duration_1_day
    ShareDuration.SevenDays -> R.string.share_duration_7_days
}
