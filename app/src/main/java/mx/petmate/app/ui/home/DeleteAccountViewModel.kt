package mx.petmate.app.ui.home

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
import mx.petmate.app.domain.usecase.DeleteAccountUseCase

/** Estado de la pantalla de eliminacion permanente de cuenta (spec 017, T-011). */
data class DeleteAccountUiState(
    val password: String = "",
    val showConfirmDialog: Boolean = false,
    val isDeleting: Boolean = false,
    val passwordError: UiText? = null,
    val generalError: UiText? = null,
    val deleted: Boolean = false,
)

/**
 * Coordina la baja permanente de la cuenta pasando por [DeleteAccountUseCase] (spec 017, T-011).
 *
 * Exige confirmacion explicita y reautenticacion con la contrasena antes de llamar al servidor;
 * un 403 indica contrasena incorrecta y mantiene intacta la sesion.
 */
@HiltViewModel
class DeleteAccountViewModel @Inject constructor(
    private val deleteAccountUseCase: DeleteAccountUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(DeleteAccountUiState())
    val state: StateFlow<DeleteAccountUiState> = _state.asStateFlow()

    fun onPasswordChanged(value: String) {
        _state.update {
            it.copy(
                password = value,
                passwordError = null,
                generalError = null,
            )
        }
    }

    fun requestConfirmation() {
        val current = _state.value
        if (current.isDeleting || current.deleted) return
        if (current.password.isBlank()) {
            _state.update {
                it.copy(passwordError = UiText.Resource(R.string.delete_error_empty))
            }
            return
        }
        _state.update {
            it.copy(
                showConfirmDialog = true,
                passwordError = null,
                generalError = null,
            )
        }
    }

    fun dismissConfirmation() {
        _state.update { it.copy(showConfirmDialog = false) }
    }

    fun confirmDeletion() {
        val current = _state.value
        if (current.isDeleting || current.deleted) return
        val password = current.password
        if (password.isBlank()) {
            _state.update {
                it.copy(
                    showConfirmDialog = false,
                    passwordError = UiText.Resource(R.string.delete_error_empty),
                )
            }
            return
        }

        _state.update {
            it.copy(
                showConfirmDialog = false,
                isDeleting = true,
                passwordError = null,
                generalError = null,
            )
        }

        viewModelScope.launch {
            when (val result = deleteAccountUseCase(password)) {
                is AppResult.Success -> {
                    _state.update { it.copy(isDeleting = false, deleted = true) }
                }
                is AppResult.Failure -> {
                    val (fieldError, bannerError) = mapError(result.error)
                    _state.update {
                        it.copy(
                            isDeleting = false,
                            passwordError = fieldError,
                            generalError = bannerError,
                        )
                    }
                }
            }
        }
    }

    private fun mapError(error: AppError): Pair<UiText?, UiText?> = when (error) {
        is AppError.Server -> when (error.code) {
            HTTP_FORBIDDEN -> UiText.Resource(R.string.delete_error_password) to null
            HTTP_TOO_MANY_REQUESTS -> null to UiText.Resource(R.string.delete_error_throttled)
            else -> null to UiText.Resource(R.string.delete_error_generic)
        }
        AppError.Network, AppError.Timeout -> null to UiText.Resource(R.string.delete_error_network)
        is AppError.Validation -> UiText.Resource(R.string.delete_error_empty) to null
        else -> null to UiText.Resource(R.string.delete_error_generic)
    }

    private companion object {
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
