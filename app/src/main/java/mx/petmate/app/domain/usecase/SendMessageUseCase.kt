package mx.petmate.app.domain.usecase

import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.moderation.ContentGate
import mx.petmate.app.domain.repository.ChatRepository

/** Envia un texto; sin red lo deja pendiente en el telefono y sale al siguiente refresco (spec 016, T-006). */
class SendMessageUseCase(private val repository: ChatRepository) {

    suspend operator fun invoke(conversationId: String, text: String): AppResult<Message> =
        ContentGate.text(text.trim()) { clean ->
            val sent = repository.send(conversationId, MessageContent.Text(clean))
            val offline = sent is AppResult.Failure &&
                (sent.error == AppError.Network || sent.error == AppError.Timeout)
            if (offline) repository.queue(conversationId, clean) else sent
        }
}
