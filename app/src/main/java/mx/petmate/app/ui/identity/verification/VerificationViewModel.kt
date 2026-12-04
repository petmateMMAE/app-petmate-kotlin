package mx.petmate.app.ui.identity.verification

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
import mx.petmate.app.domain.usecase.ResendCodeUseCase
import mx.petmate.app.domain.usecase.VerifyEmailUseCase

/** Estado de la pantalla de verificacion (spec 002, T-013). Sin temporizador propio: los limites son del servidor. */
data class VerificationUiState(
    val code: String = "",
    val isSubmitting: Boolean = false,
    val isResending: Boolean = false,
    val resent: Boolean = false,
    val isVerified: Boolean = false,
    val error: UiText? = null
)

@HiltViewModel
class VerificationViewModel @Inject constructor(
    private val verify: VerifyEmailUseCase,
    private val resend: ResendCodeUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(VerificationUiState())
    val state: StateFlow<VerificationUiState> = _state.asStateFlow()

    fun onCodeChanged(value: String) {
        _state.update { it.copy(code = value.filter(Char::isDigit).take(VerifyEmailUseCase.CODE_LENGTH), error = null) }
    }

    fun onSubmit() {
        if (_state.value.isSubmitting || _state.value.isVerified) return
        _state.update { it.copy(isSubmitting = true, error = null, resent = false) }
        viewModelScope.launch {
            when (val result = verify(_state.value.code)) {
                is AppResult.Success -> _state.update { it.copy(isSubmitting = false, isVerified = true) }
                is AppResult.Failure -> _state.update { it.copy(isSubmitting = false, error = result.error.toText()) }
            }
        }
    }

    fun onResend() {
        if (_state.value.isResending) return
        _state.update { it.copy(isResending = true, error = null, resent = false) }
        viewModelScope.launch {
            when (val result = resend()) {
                is AppResult.Success -> _state.update { it.copy(isResending = false, resent = true) }
                is AppResult.Failure -> _state.update { it.copy(isResending = false, error = result.error.toText()) }
            }
        }
    }

    private fun AppError.toText(): UiText = UiText.Resource(
        when {
            this is AppError.Validation || this.isServer(HTTP_BAD_REQUEST) -> R.string.verify_error_code
            this.isServer(HTTP_TOO_MANY_REQUESTS) -> R.string.verify_error_throttled
            this == AppError.Network || this == AppError.Timeout -> R.string.error_network
            else -> R.string.verify_error_generic
        }
    )

    private fun AppError.isServer(status: Int) = this is AppError.Server && code == status

    private companion object {
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
