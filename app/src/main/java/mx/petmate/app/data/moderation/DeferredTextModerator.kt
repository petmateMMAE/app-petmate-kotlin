package mx.petmate.app.data.moderation

import mx.petmate.app.domain.moderation.ModerationContentType
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationVerdict

/**
 * Modera al sincronizar un texto que se escribio sin red (spec 004, T-005).
 *
 * El caso real: el dueno escribe una nota en el veterinario, donde no hay senal. El texto se guarda como
 * [ModerationState.Pending] —se ve en su telefono, pero no ha salido— y cuando vuelve la red se modera ANTES
 * de enviarlo.
 *
 * Tres reglas, cada una por una razon concreta:
 *
 *  - **Nada sale sin veredicto.** Si la moderacion no responde, el texto se queda Pending y se reintenta. Un
 *    pendiente que se enviara "porque ya esperamos bastante" convertiria quedarse sin red en la forma de
 *    saltarse la moderacion.
 *  - **Lo rechazado se conserva, no se borra.** El usuario tiene que poder leer lo que escribio para
 *    corregirlo. Borrarlo es perder su trabajo sin explicacion.
 *  - **Lo rechazado no se reintenta solo.** Vuelve a la cola solo cuando el usuario lo edita: reintentar el
 *    mismo texto rechazado es gastar llamadas para obtener el mismo no.
 */
class DeferredTextModerator(
    private val gateway: ModerationGateway,
    private val audit: ModerationAuditLogger,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** Modera un texto pendiente y devuelve su estado nuevo. */
    suspend fun moderate(text: String): ModerationState {
        val start = clock()
        val verdict = runCatching { gateway.moderateText(text) }
            .getOrElse { ModerationPolicy.fromFailure() }

        audit.record(ModerationContentType.Text, verdict, clock() - start, text)

        return when (verdict) {
            is ModerationVerdict.Approved -> ModerationState.Approved
            is ModerationVerdict.Rejected -> ModerationState.Rejected(verdict.reason)
            // Sin veredicto se queda esperando: ni se envia ni se marca como rechazado, porque no lo fue.
            is ModerationVerdict.NotValidated -> ModerationState.Pending
        }
    }

    /**
     * Modera una tanda de pendientes y devuelve solo los que pueden enviarse, junto con el estado de cada uno
     * para que quien llame actualice la base.
     */
    suspend fun moderateBatch(pending: Map<String, String>): BatchResult {
        val states = pending.mapValues { (_, text) -> moderate(text) }
        return BatchResult(
            sendable = states.filterValues { it.isSendable }.keys.toList(),
            states = states,
        )
    }

    data class BatchResult(
        /** Identificadores que ya pueden salir hacia el servidor. */
        val sendable: List<String>,
        /** Estado nuevo de cada uno, para guardarlo. */
        val states: Map<String, ModerationState>,
    )
}
