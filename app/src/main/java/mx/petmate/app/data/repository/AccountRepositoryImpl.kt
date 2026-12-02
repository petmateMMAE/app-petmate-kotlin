package mx.petmate.app.data.repository

import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.data.remote.AccountApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.dto.DeleteAccountRequestDto
import mx.petmate.app.domain.repository.AccountRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Baja de cuenta contra el backend real (spec 017, T-002 y T-010).
 *
 * Contrato: `DELETE users/me/delete` con `{ password }`. Ver [AccountApiService] para los codigos.
 *
 * **Este repositorio solo habla con el servidor. No borra nada del telefono ni cierra la sesion.**
 * El orden de la limpieza local lo manda `DeleteAccountUseCase`, porque RT-04 exige que ocurra
 * *despues* de que el servidor confirme, y ese orden tiene que estar escrito en un solo lugar.
 *
 * La contrasena en blanco se rechaza aqui, sin salir a la red. El backend tambien la rechaza (400),
 * pero el campo vacio es un descuido de la pantalla y no vale gastarle un viaje ni uno de los cinco
 * intentos que el backend permite cada quince minutos.
 */
@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val api: AccountApiService,
    private val caller: AuthorizedCaller,
    private val dispatchers: DispatcherProvider,
    private val logger: Logger,
) : AccountRepository {

    override suspend fun deleteAccount(password: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            if (password.isBlank()) {
                return@withContext AppResult.Failure(
                    AppError.Validation(field = "password", reason = ValidationReason.REQUIRED),
                )
            }
            val response = caller.call { bearer ->
                api.deleteAccount(bearer, DeleteAccountRequestDto(password))
            }
            when (response) {
                is AppResult.Success -> {
                    logger.debug(TAG, "El servidor confirmo la baja de la cuenta")
                    AppResult.Success(Unit)
                }
                is AppResult.Failure -> response
            }
        }

    private companion object {
        const val TAG = "AccountRepository"
    }
}
