package mx.petmate.app.data.repository

import javax.inject.Inject
import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.PhotoApiService
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.repository.PhotoRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class PhotoRepositoryImpl @Inject constructor(
    private val api: PhotoApiService,
    private val caller: AuthorizedCaller,
    private val messageDao: MessageDao,
    private val sessionStore: SessionStore,
    private val dispatchers: DispatcherProvider
) : PhotoRepository {

    override suspend fun uploadPetPhoto(petId: String, jpeg: ByteArray): AppResult<String> = signedIn {
        caller.call { api.uploadPetPhoto(it, petId, part(jpeg)).data!!.url }
    }

    override suspend fun petPhotoUrl(petId: String): AppResult<String> = signedIn {
        caller.call { api.getPetPhotoUrl(it, petId).data!!.url }
    }

    override suspend fun sendChatPhoto(conversationId: String, jpeg: ByteArray): AppResult<Unit> = signedIn { owner ->
        when (val sent = caller.call { api.sendChatPhoto(it, conversationId, part(jpeg)).data!! }) {
            is AppResult.Failure -> AppResult.Failure(sent.error)
            is AppResult.Success -> {
                messageDao.upsert(sent.data.toEntity(owner))
                AppResult.Success(Unit)
            }
        }
    }

    override suspend fun chatPhotoUrl(conversationId: String, messageId: String): AppResult<String> = signedIn {
        caller.call { api.getChatPhotoUrl(it, conversationId, messageId).data!!.url }
    }

    /** Sin cuenta (demo) no se llama: el `AuthorizedCaller` cerraria el modo demo. */
    private suspend fun <T> signedIn(block: suspend (owner: String) -> AppResult<T>): AppResult<T> =
        withContext(dispatchers.io) {
            val owner = sessionStore.readUser()?.id ?: return@withContext AppResult.Failure(AppError.Unauthorized)
            block(owner)
        }

    private fun part(jpeg: ByteArray) =
        MultipartBody.Part.createFormData("file", "photo.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
}
