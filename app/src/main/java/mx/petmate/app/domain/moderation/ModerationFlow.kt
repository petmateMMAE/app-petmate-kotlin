package mx.petmate.app.domain.moderation

import kotlinx.coroutines.CancellationException
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult

/**
 * La unica logica de moderacion y el unico lugar que fabrica un [ModerationApproval] (001/T-038, C-25).
 *
 * Primero se modera y **solo si aprueba** se ejecuta `onApproved`, con el comprobante. Quien llama no puede
 * conseguir uno por otro lado, asi que una escritura que lo pide como parametro no se puede alcanzar sin pasar
 * por aqui. `ModeratedContent` (texto) y `ContentGate` (fotos) son solo fachadas de esta funcion.
 */
internal suspend fun <T> moderated(
    gateway: ModerationGateway,
    request: ModerationRequest,
    onApproved: suspend (ModerationApproval) -> AppResult<T>
): AppResult<T> = when (val verdict = verdictOf(gateway, request)) {
    is ModerationVerdict.Approved -> onApproved(ModerationApproval())
    is ModerationVerdict.Rejected -> AppResult.Failure(AppError.Unknown(ModerationRejected.NotAllowed(verdict.reason)))
    is ModerationVerdict.NotValidated -> AppResult.Failure(AppError.Unknown(ModerationRejected.CouldNotValidate))
}

/**
 * El contrato de [ModerationGateway] dice que no lanza, pero no se apoya en esa promesa: si lanza, es "no se pudo
 * validar" y no se publica (R-08). La cancelacion si sube, o se rompe la corrutina que la pidio.
 */
private suspend fun verdictOf(gateway: ModerationGateway, request: ModerationRequest): ModerationVerdict = try {
    when (request) {
        is ModerationRequest.Text -> gateway.moderateText(request.text)
        is ModerationRequest.Image -> gateway.moderateImage(request.bytes, request.mimeType)
        is ModerationRequest.Video -> gateway.moderateVideo(request.bytes, request.mimeType)
    }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    ModerationVerdict.NotValidated
}
