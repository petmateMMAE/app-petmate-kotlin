package mx.petmate.app.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.PhotoApiService
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.data.sync.AttachmentPayload
import mx.petmate.app.data.sync.OutboxSyncWorker
import mx.petmate.app.data.sync.SyncOutbox
import mx.petmate.app.domain.moderation.ModerationApproval
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncOperation
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import mx.petmate.app.core.upload.UploadProgress
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer

/** Carpeta de las fotos que esperan red; se vacia al borrar los datos locales. */
const val PENDING_PHOTOS_DIR = "pending-photos"

class PhotoRepositoryImpl @Inject constructor(
    private val api: PhotoApiService,
    private val caller: AuthorizedCaller,
    private val messageDao: MessageDao,
    private val sessionStore: SessionStore,
    private val dispatchers: DispatcherProvider,
    private val outbox: SyncOutbox,
    @ApplicationContext private val context: Context
) : PhotoRepository {

    override suspend fun queuePetPhoto(petId: String, jpeg: ByteArray): AppResult<Unit> = signedIn { owner ->
        runCatching {
            val folder = File(context.filesDir, PENDING_PHOTOS_DIR).apply { mkdirs() }
            val file = File(folder, "${UUID.randomUUID()}.jpg")
            file.writeBytes(jpeg)
            // Una mascota creada sin red tiene que existir en el servidor antes que su foto.
            val parent = SyncEntityRef(SyncEntityType.Pet, petId)
            outbox.enqueue(
                SyncOperation(
                    target = SyncEntityRef(SyncEntityType.PetPhoto, file.nameWithoutExtension),
                    action = SyncAction.Create,
                    payload = AttachmentPayload.petPhoto(owner, petId, file.absolutePath),
                    dependsOn = parent,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            OutboxSyncWorker.kick(context)
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Failure(AppError.Unknown(it)) }
        )
    }

    override suspend fun uploadPetPhoto(
        petId: String,
        jpeg: ByteArray,
        approval: ModerationApproval
    ): AppResult<String> = signedIn {
        caller.call { api.uploadPetPhoto(it, petId, part(jpeg)).data!!.url }
    }

    override suspend fun uploadBusinessPhoto(jpeg: ByteArray, approval: ModerationApproval): AppResult<String> =
        signedIn {
            val result = caller.call { api.uploadBusinessPhoto(it, part(jpeg)).data!!.photoUrl }
            if (result is AppResult.Success) sessionStore.saveBusinessPhoto(result.data)
            result
        }

    override fun savedBusinessPhoto(): String? = sessionStore.readBusinessPhoto()

    override suspend fun petPhotoUrl(petId: String): AppResult<String> = signedIn {
        caller.call { api.getPetPhotoUrl(it, petId).data!!.url }
    }

    override suspend fun sendChatPhoto(
        conversationId: String,
        jpeg: ByteArray,
        approval: ModerationApproval
    ): AppResult<Unit> = signedIn { owner ->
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
        MultipartBody.Part.createFormData("file", "photo.jpg", ProgressBody(jpeg.toRequestBody("image/jpeg".toMediaType())))
}

/** Cuerpo que avisa cuantos bytes ya salieron, para mostrar el porcentaje de la subida. */
private class ProgressBody(private val body: RequestBody) : RequestBody() {
    override fun contentType() = body.contentType()

    override fun contentLength() = body.contentLength()

    override fun writeTo(sink: BufferedSink) {
        val total = contentLength().coerceAtLeast(1L)
        val counting = object : ForwardingSink(sink) {
            var written = 0L

            override fun write(source: Buffer, byteCount: Long) {
                super.write(source, byteCount)
                written += byteCount
                UploadProgress.set(written.toFloat() / total)
            }
        }.buffer()
        UploadProgress.set(0f)
        body.writeTo(counting)
        counting.flush()
    }
}
