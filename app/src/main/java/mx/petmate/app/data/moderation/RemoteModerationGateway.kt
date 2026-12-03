package mx.petmate.app.data.moderation

import javax.inject.Inject
import javax.inject.Singleton
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.CheckTextRequestDto
import mx.petmate.app.data.remote.ModerationApiService
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict

/**
 * Moderacion contra el backend (spec 004, T-002). El texto se revisa de verdad; imagen y video siguen como
 * [ModerationVerdict.NotValidated] (fail-closed) porque el backend todavia solo tiene `moderation/check-text`.
 *
 * Nunca lanza: cualquier error (sin red, 503 con la moderacion apagada, 400, sesion vencida) es "no validado",
 * que bloquea la publicacion pero se puede reintentar. No se registra el texto (constitucion P6).
 */
@Singleton
class RemoteModerationGateway @Inject constructor(
    private val api: ModerationApiService,
    private val caller: AuthorizedCaller
) : ModerationGateway {

    override suspend fun moderateText(text: String): ModerationVerdict =
        when (val result = caller.call { api.checkText(it, CheckTextRequestDto(text)).data }) {
            is AppResult.Success -> when (result.data?.approved) {
                true -> ModerationVerdict.Approved
                false -> ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
                null -> ModerationVerdict.NotValidated
            }
            is AppResult.Failure -> ModerationVerdict.NotValidated
        }

    override suspend fun moderateImage(bytes: ByteArray, mimeType: String): ModerationVerdict =
        ModerationVerdict.NotValidated

    override suspend fun moderateVideo(bytes: ByteArray, mimeType: String): ModerationVerdict =
        ModerationVerdict.NotValidated
}
