package mx.petmate.app.data.moderation

import javax.inject.Inject
import javax.inject.Singleton
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.moderation.ModerationApproval
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRequest
import mx.petmate.app.domain.moderation.moderated

/**
 * Camino unico por el que pasa todo el contenido que sube el usuario (001/T-038, C-25;
 * constitucion P13).
 *
 * La regla es una sola: primero se modera, y **solo si aprueba** se ejecuta [onApproved]. Si el
 * veredicto no deja publicar, [onApproved] no se llama nunca, asi que no hay nada que escribir en
 * Room ni que enviar al servidor: no queda rastro porque la escritura no ocurrio, no porque
 * alguien la deshaga despues. Deshacerla seria frágil; no hacerla no se puede equivocar.
 *
 * El [ModerationApproval] que recibe [onApproved] es el comprobante: las firmas que guardan o
 * envian contenido lo exigen, de modo que no se puede llamar a una escritura moderada sin haber
 * pasado por aqui.
 *
 * Ejemplo de uso:
 * ```
 * moderatedContent.publish(ModerationRequest.Text(descripcion)) { aprobacion ->
 *     repository.savePost(descripcion, aprobacion)
 * }
 * ```
 */
@Singleton
class ModeratedContent @Inject constructor(private val gateway: ModerationGateway) {

    /**
     * Modera [request] y, si aprueba, ejecuta [onApproved] y devuelve su resultado.
     *
     * Si no aprueba devuelve `AppResult.Failure` con un [ModerationRejected] dentro, y
     * [onApproved] no se ejecuta.
     */
    suspend fun <T> publish(
        request: ModerationRequest,
        onApproved: suspend (ModerationApproval) -> AppResult<T>
    ): AppResult<T> = moderated(gateway, request, onApproved)
}
