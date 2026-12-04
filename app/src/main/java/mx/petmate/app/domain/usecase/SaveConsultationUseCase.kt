package mx.petmate.app.domain.usecase

import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Consultation
import mx.petmate.app.domain.model.ConsultationDraft
import mx.petmate.app.domain.repository.ConsultationDraftRepository
import mx.petmate.app.domain.repository.VeterinaryRepository

/**
 * Guarda la consulta y, solo si el servidor la acepto, borra el borrador (spec 014, T-005 y D-05).
 *
 * El peso se queda en la consulta: el backend no lo suma al historial de peso del carnet.
 */
class SaveConsultationUseCase(
    private val repository: VeterinaryRepository,
    private val drafts: ConsultationDraftRepository
) {
    suspend operator fun invoke(draft: ConsultationDraft): AppResult<Consultation> {
        val result = repository.createConsultation(draft)
        if (result is AppResult.Success) drafts.delete(draft.petId)
        return result
    }
}
