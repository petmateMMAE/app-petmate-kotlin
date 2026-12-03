package mx.petmate.app.domain.repository

import mx.petmate.app.core.result.AppResult

/** Recuperacion de acceso (spec 002, T-004 y T-015). */
interface RecoveryRepository {

    /**
     * Pide el enlace para cambiar la contrasena. Es `Success` exista o no la cuenta (el backend responde
     * igual): quien llama no puede saber si el correo esta registrado. Falla con 429 al pasar de 3 solicitudes
     * por correo en 15 minutos.
     */
    suspend fun requestReset(email: String): AppResult<Unit>

    /** Cambia la contrasena con el codigo del correo. Falla con 400 si el codigo es invalido o ya vencio. */
    suspend fun resetPassword(token: String, newPassword: String): AppResult<Unit>
}
