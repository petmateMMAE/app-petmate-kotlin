package mx.petmate.app.data.sync

import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.HealthDao
import mx.petmate.app.data.local.PetDao
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType

/**
 * Vacia la cola de cambios hechos sin conexion (spec 005, T-002 a T-009; D-02: una sola cola).
 *
 * Es el motor que hasta ahora solo existia en pruebas (`ReferenceSyncCycle`): ordena con [SyncScheduler],
 * manda cada operacion con [PetSyncSender], decide reintento o error visible con [SyncRetryPolicy] y confirma las
 * lapidas al borrar. Cuando una operacion CREA algo, el servidor le da un id nuevo: aqui se reemplaza el id local
 * en la base y en las operaciones pendientes que lo nombran (una vacuna de una mascota creada sin red).
 *
 * `currentUserId` es la cuenta duena de la base local; sin sesion no se manda nada.
 */
class OutboxSyncRunner(
    private val outbox: SyncOutbox,
    private val planner: SyncScheduler,
    private val tombstones: TombstoneStore,
    private val sender: PetSyncSender,
    private val operations: SyncOperationDao,
    private val petDao: PetDao,
    private val healthDao: HealthDao,
    private val currentUserId: suspend () -> String?,
    private val logger: Logger,
    private val policy: SyncRetryPolicy = SyncRetryPolicy(),
    private val attachments: AttachmentSender? = null,
) {

    /** @return cuantas operaciones se enviaron bien en esta pasada. */
    suspend fun run(): Int {
        val owner = currentUserId() ?: return 0
        outbox.recoverInterrupted()

        var sent = 0
        // Se vuelve a leer y planear en cada vuelta: un remapeo de id cambia el cuerpo de las que siguen, y la lista
        // ya leida tendria el id viejo. `tried` evita mandar dos veces en la misma pasada lo que quedo para reintento.
        val tried = mutableSetOf<Long>()
        // Lo que fallo en esta pasada: ni ello ni lo que depende de ello se manda (una vacuna sin su mascota).
        val failed = mutableSetOf<SyncEntityRef>()
        while (true) {
            val queued = planner.plan(outbox.pending()).firstOrNull {
                it.localId !in tried && it.operation.target !in failed && it.operation.dependsOn !in failed
            } ?: break
            tried += queued.localId
            val item = outbox.markSending(queued)
            // Un cuerpo ilegible o una operacion que no existe en el contrato no mejora reintentando: error permanente.
            val extra = attachments?.takeIf { it.handles(item.operation.target.type) }
            val response = runCatching { extra?.send(item) ?: sender.send(item) }
                .getOrElse { AppResult.Failure(AppError.Server(PERMANENT_CODE)) }
            when (val result = response) {
                is AppResult.Success -> {
                    result.data?.let { remap(owner, item, it) }
                    outbox.markDone(item)
                    if (item.operation.action == SyncAction.Delete) tombstones.confirm(item.operation.target)
                    sent++
                }

                is AppResult.Failure -> {
                    logger.error(TAG, "No se pudo enviar ${item.operation.target.type}: ${result.error}")
                    failed += item.operation.target
                    val decision = policy.decide(result.error, item.attempts)
                    if (decision !is SyncRetryDecision.Retry && extra?.abandon(item) == true) {
                        outbox.markDone(item)
                        continue
                    }
                    when (decision) {
                        is SyncRetryDecision.Retry -> outbox.markRetry(item, "reintento")
                        is SyncRetryDecision.GaveUp -> outbox.markPermanentError(item, decision.reason)
                        is SyncRetryDecision.Permanent -> outbox.markPermanentError(item, decision.reason)
                    }
                }
            }
        }
        return sent
    }

    /** El servidor asigno [serverId] a lo que la app creo con un id local: se reemplaza en la base y en la cola. */
    private suspend fun remap(owner: String, item: QueuedOperation, serverId: String) {
        val type = item.operation.target.type
        val localId = item.operation.target.id
        if (serverId == localId) return

        when (type) {
            SyncEntityType.Pet -> {
                petDao.changeId(owner, localId, serverId)
                healthDao.changePetId(owner, localId, serverId)
                // Lo que colgaba de esta mascota (parentId) y su `petId` dentro de los cuerpos pendientes.
                operations.reparent(type.name, localId, serverId)
                operations.rewritePayload("\"petId\":\"$localId\"", "\"petId\":\"$serverId\"")
            }
            SyncEntityType.Vaccine -> healthDao.changeVaccineId(owner, localId, serverId)
            SyncEntityType.Deworming -> healthDao.changeDewormingId(owner, localId, serverId)
            SyncEntityType.Weight -> healthDao.changeWeightId(owner, localId, serverId)
            SyncEntityType.Allergy, SyncEntityType.Condition -> healthDao.changeAllergyId(owner, localId, serverId)
            // No crean registros con id propio.
            SyncEntityType.PetPhoto, SyncEntityType.ChatMessage -> Unit
        }
        // Operaciones posteriores sobre lo mismo (una edicion antes de sincronizar) apuntan ya al id real.
        operations.retarget(type.name, localId, serverId)
    }

    private companion object {
        const val TAG = "OutboxSyncRunner"

        /** Un 4xx propio: la politica de reintento lo trata como permanente. */
        const val PERMANENT_CODE = 400
    }
}
