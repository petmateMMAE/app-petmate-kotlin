package mx.petmate.app.domain.usecase

import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.AccountRepository
import mx.petmate.app.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * Elimina la cuenta y deja el telefono limpio (spec 017, T-010).
 *
 * El orden importa y es el unico lugar donde esta escrito:
 *
 * 1. Se manda la contrasena al servidor. Es la reautenticacion que exige D-01: no hay un paso
 *    aparte, el backend verifica la contrasena en la misma llamada y si no coincide responde 403
 *    **sin borrar nada**.
 * 2. Si el servidor no confirma, aqui se termina. No se borra nada local (RT-04) y no se encola
 *    para despues (D-04): una baja de cuenta a medias es peor que una baja que no ocurrio, porque
 *    deja al usuario sin datos y con la cuenta viva.
 * 3. Solo con el 200 en mano se borra lo local y se cierra la sesion, en ese orden: primero los
 *    datos, y al final el estado de sesion, que es lo que hace navegar a la bienvenida.
 */
class DeleteAccountUseCase @Inject constructor(
    private val accounts: AccountRepository,
    private val wipeLocalData: WipeLocalDataUseCase,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(password: String): AppResult<Unit> {
        val baja = accounts.deleteAccount(password)
        if (baja is AppResult.Failure) return baja
        wipeLocalData()
        authRepository.expireSession()
        return AppResult.Success(Unit)
    }
}
