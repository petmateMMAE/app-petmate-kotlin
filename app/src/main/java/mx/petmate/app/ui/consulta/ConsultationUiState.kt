package mx.petmate.app.ui.consulta

import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.MedicationDraft

/** Estado del formulario de consulta (spec 014, T-010). */
data class ConsultationUiState(
    val reason: String = "",
    val diagnosis: String = "",
    val weightKg: String = "",
    val medications: List<MedicationDraft> = emptyList(),
    /** Se recupero un borrador guardado: se avisa y se puede descartar. */
    val restored: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
    val fieldErrors: Map<String, UiText> = emptyMap(),
    /** Id de la consulta guardada; la pantalla lo consume y llama a [ConsultationViewModel.consumeSaved]. */
    val savedId: String? = null
) {
    val isEmpty: Boolean
        get() = reason.isBlank() && diagnosis.isBlank() && weightKg.isBlank() && medications.isEmpty()
}
