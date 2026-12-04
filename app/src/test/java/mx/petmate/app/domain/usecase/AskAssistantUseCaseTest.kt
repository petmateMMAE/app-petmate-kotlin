package mx.petmate.app.domain.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn
import mx.petmate.app.domain.repository.AiRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Limites que el backend impone a la pregunta y al historial (pm-173). */
class AskAssistantUseCaseTest {

    private val repository = mockk<AiRepository>()
    private val useCase = AskAssistantUseCase(repository)

    @Test
    fun `la pregunta se recorta a 500 caracteres y el historial a los ultimos 6 turnos de 1000`() = runBlocking {
        val question = slot<String>()
        val history = slot<List<AssistantTurn>>()
        coEvery { repository.ask("p1", capture(question), capture(history)) } returns AssistantResult.Unavailable
        val turns = List(10) { AssistantTurn(it % 2 == 0, "t$it" + "x".repeat(2000)) }

        useCase("p1", "  " + "q".repeat(900) + "  ", turns)

        assertEquals(AskAssistantUseCase.MAX_QUESTION_LENGTH, question.captured.length)
        assertEquals(6, history.captured.size)
        assertEquals(true, history.captured.all { it.content.length == AskAssistantUseCase.MAX_TURN_LENGTH })
        assertEquals("t4", history.captured.first().content.take(2))
    }

    @Test
    fun `los turnos vacios no se mandan`() = runBlocking {
        val history = slot<List<AssistantTurn>>()
        coEvery { repository.ask(any(), any(), capture(history)) } returns AssistantResult.Unavailable

        useCase("p1", "hola", listOf(AssistantTurn(true, "  "), AssistantTurn(false, "ok")))

        assertEquals(1, history.captured.size)
        assertFalse(history.captured.any { it.content.isBlank() })
        coVerify(exactly = 1) { repository.ask(any(), any(), any()) }
    }

    @Test
    fun `un turno no imprime su contenido`() {
        assertEquals("AssistantTurn(fromUser=true)", AssistantTurn(true, "dato privado de la mascota").toString())
    }
}
