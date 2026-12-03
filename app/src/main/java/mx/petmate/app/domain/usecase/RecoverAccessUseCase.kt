package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.domain.repository.AuthRepository

/** Pide la recuperacion del acceso por correo (spec 002, T-004). Solo revisa que haya algo con forma de correo. */
class RecoverAccessUseCase @Inject constructor(private val repository: AuthRepository) {

    suspend operator fun invoke(email: String): AppResult<Unit> {
        val clean = email.trim()
        val reason = when {
            clean.isEmpty() -> ValidationReason.REQUIRED
            !EMAIL.matches(clean) -> ValidationReason.INVALID_EMAIL
            else -> null
        }
        if (reason != null) return AppResult.Failure(AppError.Validation("email", reason))
        return repository.requestPasswordReset(clean)
    }

    private companion object {
        val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
