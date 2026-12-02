package mx.petmate.app.domain.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Consultation
import mx.petmate.app.domain.model.ConsultationDraft
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.domain.repository.ConsultationDraftRepository
import mx.petmate.app.domain.repository.VeterinaryRepository
import org.junit.Assert.assertSame
import org.junit.Test

/** Borrador de consulta y mensajes sin red (spec 014/T-005 y 016/T-006). */
class SaveAndSendUseCasesTest {

    private val draft = ConsultationDraft("p1", "Motivo", "Dx")

    @Test
    fun `el borrador se borra solo si el servidor acepto la consulta`() = runBlocking {
        val vet = mockk<VeterinaryRepository>()
        val drafts = mockk<ConsultationDraftRepository>()
        coEvery { drafts.delete("p1") } returns AppResult.Success(Unit)
        val useCase = SaveConsultationUseCase(vet, drafts)

        coEvery { vet.createConsultation(draft) } returns AppResult.Failure(AppError.Network)
        useCase(draft)
        coVerify(exactly = 0) { drafts.delete(any()) }

        coEvery { vet.createConsultation(draft) } returns AppResult.Success(mockk<Consultation>())
        useCase(draft)
        coVerify(exactly = 1) { drafts.delete("p1") }
    }

    @Test
    fun `un mensaje sin red queda pendiente y con red sale directo`() = runBlocking {
        val chat = mockk<ChatRepository>()
        val sent = mockk<Message>()
        val queued = mockk<Message>()
        val useCase = SendMessageUseCase(chat)

        coEvery { chat.send("c1", MessageContent.Text("hola")) } returns AppResult.Success(sent)
        assertSame(sent, (useCase("c1", "  hola ") as AppResult.Success).data)

        coEvery { chat.send("c1", MessageContent.Text("hola")) } returns AppResult.Failure(AppError.Network)
        coEvery { chat.queue("c1", "hola") } returns AppResult.Success(queued)
        assertSame(queued, (useCase("c1", "hola") as AppResult.Success).data)

        coEvery { chat.send("c1", MessageContent.Text("hola")) } returns AppResult.Failure(AppError.Server(400))
        useCase("c1", "hola")
        coVerify(exactly = 1) { chat.queue(any(), any()) }
    }
}
