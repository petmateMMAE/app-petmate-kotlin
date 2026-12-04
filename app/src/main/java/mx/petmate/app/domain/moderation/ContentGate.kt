package mx.petmate.app.domain.moderation

import mx.petmate.app.core.result.AppResult

/**
 * Por aqui pasan las fotos antes de salir (spec 004). Fail-closed: solo lo aprobado se envia, y `send` recibe el
 * [ModerationApproval] que exigen las escrituras de foto (001/T-038). El texto pasa por `ModeratedContent`.
 */
object ContentGate {

    private const val MIME = "image/jpeg"

    suspend fun <T> image(
        moderation: ModerationGateway,
        jpeg: ByteArray,
        send: suspend (ByteArray, ModerationApproval) -> AppResult<T>
    ): AppResult<T> = moderated(moderation, ModerationRequest.Image(jpeg, MIME)) { send(jpeg, it) }
}
