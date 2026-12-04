package mx.petmate.app.data.push

import mx.petmate.app.data.remote.NotificationSettingsDto
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.domain.push.NotificationPreferences

/**
 * Traduce entre las categorias de la app y los campos del servidor (spec 006, T-008).
 *
 * **Los dos vocabularios no coinciden** y conviene tenerlo escrito en un solo lugar:
 *
 * | app | servidor |
 * |---|---|
 * | `Health` | `vaccines` |
 * | `FollowUp` | `followups` |
 * | `Chat` | `chat` |
 * | `News` | *no existe* |
 * | `Security` | *no existe* |
 *
 * `reviews` del servidor tampoco tiene categoria en la app. Se conserva tal como vino en vez de
 * inventarle un valor: es una preferencia de la persona que otra version de la app (o la web) pudo
 * haber puesto, y pisarla con un valor por omision seria perder una decision que no es nuestra.
 *
 * `News` y `Security` se quedan **solo en el dispositivo**. `Security` porque no se puede apagar
 * (A-09), asi que no hay nada que sincronizar; `News` porque el servidor no tiene donde guardarla.
 * Es una perdida real y conviene saberla: si la persona apaga las novedades y reinstala, vuelven
 * encendidas... salvo que `News` viene apagada por omision, asi que en la practica el caso molesto
 * (apagar y que reaparezca) no ocurre.
 */
object NotificationSettingsMapper {

    /** Valor que se manda cuando no hay nada guardado del lado del servidor. */
    const val SONIDO_POR_OMISION = "default"

    /** Dias de anticipacion por omision del recordatorio de salud. */
    const val DIAS_AVISO_POR_OMISION = 3

    /**
     * Preferencias de la app a partir de lo que devolvio el servidor.
     *
     * [locales] aporta lo que el servidor no sabe (`News`), para no apagarlo por el simple hecho de
     * haber leido del servidor.
     */
    fun toPreferences(
        dto: NotificationSettingsDto,
        locales: NotificationPreferences = NotificationPreferences.DEFAULT
    ): NotificationPreferences {
        val encendidas = buildSet {
            if (dto.vaccines) add(NotificationCategory.Health)
            if (dto.followups) add(NotificationCategory.FollowUp)
            if (dto.chat) add(NotificationCategory.Chat)
            // El servidor no guarda News: manda lo que ya habia en el telefono.
            if (locales.isEnabled(NotificationCategory.News)) add(NotificationCategory.News)
        }
        // `of` agrega Security siempre, que es justo lo que se quiere (A-09).
        return NotificationPreferences.of(encendidas)
    }

    /**
     * Cuerpo para el `PUT`, conservando los campos del servidor que la app no modela.
     *
     * [previo] es lo ultimo que se leyo del servidor. Se usa para `reviews`, `sound` y
     * `reminderDaysBefore`: si se mandaran valores inventados, cada cambio de una categoria pisaria
     * ajustes que la persona configuro en otro lado.
     */
    fun toDto(preferences: NotificationPreferences, previo: NotificationSettingsDto? = null): NotificationSettingsDto =
        NotificationSettingsDto(
            vaccines = preferences.isEnabled(NotificationCategory.Health),
            followups = preferences.isEnabled(NotificationCategory.FollowUp),
            chat = preferences.isEnabled(NotificationCategory.Chat),
            reviews = previo?.reviews ?: true,
            sound = previo?.sound ?: SONIDO_POR_OMISION,
            reminderDaysBefore = previo?.reminderDaysBefore ?: DIAS_AVISO_POR_OMISION
        )
}
