package mx.petmate.app.data.push

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.push.PushTokenProvider
import mx.petmate.app.domain.repository.AuthRepository

/**
 * Registra el dispositivo cuando hay sesion (login, alta o sesion restaurada) y olvida el token al perderla, sin
 * depender de que pantalla lo provoco (spec 002, T-017). Registrar dos veces el mismo token no cambia nada.
 */
@Singleton
class SessionPushObserver @Inject constructor(
    private val auth: AuthRepository,
    private val registrar: PushRegistrar,
    private val tokens: PushTokenProvider,
    private val dispatchers: DispatcherProvider,
    private val logger: Logger
) {
    fun start() {
        CoroutineScope(SupervisorJob() + dispatchers.io).launch {
            var signedIn = false
            auth.sessionState
                .filter { it != SessionState.Checking }
                .map { (it as? SessionState.SignedIn)?.user?.id }
                .distinctUntilChanged()
                .collect { userId ->
                    if (userId != null) {
                        registrar.register()
                    } else if (signedIn) {
                        // Sin sesion no se puede llamar al backend: se invalida el token en el telefono.
                        runCatching { tokens.deleteToken() }
                            .onFailure { logger.error("SessionPushObserver", "No se pudo borrar el token", it) }
                    }
                    signedIn = userId != null
                }
        }
    }
}
