package mx.petmate.app.data.moderation

import javax.inject.Inject
import javax.inject.Singleton
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.CheckTextRequestDto
import mx.petmate.app.data.remote.CheckTextResponseDto
import mx.petmate.app.data.remote.ModerationApiService
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Moderacion contra el backend (spec 004, T-002). Texto e imagen se revisan de verdad; el video sigue como
 * [ModerationVerdict.NotValidated] (fail-closed) porque el backend no lo modera.
 *
 * Nunca lanza: cualquier error (sin red, 503 con la moderacion apagada, 400, sesion vencida) es "no validado",
 * que bloquea la publicacion pero se puede reintentar. No se registra el contenido (constitucion P6).
 */
@Singleton
class RemoteModerationGateway @Inject constructor(
    private val api: ModerationApiService,
    private val caller: AuthorizedCaller
) : ModerationGateway {

    override suspend fun moderateText(text: String): ModerationVerdict =
        verdict(caller.call { api.checkText(it, CheckTextRequestDto(text)).data })

    /** Quien llama ya comprimio la foto; si aun pasa del tope de Azure no se manda. */
    override suspend fun moderateImage(bytes: ByteArray, mimeType: String): ModerationVerdict {
        if (bytes.size > MAX_IMAGE_BYTES) return ModerationVerdict.Rejected(ModerationRejection.FileTooLarge)
        val part = MultipartBody.Part.createFormData("file", "image", bytes.toRequestBody(mimeType.toMediaType()))
        return verdict(caller.call { api.checkImage(it, part).data })
    }

    private fun verdict(result: AppResult<CheckTextResponseDto?>): ModerationVerdict = when (result) {
        is AppResult.Success -> when (result.data?.approved) {
            true -> ModerationVerdict.Approved
            false -> ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
            null -> ModerationVerdict.NotValidated
        }
        is AppResult.Failure -> ModerationVerdict.NotValidated
    }

    override suspend fun moderateVideo(bytes: ByteArray, mimeType: String): ModerationVerdict =
        ModerationVerdict.NotValidated

    private companion object {
        const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    }
}
