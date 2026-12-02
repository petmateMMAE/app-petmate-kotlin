package mx.petmate.app.data.push

import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.NotificationSettingsApiService
import mx.petmate.app.data.remote.NotificationSettingsDto
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.domain.push.NotificationPreferences
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manda al servidor las preferencias de notificacion y las trae de vuelta (spec 006, T-008; C-03).
 *
 * **El telefono manda y el servidor sigue.** El orden de [set] no es negociable: primero se guarda
 * en el dispositivo y despues se intenta enviar. Al reves, un cambio se perderia cada vez que no
 * hay red, y apagar una notificacion es justo lo que alguien hace cuando ya se harto de recibirla:
 * tiene que surtir efecto en el momento, con o sin internet.
 *
 * Si el envio falla, el cambio **queda pendiente** y se reintenta en el siguiente [flushPending] o
 * [pull]. No se reintenta en bucle aqui: una preferencia no es urgente y gastar bateria insistiendo
 * cada segundo es peor que esperar a la siguiente vez que la app hable con el servidor.
 */
@Singleton
class PreferencesSync @Inject constructor(
    private val api: NotificationSettingsApiService,
    private val caller: AuthorizedCaller,
    private val store: NotificationPreferencesStore,
    private val logger: Logger,
) {

    /** Lo ultimo que se leyo del servidor, para no pisar los campos que la app no modela. */
    private var ultimoDelServidor: NotificationSettingsDto? = null

    /** `true` si hay un cambio local que el servidor todavia no conoce. */
    var tienePendiente: Boolean = false
        private set

    /**
     * Cambia [category] y lo propaga.
     *
     * Devuelve las preferencias **ya guardadas en el dispositivo**, haya funcionado el envio o no:
     * es lo que el usuario debe ver reflejado de inmediato.
     */
    suspend fun set(category: NotificationCategory, on: Boolean): NotificationPreferences {
        val guardadas = store.set(category, on)
        enviar(guardadas)
        return guardadas
    }

    /**
     * Reintenta el ultimo cambio que no se pudo enviar.
     *
     * No hace nada si no hay nada pendiente, para no gastar una peticion por gusto.
     */
    suspend fun flushPending(): Boolean {
        if (!tienePendiente) return true
        return enviar(store.current())
    }

    /**
     * Trae las preferencias del servidor y las guarda en el dispositivo.
     *
     * **Si hay un cambio local pendiente, el servidor no gana**: se envia lo local en lugar de
     * leer. Leer primero sobreescribiria con un valor viejo justo lo que la persona acaba de
     * cambiar sin red, que es la peor forma de perder un ajuste.
     */
    suspend fun pull(): NotificationPreferences {
        if (tienePendiente) {
            flushPending()
            return store.current()
        }
        val resultado = caller.call { bearer -> api.get(bearer) }
        val dto = (resultado as? AppResult.Success)?.data?.data
        if (dto == null) {
            logger.error(TAG, "No se pudieron leer las preferencias del servidor")
            return store.current()
        }
        ultimoDelServidor = dto
        val remotas = NotificationSettingsMapper.toPreferences(dto, locales = store.current())
        // Se escribe categoria por categoria porque el store expone `set`, no un reemplazo entero.
        NotificationCategory.entries
            .filter { NotificationPreferences.canBeDisabled(it) }
            .forEach { store.set(it, remotas.isEnabled(it)) }
        return store.current()
    }

    /** Envia [preferences]; devuelve si el servidor las acepto y deja marcado el pendiente. */
    private suspend fun enviar(preferences: NotificationPreferences): Boolean {
        val cuerpo = NotificationSettingsMapper.toDto(preferences, previo = ultimoDelServidor)
        val resultado = caller.call { bearer -> api.update(bearer, cuerpo) }
        return when (resultado) {
            is AppResult.Success -> {
                ultimoDelServidor = resultado.data.data ?: cuerpo
                tienePendiente = false
                true
            }

            is AppResult.Failure -> {
                // Nunca se propaga: el cambio ya esta guardado en el telefono y la persona lo ve
                // aplicado. Solo queda anotado para reintentarlo.
                logger.error(TAG, "Las preferencias quedaron pendientes de enviar: ${resultado.error}")
                tienePendiente = true
                false
            }
        }
    }

    private companion object {
        const val TAG = "PreferencesSync"
    }
}
