package mx.petmate.app.data.sync

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ChatApiService
import mx.petmate.app.data.remote.dto.SendMessageRequestDto
import mx.petmate.app.data.repository.toEntity
import mx.petmate.app.domain.model.MessageStatus
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.domain.sync.SyncEntityType

/** Cuerpos de las operaciones de la cola que no son del carnet. Llevan la cuenta duena. */
object AttachmentPayload {
    fun chat(owner: String, conversationId: String, messageId: String): String = buildJsonObject {
        put("owner", owner)
        put("conversationId", conversationId)
        put("messageId", messageId)
    }.toString()

    /** `petId` va con ese nombre para que el ejecutor lo cambie por el id del servidor. */
    fun petPhoto(owner: String, petId: String, path: String): String = buildJsonObject {
        put("owner", owner)
        put("petId", petId)
        put("path", path)
    }.toString()
}

/** Envia lo que la cola guarda para el chat y las fotos de mascota (spec 005 y 016, T-006). */
class AttachmentSender(
    private val chat: ChatApiService,
    private val caller: AuthorizedCaller,
    private val messages: MessageDao,
    private val photos: PhotoRepository,
    private val moderation: ModerationGateway,
    private val currentUserId: suspend () -> String?
) {
    fun handles(type: SyncEntityType): Boolean = type == SyncEntityType.ChatMessage || type == SyncEntityType.PetPhoto

    suspend fun send(item: QueuedOperation): AppResult<String?> {
        val body = Json.parseToJsonElement(item.operation.payload).jsonObject
        fun text(key: String) = body.getValue(key).jsonPrimitive.content
        val owner = text("owner")
        // Es de otra cuenta que ya no esta en este telefono: se descarta, no se manda con la sesion actual.
        if (owner != currentUserId()) {
            if (item.operation.target.type == SyncEntityType.PetPhoto) File(text("path")).delete()
            return AppResult.Success(null)
        }
        return if (item.operation.target.type == SyncEntityType.PetPhoto) {
            sendPhoto(text("petId"), File(text("path")))
        } else {
            sendMessage(owner, text("conversationId"), text("messageId"), item.idempotencyKey)
        }
    }

    /** El chat deja de reintentar: el mensaje queda visible como fallido, con su boton. */
    suspend fun abandon(item: QueuedOperation): Boolean {
        if (item.operation.target.type != SyncEntityType.ChatMessage) return false
        val owner = currentUserId() ?: return false
        messages.get(owner, item.operation.target.id)
            ?.let { messages.upsert(it.copy(status = MessageStatus.Failed.name)) }
        return true
    }

    private suspend fun sendPhoto(petId: String, file: File): AppResult<String?> {
        if (!file.exists()) return AppResult.Success(null)
        val jpeg = file.readBytes()
        when (moderation.moderateImage(jpeg, "image/jpeg")) {
            ModerationVerdict.Approved -> Unit
            ModerationVerdict.NotValidated -> return AppResult.Failure(AppError.Network)
            // Rechazada: no se publica ni se conserva.
            is ModerationVerdict.Rejected -> {
                file.delete()
                return AppResult.Success(null)
            }
        }
        return when (val sent = photos.uploadPetPhoto(petId, jpeg)) {
            is AppResult.Failure -> AppResult.Failure(sent.error)
            is AppResult.Success -> {
                file.delete()
                AppResult.Success(null)
            }
        }
    }

    private suspend fun sendMessage(
        owner: String,
        conversationId: String,
        messageId: String,
        key: String
    ): AppResult<String?> {
        val row = messages.get(owner, messageId)?.takeIf { it.status == MessageStatus.Pending.name }
            ?: return AppResult.Success(null)
        when (moderation.moderateText(row.text)) {
            ModerationVerdict.Approved -> Unit
            // Sin revision no se publica: se reintenta mas tarde.
            ModerationVerdict.NotValidated -> return AppResult.Failure(AppError.Network)
            is ModerationVerdict.Rejected -> {
                messages.upsert(row.copy(status = MessageStatus.Failed.name))
                return AppResult.Success(null)
            }
        }
        val request = SendMessageRequestDto(conversationId, row.text)
        return when (val sent = caller.call { chat.sendMessage(it, request, key).data!! }) {
            is AppResult.Failure -> AppResult.Failure(sent.error)
            is AppResult.Success -> {
                messages.delete(owner, messageId)
                messages.upsert(sent.data.toEntity(owner))
                AppResult.Success(null)
            }
        }
    }
}
