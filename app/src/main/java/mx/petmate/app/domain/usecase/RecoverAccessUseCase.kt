package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.RecoveryRepository

/**
 * Solicita el enlace de recuperacion (spec 002, T-004, A-07).
 *
 * Valida solo el correo y lo manda sin espacios. El resultado no distingue cuentas existentes de
 * inexistentes: es el del repositorio, y este no lo revela. El enlace trae un token que CAMBIA la contrasena
 * (Q-08): no hay codigo de 6 digitos.
 */
class RecoverAccessUseCase @Inject constructor(
    private val repository: RecoveryRepository,
    private val validator: ValidateCredentialsUseCase
) {
    suspend operator fun invoke(email: String): AppResult<Unit> {
        validator.validateEmail(email).firstOrNull()?.let { return AppResult.Failure(it) }
        return repository.requestReset(email.trim())
    }
}
