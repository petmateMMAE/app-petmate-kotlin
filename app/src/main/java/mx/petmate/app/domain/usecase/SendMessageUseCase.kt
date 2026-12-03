package mx.petmate.app.domain.usecase

import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejected
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.ChatRepository

/**
 * Envia un texto solo si el moderador lo aprueba (spec 016, T-006). Rechazado: no se envia ni se guarda. Sin
 * poder revisarlo (sin red o moderador caido) queda pendiente: la cola lo modera antes de publicarlo.
 */
class SendMessageUseCase(private val repository: ChatRepository, private val moderation: ModerationGateway) {

    suspend operator fun invoke(conversationId: String, text: String): AppResult<Message> {
        val clean = text.trim()
        return when (val verdict = moderation.moderateText(clean)) {
            ModerationVerdict.Approved -> {
                val sent = repository.send(conversationId, MessageContent.Text(clean))
                val offline = sent is AppResult.Failure &&
                    (sent.error == AppError.Network || sent.error == AppError.Timeout)
                if (offline) repository.queue(conversationId, clean) else sent
            }
            ModerationVerdict.NotValidated -> repository.queue(conversationId, clean)
            is ModerationVerdict.Rejected ->
                AppResult.Failure(AppError.Unknown(ModerationRejected.NotAllowed(verdict.reason)))
        }
    }
}
