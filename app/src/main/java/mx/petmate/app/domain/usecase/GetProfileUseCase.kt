package mx.petmate.app.domain.usecase

import javax.inject.Inject
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.UserProfile
import mx.petmate.app.domain.repository.AuthRepository

/** Obtiene el perfil propio desde el servidor. */
class GetProfileUseCase @Inject constructor(private val repository: AuthRepository) {
    suspend operator fun invoke(): AppResult<UserProfile> = repository.loadProfile()
}
