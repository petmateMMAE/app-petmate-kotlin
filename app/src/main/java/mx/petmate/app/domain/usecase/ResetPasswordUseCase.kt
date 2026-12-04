package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.domain.repository.RecoveryRepository

/**
 * Cambia la contrasena con el codigo que llego por correo (spec 002, T-015).
 *
 * Valida el codigo (obligatorio, sin espacios) y la contrasena nueva con las reglas del registro
 * antes de llamar al servidor.
 */
class ResetPasswordUseCase @Inject constructor(
    private val repository: RecoveryRepository,
    private val validator: ValidateCredentialsUseCase
) {
    suspend operator fun invoke(token: String, password: String, confirmation: String): AppResult<Unit> {
        if (token.isBlank()) return AppResult.Failure(AppError.Validation(FIELD_CODE, ValidationReason.REQUIRED))
        validator.validateNewPassword(password, confirmation).firstOrNull()?.let { return AppResult.Failure(it) }
        return repository.resetPassword(token.trim(), password)
    }

    companion object {
        const val FIELD_CODE = "code"
    }
}
