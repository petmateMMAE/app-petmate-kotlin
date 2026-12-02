package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.domain.repository.AiRepository

class GetAssistantConsentUseCase @Inject constructor(private val repository: AiRepository) {
    suspend operator fun invoke() = repository.getConsent()
}
