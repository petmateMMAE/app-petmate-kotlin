package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn
import mx.petmate.app.domain.repository.AiRepository

/** Pregunta al asistente respetando los limites del backend (pm-173). */
class AskAssistantUseCase @Inject constructor(private val repository: AiRepository) {

    suspend operator fun invoke(petId: String, question: String, history: List<AssistantTurn>): AssistantResult {
        val recent = history.filter { it.content.isNotBlank() }
            .takeLast(MAX_HISTORY_TURNS)
            .map { it.copy(content = it.content.take(MAX_TURN_LENGTH)) }
        return repository.ask(petId, question.trim().take(MAX_QUESTION_LENGTH), recent)
    }

    companion object {
        const val MAX_QUESTION_LENGTH = 500
        const val MAX_HISTORY_TURNS = 6
        const val MAX_TURN_LENGTH = 1000
    }
}
