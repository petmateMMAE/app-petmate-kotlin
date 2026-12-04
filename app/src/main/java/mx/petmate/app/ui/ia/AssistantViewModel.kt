package mx.petmate.app.ui.ia

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.AssistantConsent
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.usecase.AskAssistantUseCase
import mx.petmate.app.domain.usecase.GetAssistantConsentUseCase
import mx.petmate.app.domain.usecase.ObserveSessionUseCase
import mx.petmate.app.domain.usecase.SetAssistantConsentUseCase

/** Una pregunta contestada. */
class Exchange(val question: String, val answer: String, val disclaimer: String)

data class AssistantUiState(
    /** null mientras no se sepa. */
    val accepted: Boolean? = null,
    val isLoading: Boolean = false,
    val question: String = "",
    /** Pregunta enviada que espera respuesta. */
    val pending: String? = null,
    val exchanges: List<Exchange> = emptyList(),
    @param:StringRes val problem: Int? = null
) {
    val canAsk: Boolean get() = accepted == true && pending == null && question.isNotBlank()
}

/** La conversacion vive solo en este estado: nunca va a disco ni al estado guardado de la actividad. */
@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val getConsent: GetAssistantConsentUseCase,
    private val setConsent: SetAssistantConsentUseCase,
    private val askAssistant: AskAssistantUseCase,
    observeSession: ObserveSessionUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    private var request: Job? = null
    private var consentRequest: Job? = null

    init {
        // Al cerrar sesion, borrar la cuenta o cambiar de usuario no queda nada de la conversacion.
        viewModelScope.launch {
            observeSession()
                .map { (it as? SessionState.SignedIn)?.user?.id }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    request?.cancel()
                    consentRequest?.cancel()
                    _state.value = AssistantUiState()
                }
        }
    }

    fun loadConsent() {
        _state.update { it.copy(isLoading = true, problem = null) }
        consentRequest = viewModelScope.launch { apply(getConsent()) }
    }

    fun changeConsent(accepted: Boolean) {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, problem = null) }
        consentRequest = viewModelScope.launch { apply(setConsent(accepted)) }
    }

    fun onQuestion(value: String) =
        _state.update { it.copy(question = value.take(AskAssistantUseCase.MAX_QUESTION_LENGTH), problem = null) }

    fun ask(petId: String) {
        val current = _state.value
        if (!current.canAsk) return
        val question = current.question.trim()
        val history = current.exchanges.flatMap {
            listOf(AssistantTurn(true, it.question), AssistantTurn(false, it.answer))
        }
        _state.update { it.copy(pending = question, question = "", problem = null) }
        request = viewModelScope.launch {
            val result = askAssistant(petId, question, history)
            _state.update {
                when (result) {
                    is AssistantResult.Answer -> it.copy(
                        pending = null,
                        exchanges = it.exchanges + Exchange(question, result.answer, result.disclaimer)
                    )
                    // La pregunta vuelve al campo para no tener que escribirla otra vez.
                    AssistantResult.NoConsent -> it.copy(pending = null, question = question, accepted = false)
                    AssistantResult.DailyLimit -> it.failed(question, R.string.assistant_daily_limit)
                    AssistantResult.Unavailable -> it.failed(question, R.string.assistant_unavailable)
                    AssistantResult.Offline -> it.failed(question, R.string.assistant_offline)
                }
            }
        }
    }

    private fun AssistantUiState.failed(question: String, @StringRes problem: Int) =
        copy(pending = null, question = question, problem = problem)

    private fun apply(result: AppResult<AssistantConsent>) = _state.update {
        when (result) {
            is AppResult.Success -> it.copy(isLoading = false, accepted = result.data.accepted)
            is AppResult.Failure -> it.copy(
                isLoading = false,
                problem = if (result.error == AppError.Network) {
                    R.string.assistant_offline
                } else {
                    R.string.assistant_unavailable
                }
            )
        }
    }
}
