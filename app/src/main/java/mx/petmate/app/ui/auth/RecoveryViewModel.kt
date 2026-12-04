package mx.petmate.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.usecase.RecoverAccessUseCase

/**
 * Estado de la recuperacion de acceso (spec 002, T-015).
 *
 * [isSent] es el **mismo** para una cuenta que existe y una que no: la pantalla nunca dice cual fue.
 */
data class RecoveryUiState(
    val email: String = "",
    val emailError: UiText? = null,
    val generalError: UiText? = null,
    val isSubmitting: Boolean = false,
    val isSent: Boolean = false
)

@HiltViewModel
class RecoveryViewModel @Inject constructor(private val recover: RecoverAccessUseCase) : ViewModel() {

    private val _uiState = MutableStateFlow(RecoveryUiState())
    val uiState: StateFlow<RecoveryUiState> = _uiState.asStateFlow()

    fun onEmailChanged(value: String) {
        _uiState.update { it.copy(email = value, emailError = null, generalError = null, isSent = false) }
    }

    fun onSubmit() {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, emailError = null, generalError = null) }
        viewModelScope.launch {
            when (val result = recover(_uiState.value.email)) {
                is AppResult.Success -> _uiState.update { it.copy(isSubmitting = false, isSent = true) }
                is AppResult.Failure -> {
                    val message = result.error.toUiText()
                    val isEmail = (result.error as? mx.petmate.app.core.result.AppError.Validation) != null
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            emailError = message.takeIf { isEmail },
                            generalError = message.takeIf { !isEmail }
                        )
                    }
                }
            }
        }
    }
}
