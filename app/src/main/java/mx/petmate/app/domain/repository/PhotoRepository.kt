package mx.petmate.app.domain.repository

import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.moderation.ModerationApproval

/**
 * Fotos privadas de mascota y de chat. Las URL vienen firmadas y vencen: se piden al mostrar y no se guardan.
 */
interface PhotoRepository {
    /** Exige el comprobante de moderacion (001/T-038): no se sube una foto que no paso por `ContentGate`. */
    suspend fun uploadPetPhoto(petId: String, jpeg: ByteArray, approval: ModerationApproval): AppResult<String>

    /** Guarda la foto en el telefono y la sube por la cola cuando haya red. */
    suspend fun queuePetPhoto(petId: String, jpeg: ByteArray): AppResult<Unit>

    /** URL temporal de la foto subida de la mascota. */
    suspend fun petPhotoUrl(petId: String): AppResult<String>

    /** Sube o reemplaza la foto del local (publica, hasta 1 MB). Exige el comprobante de moderacion. */
    suspend fun uploadBusinessPhoto(jpeg: ByteArray, approval: ModerationApproval): AppResult<String>

    /** La ultima foto que este telefono subio para el local, o null. */
    fun savedBusinessPhoto(): String?

    suspend fun sendChatPhoto(conversationId: String, jpeg: ByteArray, approval: ModerationApproval): AppResult<Unit>

    suspend fun chatPhotoUrl(conversationId: String, messageId: String): AppResult<String>

    companion object {
        const val PET_MAX_BYTES = 2 * 1024 * 1024
        const val CHAT_MAX_BYTES = 1024 * 1024
        const val BUSINESS_MAX_BYTES = 1024 * 1024
    }
}
