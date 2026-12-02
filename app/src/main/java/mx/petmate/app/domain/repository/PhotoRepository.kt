package mx.petmate.app.domain.repository

import mx.petmate.app.core.result.AppResult

/**
 * Fotos privadas de mascota y de chat. Las URL vienen firmadas y vencen: se piden al mostrar y no se guardan.
 */
interface PhotoRepository {
    suspend fun uploadPetPhoto(petId: String, jpeg: ByteArray): AppResult<String>

    /** Guarda la foto en el telefono y la sube por la cola cuando haya red. */
    suspend fun queuePetPhoto(petId: String, jpeg: ByteArray): AppResult<Unit>

    /** URL temporal de la foto subida de la mascota. */
    suspend fun petPhotoUrl(petId: String): AppResult<String>

    suspend fun sendChatPhoto(conversationId: String, jpeg: ByteArray): AppResult<Unit>

    suspend fun chatPhotoUrl(conversationId: String, messageId: String): AppResult<String>

    companion object {
        const val PET_MAX_BYTES = 2 * 1024 * 1024
        const val CHAT_MAX_BYTES = 1024 * 1024
    }
}
