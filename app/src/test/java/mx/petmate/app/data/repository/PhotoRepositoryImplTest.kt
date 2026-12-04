package mx.petmate.app.data.repository

import android.content.Context
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.BusinessPhotoDto
import mx.petmate.app.data.remote.PhotoApiService
import mx.petmate.app.data.remote.SignedPetPhotoDto
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.MessageDto
import mx.petmate.app.data.remote.dto.MessagePhotoDto
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.data.sync.OutboxSyncWorker
import mx.petmate.app.data.sync.SyncOutbox
import mx.petmate.app.domain.moderation.ModerationApproval
import mx.petmate.app.util.testDispatcherProvider
import mx.petmate.app.util.usuarioFalso
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Fotos de mascotas y del chat: subida directa, URL firmada y cola sin red (spec 007/T-005 y T-006, 016/T-011). */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PhotoRepositoryImplTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val api = mockk<PhotoApiService>()
    private val caller = mockk<AuthorizedCaller>()
    private val messageDao = mockk<MessageDao>(relaxed = true)
    private val store = mockk<SessionStore>()
    private val outbox = mockk<SyncOutbox>(relaxed = true)
    private val context = mockk<Context>()
    private val jpeg = byteArrayOf(1, 2, 3)

    private lateinit var repository: PhotoRepositoryImpl

    @Before
    fun setUp() {
        every { context.filesDir } returns folder.root
        every { store.readUser() } returns usuarioFalso()
        coEvery { caller.call<Any>(any()) } coAnswers {
            val block = firstArg<suspend (String) -> Any>()
            runCatching { block("Bearer x") }.fold({ AppResult.Success(it) }, { AppResult.Failure(AppError.Network) })
        }
        mockkObject(OutboxSyncWorker.Companion)
        every { OutboxSyncWorker.kick(any()) } returns Unit
        repository =
            PhotoRepositoryImpl(
                api,
                caller,
                messageDao,
                store,
                testDispatcherProvider(UnconfinedTestDispatcher()),
                outbox,
                context
            )
    }

    @After
    fun tearDown() = unmockkObject(OutboxSyncWorker.Companion)

    @Test
    fun `subir la foto de una mascota devuelve la URL firmada`() = runTest {
        coEvery { api.uploadPetPhoto(any(), "p1", any()) } returns
            ApiResponse(200, "ok", SignedPetPhotoDto("https://f/p1"))

        assertEquals(
            "https://f/p1",
            (repository.uploadPetPhoto("p1", jpeg, ModerationApproval()) as AppResult.Success).data
        )
    }

    @Test
    fun `subir la foto del local devuelve la URL publica y la recuerda`() = runTest {
        coEvery { api.uploadBusinessPhoto(any(), any()) } returns
            ApiResponse(200, "ok", BusinessPhotoDto("https://f/local.jpg"))
        every { store.saveBusinessPhoto(any()) } returns Unit

        val url = (repository.uploadBusinessPhoto(jpeg, ModerationApproval()) as AppResult.Success).data

        assertEquals("https://f/local.jpg", url)
        verify { store.saveBusinessPhoto("https://f/local.jpg") }
    }

    @Test
    fun `pedir la URL de la foto de una mascota`() = runTest {
        coEvery { api.getPetPhotoUrl(any(), "p1") } returns ApiResponse(200, "ok", SignedPetPhotoDto("https://f/otra"))

        assertEquals("https://f/otra", (repository.petPhotoUrl("p1") as AppResult.Success).data)
    }

    @Test
    fun `una foto del chat se guarda en el telefono para el dueno de la sesion`() = runTest {
        val dto = MessageDto("m1", "c1", "5", "Photo", true, "", "2026-12-01T10:00:00Z", hasPhoto = true)
        coEvery { api.sendChatPhoto(any(), "c1", any()) } returns ApiResponse(200, "ok", dto)

        assertTrue(repository.sendChatPhoto("c1", jpeg, ModerationApproval()) is AppResult.Success)
        coVerify(exactly = 1) { messageDao.upsert(any<mx.petmate.app.data.local.entity.MessageEntity>()) }
    }

    @Test
    fun `pedir la URL de la foto de un mensaje`() = runTest {
        coEvery { api.getChatPhotoUrl(any(), "c1", "m1") } returns
            ApiResponse(200, "ok", MessagePhotoDto("m1", "https://f/m1", "2026-12-02T00:00:00Z"))

        assertEquals("https://f/m1", (repository.chatPhotoUrl("c1", "m1") as AppResult.Success).data)
    }

    @Test
    fun `sin red una falla del servidor llega como error sin lanzar`() = runTest {
        coEvery { api.getPetPhotoUrl(any(), any()) } throws java.io.IOException("sin red")

        assertTrue(repository.petPhotoUrl("p1") is AppResult.Failure)
    }

    @Test
    fun `sin sesion ninguna operacion sale a la red`() = runTest {
        every { store.readUser() } returns null

        assertEquals(AppError.Unauthorized, (repository.petPhotoUrl("p1") as AppResult.Failure).error)
        assertEquals(
            AppError.Unauthorized,
            (repository.uploadPetPhoto("p1", jpeg, ModerationApproval()) as AppResult.Failure).error
        )
        assertEquals(AppError.Unauthorized, (repository.queuePetPhoto("p1", jpeg) as AppResult.Failure).error)
    }

    @Test
    fun `sin red la foto se guarda en una carpeta y se encola despues de la mascota`() = runTest {
        assertTrue(repository.queuePetPhoto("local-1", jpeg) is AppResult.Success)

        val saved = java.io.File(folder.root, PENDING_PHOTOS_DIR).listFiles().orEmpty()
        assertEquals(1, saved.size)
        coVerify(exactly = 1) { outbox.enqueue(any()) }
        verify(exactly = 1) { OutboxSyncWorker.kick(context) }
    }
}
