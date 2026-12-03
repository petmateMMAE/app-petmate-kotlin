package mx.petmate.app.data.sync

import kotlinx.coroutines.test.runTest
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncOperation
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Nada se envia sin veredicto de moderacion (spec 005, T-009; C-12).
 *
 * El caso central es `un texto sin veredicto espera y no se envia`: es el que demuestra C-12. Los
 * demas cubren las dos confusiones que harian dano: tratar "sin veredicto" como rechazo (se
 * perderia el texto) y hacer esperar a lo que no lleva texto (se atoraria la cola para siempre).
 */
class ModerationGateTest {

    private val mascota = SyncEntityRef(SyncEntityType.Pet, "p-1")
    private val peso = SyncEntityRef(SyncEntityType.Weight, "w-1")
    private val alergia = SyncEntityRef(SyncEntityType.Allergy, "a-1")

    private fun queued(target: SyncEntityRef, action: SyncAction = SyncAction.Create, localId: Long = 1L) =
        QueuedOperation(
            localId = localId,
            operation = SyncOperation(target, action, "{}", null, localId),
            idempotencyKey = "key-$localId",
            state = SyncOperationState.Pending,
            attempts = 0,
            lastError = null
        )

    /** Veredictos fijos por elemento; lo que no este en el mapa no tiene veredicto todavia. */
    private fun gate(vararg verdicts: Pair<SyncEntityRef, ModerationVerdict>): ModerationGate {
        val tabla = verdicts.toMap()
        return ModerationGate { ref -> tabla[ref] }
    }

    @Test
    fun `un texto sin veredicto espera y no se envia`() = runTest {
        // C-12: es el caso que da nombre a la tarea.
        val decision = gate().decide(queued(mascota))

        assertEquals(ModerationDecision.Wait, decision)
    }

    @Test
    fun `un texto aprobado se envia`() = runTest {
        val decision = gate(mascota to ModerationVerdict.Approved).decide(queued(mascota))

        assertEquals(ModerationDecision.Send, decision)
    }

    @Test
    fun `un texto rechazado no se envia y dice por que`() = runTest {
        val rechazo = ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)

        val decision = gate(mascota to rechazo).decide(queued(mascota))

        assertEquals(ModerationDecision.Reject(ModerationRejection.ContentNotAllowed), decision)
    }

    @Test
    fun `no validado espera, no se rechaza`() = runTest {
        // La diferencia importa: un rechazo es definitivo y "no se pudo validar" se vuelve a
        // intentar. Si esto devolviera Reject, un corte de red borraria el texto del usuario.
        val decision = gate(mascota to ModerationVerdict.NotValidated).decide(queued(mascota))

        assertEquals(ModerationDecision.Wait, decision)
    }

    @Test
    fun `lo que no lleva texto no espera veredicto`() = runTest {
        // Un peso es un numero medido: nadie va a emitir un veredicto sobre el, asi que esperarlo
        // lo dejaria atorado en la cola para siempre.
        val decision = gate().decide(queued(peso))

        assertEquals(ModerationDecision.Send, decision)
    }

    @Test
    fun `un borrado de texto tampoco espera`() = runTest {
        // Borrar no publica contenido nuevo: no hay nada que moderar, y si esperara veredicto no se
        // podria borrar justamente el contenido que fue rechazado.
        val decision = gate().decide(queued(mascota, action = SyncAction.Delete))

        assertEquals(ModerationDecision.Send, decision)
    }

    @Test
    fun `la cola se reparte en enviar, esperar y rechazar`() = runTest {
        val rechazo = ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        val gate = gate(mascota to ModerationVerdict.Approved, alergia to rechazo)

        val aprobada = queued(mascota, localId = 1)
        val rechazada = queued(alergia, localId = 2)
        val esperando = queued(SyncEntityRef(SyncEntityType.Condition, "c-1"), localId = 3)
        val sinTexto = queued(peso, localId = 4)

        val filtro = gate.filter(listOf(aprobada, rechazada, esperando, sinTexto))

        assertEquals(listOf(aprobada, sinTexto), filtro.send)
        assertEquals(listOf(esperando), filtro.wait)
        // Las rechazadas viajan con su motivo para poder marcarlas y mostrarselo al usuario.
        assertEquals(listOf(rechazada to ModerationRejection.ContentNotAllowed), filtro.reject)
    }
}
