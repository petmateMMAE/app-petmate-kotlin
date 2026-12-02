package mx.petmate.app.domain.push

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class ForegroundNotice(val title: String, val body: String, val link: String?)

/** Avisos que llegan con la app abierta y se pintan dentro de ella (spec 006, T-003). */
@Singleton
class ForegroundNotices @Inject constructor() {

    private val _notices = MutableSharedFlow<ForegroundNotice>(extraBufferCapacity = 1)
    val notices: SharedFlow<ForegroundNotice> = _notices.asSharedFlow()

    /** False si no hay pantalla escuchando: entonces toca la notificacion del sistema. */
    fun offer(notice: ForegroundNotice): Boolean = _notices.subscriptionCount.value > 0 && _notices.tryEmit(notice)
}
