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
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.usecase.ResetPasswordUseCase
import mx.petmate.app.domain.usecase.ValidateCredentialsUseCase

/** Estado de "Ya tengo un codigo" (spec 002, T-015): codigo del correo y contrasena nueva. */
data class ResetPasswordUiState(
    val code: String = "",
    val password: String = "",
    val confirmation: String = "",
    val codeError: UiText? = null,
    val passwordError: UiText? = null,
    val confirmationError: UiText? = null,
    val generalError: UiText? = null,
    val isSubmitting: Boolean = false,
    val isDone: Boolean = false
)

@HiltViewModel
class ResetPasswordViewModel @Inject constructor(private val reset: ResetPasswordUseCase) : ViewModel() {

    private val _uiState = MutableStateFlow(ResetPasswordUiState())
    val uiState: StateFlow<ResetPasswordUiState> = _uiState.asStateFlow()

    fun onCodeChanged(value: String) = _uiState.update {
        it.copy(code = value, codeError = null, generalError = null)
    }

    fun onPasswordChanged(value: String) = _uiState.update {
        it.copy(password = value, passwordError = null, generalError = null)
    }

    fun onConfirmationChanged(value: String) = _uiState.update {
        it.copy(confirmation = value, confirmationError = null, generalError = null)
    }

    fun onSubmit() {
        val current = _uiState.value
        if (current.isSubmitting) return
        _uiState.update {
            it.copy(
                isSubmitting = true,
                codeError = null,
                passwordError = null,
                confirmationError = null,
                generalError = null
            )
        }
        viewModelScope.launch {
            when (val result = reset(current.code, current.password, current.confirmation)) {
                is AppResult.Success -> _uiState.update { it.copy(isSubmitting = false, isDone = true) }
                is AppResult.Failure -> _uiState.update { show(it, result.error) }
            }
        }
    }

    private fun show(state: ResetPasswordUiState, error: AppError): ResetPasswordUiState {
        val message = error.toUiText()
        val base = state.copy(isSubmitting = false)
        return when {
            error is AppError.Validation && error.field == ResetPasswordUseCase.FIELD_CODE -> base.copy(
                codeError = message
            )
            error is AppError.Validation && error.field == ValidateCredentialsUseCase.FIELD_PASSWORD ->
                base.copy(passwordError = message)
            error is AppError.Validation -> base.copy(confirmationError = message)
            // 400 del servidor: codigo invalido, ya usado o vencido.
            error is AppError.Server && error.code == 400 ->
                base.copy(codeError = UiText.Resource(R.string.reset_code_invalid))
            else -> base.copy(generalError = message)
        }
    }
}
