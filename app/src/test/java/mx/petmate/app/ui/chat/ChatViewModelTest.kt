package mx.petmate.app.ui.chat

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.model.MessageStatus
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Chat de un seguimiento (spec 016, T-008, T-013). */
class ChatViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val messages = MutableStateFlow<List<Message>>(emptyList())
    private val chat = mockk<ChatRepository>(relaxed = true)
    private val photos = mockk<PhotoRepository>(relaxed = true)
    private val moderation = mockk<ModerationGateway>()

    private fun message(id: String, author: String, content: MessageContent = MessageContent.Text("hola")) =
        Message(id, "c1", author, content, "2026-12-01T10:00:00Z", MessageStatus.Sent)

    private fun vm(): ChatViewModel {
        every { chat.observeMessages("c1", any()) } returns messages
        coEvery { chat.refresh("c1") } returns AppResult.Success(0)
        coEvery { chat.markAsRead(any(), any()) } returns AppResult.Success(0)
        coEvery { moderation.moderateText(any()) } returns ModerationVerdict.Approved
        coEvery { moderation.moderateImage(any(), any()) } returns ModerationVerdict.Approved
        return ChatViewModel(chat, photos, moderation)
    }

    @Test
    fun `al abrir muestra los mensajes y marca leido hasta el ultimo ajeno`() = runTest {
        val vm = vm()
        vm.open("c1", closed = false)
        messages.value = listOf(message("m1", "vet"), message("m2", Message.AUTHOR_ME), message("m3", "vet"))

        assertEquals(3, vm.state.value.messages.size)
        assertFalse(vm.state.value.isLoading)
        coVerify(exactly = 1) { chat.markAsRead("c1", "m3") }
    }

    @Test
    fun `un fallo al refrescar deja el aviso y apaga la carga`() = runTest {
        val vm = vm()
        coEvery { chat.refresh("c1") } returns AppResult.Failure(AppError.Network)

        vm.open("c1", closed = false)

        assertEquals(R.string.chat_error_refresh, vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `enviar limpia el borrador y escribir mientras sale no lo pisa`() = runTest {
        val vm = vm()
        coEvery { chat.send("c1", MessageContent.Text("hola")) } returns
            AppResult.Success(message("m9", Message.AUTHOR_ME))
        vm.open("c1", closed = false)
        vm.onDraft("hola")

        vm.send()

        assertEquals("", vm.state.value.draft)
        assertFalse(vm.state.value.isSending)
    }

    @Test
    fun `un mensaje rechazado no se envia ni se encola y se explica`() = runTest {
        val vm = vm()
        coEvery { moderation.moderateText(any()) } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        vm.open("c1", closed = false)
        vm.onDraft("texto")

        vm.send()

        assertEquals(R.string.moderation_content_not_allowed, vm.state.value.error)
        assertEquals("texto", vm.state.value.draft)
        coVerify(exactly = 0) { chat.send(any(), any()) }
        coVerify(exactly = 0) { chat.queue(any(), any()) }
    }

    @Test
    fun `sin borrador o cerrado no se envia nada`() = runTest {
        val vm = vm()
        vm.open("c1", closed = true)
        vm.onDraft("hola")

        vm.send()

        assertFalse(vm.state.value.canSend)
        coVerify(exactly = 0) { chat.send(any(), any()) }
    }

    @Test
    fun `un 409 cierra el chat y un 400 dice que se rechazo`() = runTest {
        val vm = vm()
        vm.open("c1", closed = false)
        vm.onDraft("hola")
        coEvery { chat.send(any(), any()) } returns AppResult.Failure(AppError.Server(409))
        vm.send()
        assertTrue(vm.state.value.isClosed)
        assertEquals(R.string.chat_closed, vm.state.value.error)

        val other = vm()
        other.open("c1", closed = false)
        other.onDraft("hola")
        coEvery { chat.send(any(), any()) } returns AppResult.Failure(AppError.Server(400))
        other.send()
        assertEquals(R.string.chat_error_rejected, other.state.value.error)
    }

    @Test
    fun `el borrador se corta al largo maximo`() = runTest {
        val vm = vm()

        vm.onDraft("a".repeat(Message.MAX_TEXT_LENGTH + 50))

        assertEquals(Message.MAX_TEXT_LENGTH, vm.state.value.draft.length)
    }

    @Test
    fun `reintentar un mensaje que vuelve a fallar avisa`() = runTest {
        val vm = vm()
        vm.open("c1", closed = false)
        coEvery { chat.retry("c1", "m1") } returns AppResult.Failure(AppError.Network)

        vm.retry("m1")

        assertEquals(R.string.chat_error_send, vm.state.value.error)
    }

    @Test
    fun `una foto sale por el repositorio de fotos y un fallo se explica`() = runTest {
        val vm = vm()
        vm.open("c1", closed = false)
        coEvery { photos.sendChatPhoto("c1", any(), any()) } returns AppResult.Success(Unit)
        vm.sendPhoto(byteArrayOf(1, 2))
        assertFalse(vm.state.value.isSending)

        coEvery { photos.sendChatPhoto("c1", any(), any()) } returns AppResult.Failure(AppError.Network)
        vm.sendPhoto(byteArrayOf(1, 2))
        assertEquals(R.string.chat_error_send, vm.state.value.error)
    }

    @Test
    fun `las fotos de los mensajes piden su URL una sola vez`() = runTest {
        val vm = vm()
        coEvery { photos.chatPhotoUrl("c1", "m1") } returns AppResult.Success("https://foto/1")
        vm.open("c1", closed = false)

        messages.value = listOf(message("m1", "vet", MessageContent.Image("ref", null)))

        assertEquals("https://foto/1", vm.state.value.photos["m1"])
    }

    @Test
    fun `una foto rechazada no sale y se explica`() = runTest {
        val vm = vm()
        coEvery { moderation.moderateImage(any(), any()) } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        vm.open("c1", closed = false)

        vm.sendPhoto(byteArrayOf(1))

        assertEquals(R.string.moderation_content_not_allowed, vm.state.value.error)
        coVerify(exactly = 0) { photos.sendChatPhoto(any(), any(), any()) }
    }

    @Test
    fun `pide otra pagina solo si puede haber mensajes anteriores`() = runTest {
        val vm = vm()
        vm.open("c1", closed = false)
        messages.value = List(ChatRepository.PAGE_SIZE) { message("m$it", "vet") }
        assertTrue(vm.state.value.hasOlder)

        vm.loadOlder()

        verify { chat.observeMessages("c1", ChatRepository.PAGE_SIZE * 2) }
        assertFalse(vm.state.value.hasOlder)
    }
}
