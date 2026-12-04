package mx.petmate.app.data.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.VerificationApiService
import mx.petmate.app.data.remote.dto.VerifyEmailRequestDto
import mx.petmate.app.domain.repository.VerificationRepository

/** Habla con `users/me/resend-verification` y `users/me/verify-email`; los limites son del servidor. */
@Singleton
class VerificationRepositoryImpl @Inject constructor(
    private val api: VerificationApiService,
    private val caller: AuthorizedCaller,
    private val dispatchers: DispatcherProvider
) : VerificationRepository {

    override suspend fun resend(): AppResult<Unit> = withContext(dispatchers.io) {
        when (val result = caller.call { api.resend(it) }) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> result
        }
    }

    override suspend fun verify(code: String): AppResult<Unit> = withContext(dispatchers.io) {
        when (val result = caller.call { api.verify(it, VerifyEmailRequestDto(code)) }) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> result
        }
    }
}
