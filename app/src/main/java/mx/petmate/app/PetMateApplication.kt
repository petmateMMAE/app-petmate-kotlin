package mx.petmate.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.data.push.SessionPushObserver
import mx.petmate.app.data.push.ensureNotificationChannel
import mx.petmate.app.data.sync.OutboxSyncWorker
import mx.petmate.app.data.sync.SyncOutbox

@HiltAndroidApp
class PetMateApplication : Application() {

    @Inject lateinit var outbox: SyncOutbox

    @Inject lateinit var dispatchers: DispatcherProvider

    @Inject lateinit var sessionPush: SessionPushObserver

    override fun onCreate() {
        super.onCreate()
        // Abre la base al arrancar (spec 001, T-011) y devuelve a pendiente lo que el proceso dejo a medio
        // enviar (spec 005, T-002). Fuera del hilo principal.
        CoroutineScope(SupervisorJob() + dispatchers.io).launch { outbox.recoverInterrupted() }
        // Vacia lo guardado sin red en cuanto haya conexion, y queda un pase periodico de respaldo (spec 005).
        OutboxSyncWorker.kick(this)
        OutboxSyncWorker.schedulePeriodic(this)
        ensureNotificationChannel(this)
        sessionPush.start()
    }
}
