package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.domain.repository.VerificationRepository

/** Confirma el codigo de 6 digitos del correo (spec 002, T-003). Un codigo mal formado no sale a la red. */
class VerifyEmailUseCase @Inject constructor(private val repository: VerificationRepository) {
    suspend operator fun invoke(code: String): AppResult<Unit> {
        val clean = code.trim()
        if (clean.length != CODE_LENGTH || !clean.all { it in '0'..'9' }) {
            return AppResult.Failure(AppError.Validation(field = "code", reason = ValidationReason.REQUIRED))
        }
        return repository.verify(clean)
    }

    companion object {
        const val CODE_LENGTH = 6
    }
}
