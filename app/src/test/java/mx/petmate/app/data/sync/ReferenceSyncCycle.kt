package mx.petmate.app.data.sync

import mx.petmate.app.core.result.AppError
import mx.petmate.app.domain.sync.SyncAction

/**
 * El ciclo del motor de sincronizacion, armado con las piezas reales (spec 005, T-010).
 *
 * **Es la referencia para quien escriba el motor de produccion**, que todavia no existe: no hay
 * `SyncEngine` en `data/sync`. Vive en un solo lugar porque estaba copiado en dos pruebas, y una
 * copia con un error es un modelo que alguien va a imitar.
 */
internal class ReferenceSyncCycle(
    private val outbox: SyncOutbox,
    private val scheduler: SyncScheduler,
    private val tombstones: TombstoneStore,
    /** El servidor: devuelve `null` si acepto o el error con el que rechazo. */
    private val send: (QueuedOperation) -> AppError?,
) {

    suspend fun run(policy: SyncRetryPolicy = SyncRetryPolicy()) {
        for (queued in scheduler.plan(outbox.pending())) {
            // El que devuelve markSending ya lleva el intento contado: es el que se pasa a las marcas.
            val item = outbox.markSending(queued)
            val error = send(item)
            if (error == null) {
                outbox.markDone(item)
                if (item.operation.action == SyncAction.Delete) tombstones.confirm(item.operation.target)
            } else {
                when (val decision = policy.decide(error, item.attempts)) {
                    is SyncRetryDecision.Retry -> outbox.markRetry(item, "reintento")
                    // Se agotaron los intentos: queda visible como error y el reintento es manual (D-17).
                    // Con markRetry volveria a Pending y se mandaria para siempre sin que nadie lo vea.
                    is SyncRetryDecision.GaveUp -> outbox.markPermanentError(item, decision.reason)
                    is SyncRetryDecision.Permanent -> outbox.markPermanentError(item, decision.reason)
                }
            }
        }
    }
}
