package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.AuthRepository

/** Restaura la sesion guardada al arrancar (spec 002, T-004). El resultado se ve en `sessionState`. */
class RestoreSessionUseCase @Inject constructor(private val repository: AuthRepository) {

    suspend operator fun invoke(): AppResult<Unit> {
        repository.restoreSession()
        return AppResult.Success(Unit)
    }
}
