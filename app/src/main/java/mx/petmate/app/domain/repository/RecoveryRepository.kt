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
}
