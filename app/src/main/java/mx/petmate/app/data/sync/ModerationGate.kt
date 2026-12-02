package mx.petmate.app.data.sync

import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType

/**
 * Que hacer con una operacion encolada segun su moderacion (spec 005, T-009; C-12).
 *
 * Son tres salidas y no dos: "no hay veredicto todavia" **no** es lo mismo que "rechazado".
 * La primera se vuelve a intentar y la segunda no, y confundirlas significa o publicar algo
 * rechazado o perder para siempre un texto que solo estaba esperando.
 */
sealed interface ModerationDecision {

    /** Aprobado: se puede enviar. */
    data object Send : ModerationDecision

    /** Sin veredicto aun. La operacion se queda en la cola y se vuelve a preguntar despues. */
    data object Wait : ModerationDecision

    /** Rechazado: no se envia y queda marcada para que el usuario lo vea (R-06). */
    data class Reject(val reason: ModerationRejection) : ModerationDecision
}

/**
 * De donde sale el veredicto de un contenido ya moderado.
 *
 * Es una funcion y no un servicio de moderacion: la moderacion de verdad ocurre **antes**, al
 * guardar (`ModeratedContent`, 001/T-038). Para cuando algo esta en la cola, el veredicto ya existe
 * o esta en camino, y aqui solo se consulta. Si esto llamara al moderador, un texto se moderaria
 * dos veces y se gastaria el servicio de paga de la unidad 004.
 */
fun interface ModerationVerdictSource {

    /** Veredicto de [ref], o `null` si todavia no hay. */
    suspend fun verdictOf(ref: SyncEntityRef): ModerationVerdict?
}

/**
 * Consulta la moderacion antes de dejar salir una escritura de texto (spec 005, T-009; plan D-09).
 *
 * El planificador ya decide el **orden** (`SyncScheduler`); esto decide el **permiso**. Van
 * separados porque son dos preguntas distintas: una vacuna espera a su mascota por dependencia de
 * datos, y un texto espera a su veredicto por politica de contenido.
 *
 * Es logica pura y no toca la red ni la base.
 */
class ModerationGate(private val source: ModerationVerdictSource) {

    /**
     * Que hacer con [item].
     *
     * Lo que **no** lleva texto moderable sale directo: un peso, un borrado o una desparasitacion no
     * tienen nada que moderar, y hacerlos esperar un veredicto que nunca llegara los dejaria
     * atorados en la cola para siempre.
     */
    suspend fun decide(item: QueuedOperation): ModerationDecision {
        if (!needsModeration(item)) return ModerationDecision.Send

        return when (val verdict = source.verdictOf(item.operation.target)) {
            // Sin veredicto todavia: espera. Es el caso que exige C-12.
            null, ModerationVerdict.NotValidated -> ModerationDecision.Wait

            ModerationVerdict.Approved -> ModerationDecision.Send

            is ModerationVerdict.Rejected -> ModerationDecision.Reject(verdict.reason)
        }
    }

    /**
     * Separa de la cola lo que puede salir, y de paso dice que hacer con el resto.
     *
     * Devuelve las tres listas juntas porque quien llama necesita las tres: enviar las aprobadas,
     * dejar las que esperan y marcar las rechazadas. Con solo las aprobadas, las rechazadas se
     * quedarian calladas en la cola y el usuario nunca sabria por que su texto no se publico.
     */
    suspend fun filter(queue: List<QueuedOperation>): ModerationFilter {
        val send = mutableListOf<QueuedOperation>()
        val wait = mutableListOf<QueuedOperation>()
        val reject = mutableListOf<Pair<QueuedOperation, ModerationRejection>>()
        for (item in queue) {
            when (val decision = decide(item)) {
                ModerationDecision.Send -> send += item
                ModerationDecision.Wait -> wait += item
                is ModerationDecision.Reject -> reject += item to decision.reason
            }
        }
        return ModerationFilter(send = send, wait = wait, reject = reject)
    }

    /**
     * `true` si [item] lleva texto que el usuario escribio.
     *
     * Se decide por el **tipo de entidad** y no mirando el payload: buscar palabras dentro del JSON
     * seria adivinar, y una entidad nueva con un campo de notas se colaria sin moderar. Con la
     * lista explicita, agregar una entidad obliga a decidir aqui si lleva texto o no.
     */
    private fun needsModeration(item: QueuedOperation): Boolean {
        // Borrar no publica nada. Si un borrado esperara veredicto, el contenido rechazado seria
        // justamente el que no se puede quitar.
        if (item.operation.action == SyncAction.Delete) return false
        return item.operation.target.type in CON_TEXTO_DEL_USUARIO
    }

    private companion object {
        /**
         * Entidades cuyo contenido lo escribe el usuario.
         *
         * `Allergy` y `Condition` llevan notas libres; `Pet` lleva el nombre. Los demas son datos
         * medidos o de catalogo (pesos, vacunas, desparasitaciones) y no hay nada que moderar.
         */
        val CON_TEXTO_DEL_USUARIO = setOf(
            SyncEntityType.Pet,
            SyncEntityType.Allergy,
            SyncEntityType.Condition,
        )
    }
}

/** Reparto de la cola tras consultar la moderacion. */
data class ModerationFilter(
    val send: List<QueuedOperation>,
    val wait: List<QueuedOperation>,
    val reject: List<Pair<QueuedOperation, ModerationRejection>>,
)
