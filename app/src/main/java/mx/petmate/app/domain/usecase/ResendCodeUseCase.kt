package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.VerificationRepository

/** Pide otro codigo al correo de la cuenta (spec 002, T-003). El limite de envios lo impone el servidor. */
class ResendCodeUseCase @Inject constructor(private val repository: VerificationRepository) {
    suspend operator fun invoke(): AppResult<Unit> = repository.resend()
}
