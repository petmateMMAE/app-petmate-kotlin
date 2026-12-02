package mx.petmate.app.ui.consulta

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.ConsultationDraft
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.repository.ConsultationDraftRepository
import mx.petmate.app.domain.repository.VeterinaryRepository
import mx.petmate.app.domain.usecase.ConsultationFieldError
import mx.petmate.app.domain.usecase.SaveConsultationUseCase
import mx.petmate.app.domain.usecase.ValidateConsultationUseCase

/** Formulario de consulta con borrador en el telefono (spec 014, T-010). */
@HiltViewModel
class ConsultationViewModel @Inject constructor(
    repository: VeterinaryRepository,
    private val drafts: ConsultationDraftRepository
) : ViewModel() {

    private val validate = ValidateConsultationUseCase()
    private val save = SaveConsultationUseCase(repository, drafts)

    private val _state = MutableStateFlow(ConsultationUiState())
    val state: StateFlow<ConsultationUiState> = _state.asStateFlow()

    private var petId: String? = null
    private var draftJob: Job? = null

    fun open(id: String) {
        if (petId == id) return
        petId = id
        _state.value = ConsultationUiState()
        viewModelScope.launch {
            val draft = (drafts.get(id) as? AppResult.Success)?.data ?: return@launch
            _state.update {
                // Si ya se empezo a escribir, lo nuevo manda.
                if (!it.isEmpty) {
                    it
                } else {
                    it.copy(
                        reason = draft.reason,
                        diagnosis = draft.diagnosis,
                        weightKg = draft.weightKg?.toString().orEmpty(),
                        medications = draft.medications,
                        restored = true
                    )
                }
            }
        }
    }

    fun onReason(value: String) = edit { it.copy(reason = value) }

    fun onDiagnosis(value: String) = edit { it.copy(diagnosis = value) }

    fun onWeight(value: String) = edit { it.copy(weightKg = value) }

    fun addMedication() = edit {
        if (it.medications.size >= ValidateConsultationUseCase.MEDICATIONS_MAX) {
            it
        } else {
            it.copy(medications = it.medications + MedicationDraft())
        }
    }

    fun onMedication(index: Int, value: MedicationDraft) = edit {
        it.copy(medications = it.medications.mapIndexed { i, med -> if (i == index) value else med })
    }

    fun removeMedication(index: Int) = edit {
        it.copy(medications = it.medications.filterIndexed { i, _ -> i != index })
    }

    fun discard() {
        val id = petId ?: return
        _state.value = ConsultationUiState()
        persist { drafts.delete(id) }
    }

    fun submit() {
        val id = petId ?: return
        val current = _state.value
        if (current.isSubmitting) return
        val check = validate(current.reason, current.diagnosis, current.weightKg, current.medications)
        if (!check.isValid) {
            _state.update {
                it.copy(
                    fieldErrors = check.errors.mapValues { (key, error) -> error.text(key) },
                    error = UiText.Resource(R.string.veterinary_error_check_fields)
                )
            }
            return
        }
        _state.update { it.copy(isSubmitting = true, error = null, fieldErrors = emptyMap()) }
        viewModelScope.launch {
            draftJob?.join()
            when (val result = save(current.toDraft(id, check.weightKg))) {
                is AppResult.Success -> _state.value = ConsultationUiState(savedId = result.data.id)
                is AppResult.Failure -> _state.update { it.copy(isSubmitting = false, error = result.error.text()) }
            }
        }
    }

    /** La pantalla ya aviso que se guardo: la proxima vez se empieza de cero. */
    fun consumeSaved() {
        petId = null
        _state.value = ConsultationUiState()
    }

    private fun edit(change: (ConsultationUiState) -> ConsultationUiState) {
        if (_state.value.isSubmitting) return
        _state.update { change(it).copy(error = null, fieldErrors = emptyMap()) }
        val id = petId ?: return
        val snapshot = _state.value
        val weight = snapshot.weightKg.replace(",", ".").toDoubleOrNull()
        persist { if (snapshot.isEmpty) drafts.delete(id) else drafts.save(snapshot.toDraft(id, weight)) }
    }

    /** Las escrituras del borrador van en fila para que una vieja no pise a una nueva. */
    private fun persist(write: suspend () -> Unit) {
        val previous = draftJob
        draftJob = viewModelScope.launch {
            previous?.join()
            write()
        }
    }

    private fun ConsultationUiState.toDraft(id: String, weight: Double?) = ConsultationDraft(
        petId = id,
        reason = reason.trim(),
        diagnosis = diagnosis.trim(),
        weightKg = weight,
        medications = medications
    )

    private fun ConsultationFieldError.text(key: String): UiText = when (this) {
        ConsultationFieldError.TooLong -> UiText.Resource(
            R.string.veterinary_error_too_long,
            listOf(ValidateConsultationUseCase.TEXT_MAX)
        )
        ConsultationFieldError.WeightRange -> UiText.Resource(
            R.string.veterinary_error_weight_range,
            listOf(ValidateConsultationUseCase.WEIGHT_MIN.toString(), ValidateConsultationUseCase.WEIGHT_MAX.toString())
        )
        ConsultationFieldError.TooManyMedications -> UiText.Resource(
            R.string.veterinary_error_medications_max,
            listOf(ValidateConsultationUseCase.MEDICATIONS_MAX)
        )
        ConsultationFieldError.Required -> UiText.Resource(
            when {
                key == "reason" -> R.string.veterinary_error_reason_required
                key == "diagnosis" -> R.string.veterinary_error_diagnosis_required
                key.endsWith("_name") -> R.string.veterinary_error_med_name
                key.endsWith("_dose") -> R.string.veterinary_error_med_dose
                key.endsWith("_frequency") -> R.string.veterinary_error_med_frequency
                else -> R.string.veterinary_error_med_duration
            }
        )
    }

    private fun AppError.text(): UiText = when (this) {
        is AppError.Server -> when (code) {
            403 -> UiText.Resource(R.string.veterinary_error_grant_expired)
            400 -> UiText.Resource(R.string.veterinary_error_bad_request)
            404 -> UiText.Resource(R.string.veterinary_error_pet_not_found)
            409 -> UiText.Resource(R.string.veterinary_error_conflict)
            else -> UiText.Resource(R.string.veterinary_error_server, listOf(code))
        }
        AppError.Network -> UiText.Resource(R.string.veterinary_error_network)
        AppError.Timeout -> UiText.Resource(R.string.veterinary_error_timeout)
        AppError.Unauthorized -> UiText.Resource(R.string.veterinary_error_session)
        is AppError.Validation -> UiText.Resource(R.string.veterinary_error_field, listOf(field))
        is AppError.Unknown -> UiText.Resource(R.string.veterinary_error_unknown)
    }
}
