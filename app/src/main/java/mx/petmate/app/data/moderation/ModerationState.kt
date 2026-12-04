package mx.petmate.app.data.moderation

import mx.petmate.app.domain.moderation.ModerationRejection

/**
 * En que punto de la moderacion esta un texto que se guardo sin red (spec 004, T-005).
 *
 * Son tres estados a proposito, y la pantalla los muestra distinto porque significan cosas distintas:
 * "todavia no se revisa" no es lo mismo que "no se puede publicar". Mezclarlos haria que el usuario borre y
 * reescriba algo que solo estaba esperando.
 */
sealed interface ModerationState {

    /** Guardado en el telefono, sin revisar: no habia red. Se revisa al sincronizar. */
    data object Pending : ModerationState

    /** Revisado y aprobado: puede enviarse. */
    data object Approved : ModerationState

    /**
     * Revisado y rechazado. NO se envia, pero el texto se conserva: el usuario tiene que poder verlo para
     * corregirlo. Borrarlo seria perder lo que escribio sin decirle que paso.
     */
    data class Rejected(val reason: ModerationRejection) : ModerationState

    /** Si puede salir hacia el servidor. */
    val isSendable: Boolean get() = this is Approved

    /** Si el usuario tiene algo que corregir. */
    val needsAttention: Boolean get() = this is Rejected
}
