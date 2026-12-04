package mx.petmate.app.data.repository

import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.dto.ForgotPasswordRequestDto
import mx.petmate.app.data.remote.dto.ResetPasswordRequestDto
import mx.petmate.app.data.remote.toAppError
import mx.petmate.app.domain.repository.RecoveryRepository

/** `POST auth/forgot-password` (spec 002, T-004). Publico: sin token. */
class RecoveryRepositoryImpl(private val api: AuthApiService, private val dispatchers: DispatcherProvider) :
    RecoveryRepository {

    override suspend fun requestReset(email: String): AppResult<Unit> = withContext(dispatchers.io) {
        runCatching { api.forgotPassword(ForgotPasswordRequestDto(email)) }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Failure(it.toAppError()) }
        )
    }

    override suspend fun resetPassword(token: String, newPassword: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            runCatching { api.resetPassword(ResetPasswordRequestDto(token, newPassword)) }.fold(
                onSuccess = { AppResult.Success(Unit) },
                onFailure = { AppResult.Failure(it.toAppError()) }
            )
        }
}
