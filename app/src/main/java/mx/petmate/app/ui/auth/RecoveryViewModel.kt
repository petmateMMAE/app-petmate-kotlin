package mx.petmate.app.ui.auth

import androidx.annotation.StringRes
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
import mx.petmate.app.domain.usecase.RecoverAccessUseCase

data class RecoveryUiState(
    val email: String = "",
    val isSending: Boolean = false,
    /** El servidor acepto: el aviso es el mismo exista o no la cuenta. */
    val isSent: Boolean = false,
    @param:StringRes val error: Int? = null
)

/** Recuperar el acceso (spec 002, T-015). Nada de lo que muestra revela si el correo esta registrado. */
@HiltViewModel
class RecoveryViewModel @Inject constructor(private val recover: RecoverAccessUseCase) : ViewModel() {

    private val _state = MutableStateFlow(RecoveryUiState())
    val state: StateFlow<RecoveryUiState> = _state.asStateFlow()

    fun onEmail(value: String) = _state.update { it.copy(email = value, error = null, isSent = false) }

    fun send() {
        if (_state.value.isSending) return
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            val result = recover(_state.value.email)
            _state.update {
                when (result) {
                    is AppResult.Success -> it.copy(isSending = false, isSent = true)
                    is AppResult.Failure -> it.copy(isSending = false, error = message(result.error))
                }
            }
        }
    }

    private fun message(error: AppError): Int = when {
        error is AppError.Validation -> R.string.recovery_invalid_email
        error is AppError.Server && error.code == TOO_MANY -> R.string.recovery_too_many
        else -> R.string.recovery_failed
    }

    private companion object {
        const val TOO_MANY = 429
    }
}
