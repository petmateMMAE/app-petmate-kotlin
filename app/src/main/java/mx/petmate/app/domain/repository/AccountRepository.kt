package mx.petmate.app.domain.repository

import mx.petmate.app.core.result.AppResult

/**
 * Operaciones irreversibles sobre la cuenta (spec 017, T-002). Esta separado de [SettingsRepository] a proposito:
 * cambiar un ajuste se deshace con otro toque; eliminar la cuenta no.
 *
 * Q-01 RESUELTA (01/12/2026) por el contrato, no por Miguel: `DELETE /api/v1/users/me/delete` con
 * `{ password }`. Una prueba de contrato del backend (AccountDeletionEndpointsTests) demuestra que
 * borra la cuenta con todo lo que cuelga de ella y que no toca las cuentas de los demas.
 * El periodo de gracia (Q-03) sigue abierto: el backend borra de inmediato, no al cabo de 30 dias.
 */
interface AccountRepository {
    /** Elimina la cuenta en el servidor. Pide la contrasena para reautenticar (R-05). */
    suspend fun deleteAccount(password: String): AppResult<Unit>
}
