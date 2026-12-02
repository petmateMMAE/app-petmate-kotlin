package mx.petmate.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * Trabajo en segundo plano que vacia la cola de cambios hechos sin conexion (spec 005; D-02).
 *
 * Solo corre con red ([NetworkType.CONNECTED]). Se pide en tres momentos: al arrancar la app, cada vez que algo
 * entra a la cola y de forma periodica como red de seguridad. `KEEP` evita acumular pedidos mientras uno sigue vivo.
 *
 * Se obtiene el ejecutor por un punto de entrada de Hilt y no con `@HiltWorker`, para no cambiar la inicializacion
 * de WorkManager de toda la app por una sola tarea.
 */
class OutboxSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun runner(): OutboxSyncRunner
    }

    override suspend fun doWork(): Result {
        val runner = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).runner()
        // Un fallo de una operacion ya queda anotado en la cola; aqui solo se reintenta si algo inesperado rompe.
        return runCatching { runner.run() }.fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }

    companion object {
        private const val UNIQUE_NOW = "outbox-sync"
        private const val UNIQUE_PERIODIC = "outbox-sync-periodic"
        private const val PERIOD_MINUTES = 15L
        private const val BACKOFF_SECONDS = 30L

        private val needsNetwork = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Pide una sincronizacion en cuanto haya red. */
        fun kick(context: Context) {
            val request = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
                .setConstraints(needsNetwork)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NOW, ExistingWorkPolicy.KEEP, request)
        }

        /** Red de seguridad: un pase cada 15 minutos con red, por si un aviso se perdio. */
        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<OutboxSyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(needsNetwork)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
