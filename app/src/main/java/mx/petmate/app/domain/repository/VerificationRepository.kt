package mx.petmate.app.domain.repository

import mx.petmate.app.core.result.AppResult

/** Verificacion de correo de la cuenta con sesion (spec 002, T-003). */
interface VerificationRepository {

    /** Pide un codigo nuevo de 6 digitos al correo de la cuenta. Falla con 429 al cuarto envio en 15 minutos. */
    suspend fun resend(): AppResult<Unit>

    /** Confirma el codigo. Falla con 400 si es incorrecto, vencido o ya usado; con 429 tras 5 intentos. */
    suspend fun verify(code: String): AppResult<Unit>
}
