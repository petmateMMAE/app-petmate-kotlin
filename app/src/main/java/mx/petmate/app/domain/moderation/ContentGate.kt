package mx.petmate.app.domain.moderation

import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult

/**
 * Por aqui pasan las fotos antes de salir (spec 004). Fail-closed: solo lo aprobado se envia. El texto se modera
 * en sus casos de uso.
 */
object ContentGate {

    private const val MIME = "image/jpeg"

    suspend fun <T> image(
        moderation: ModerationGateway,
        jpeg: ByteArray,
        send: suspend (ByteArray) -> AppResult<T>
    ): AppResult<T> = when (val verdict = moderation.moderateImage(jpeg, MIME)) {
        ModerationVerdict.Approved -> send(jpeg)
        ModerationVerdict.NotValidated -> AppResult.Failure(AppError.Unknown(ModerationRejected.CouldNotValidate))
        is ModerationVerdict.Rejected ->
            AppResult.Failure(AppError.Unknown(ModerationRejected.NotAllowed(verdict.reason)))
    }
}
