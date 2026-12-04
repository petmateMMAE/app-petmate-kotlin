package mx.petmate.app.data.sync

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.local.entity.MessageEntity
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ChatApiService
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.MessageDto
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncOperation
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** La cola modera un mensaje pendiente antes de publicarlo (spec 016, T-006). */
class AttachmentSenderTest {

    private val chat = mockk<ChatApiService>()
    private val caller = mockk<AuthorizedCaller>()
    private val dao = mockk<MessageDao>(relaxed = true)
    private val moderation = mockk<ModerationGateway>()
    private val sender = AttachmentSender(chat, caller, dao, mockk<PhotoRepository>(), moderation) { "u1" }

    private val row = MessageEntity(
        ownerId = "u1", id = "local-1", conversationId = "c1", seq = MessageEntity.PENDING_SEQ,
        kind = "Text", isMine = true, text = "hola", createdAt = "2026-12-03T10:00:00Z",
        hasPhoto = false, status = "Pending", localId = "local-1"
    )

    private val item = QueuedOperation(
        localId = 1,
        operation = SyncOperation(
            SyncEntityRef(SyncEntityType.ChatMessage, "local-1"),
            SyncAction.Create,
            AttachmentPayload.chat("u1", "c1", "local-1"),
            null,
            1L
        ),
        idempotencyKey = "clave-1",
        state = SyncOperationState.Sending,
        attempts = 1,
        lastError = null
    )

    @Before
    fun setUp() {
        coEvery { dao.get("u1", "local-1") } returns row
        coEvery { caller.call<MessageDto>(any()) } coAnswers {
            AppResult.Success(firstArg<suspend (String) -> MessageDto>().invoke("Bearer x"))
        }
    }

    @Test
    fun `aprobado se publica con la clave de la operacion`() = runTest {
        coEvery { moderation.moderateText("hola") } returns ModerationVerdict.Approved
        val dto = MessageDto("m1", "c1", "1", "Text", true, "hola", "2026-12-03T10:00:01Z")
        coEvery { chat.sendMessage(any(), any(), "clave-1") } returns ApiResponse(200, "ok", dto)

        sender.send(item)

        coVerify(exactly = 1) { chat.sendMessage(any(), any(), "clave-1") }
        coVerify { dao.delete("u1", "local-1") }
    }

    @Test
    fun `rechazado queda como fallido y no se publica`() = runTest {
        coEvery { moderation.moderateText(any()) } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)

        assertEquals(AppResult.Success(null), sender.send(item))

        coVerify { dao.upsert(row.copy(status = "Failed")) }
        coVerify(exactly = 0) { chat.sendMessage(any(), any(), any()) }
    }

    @Test
    fun `sin poder revisarlo se reintenta despues`() = runTest {
        coEvery { moderation.moderateText(any()) } returns ModerationVerdict.NotValidated

        assertEquals(AppResult.Failure(AppError.Network), sender.send(item))

        coVerify(exactly = 0) { chat.sendMessage(any(), any(), any()) }
    }
}
