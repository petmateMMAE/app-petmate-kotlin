package mx.petmate.app.domain.moderation

import mx.petmate.app.core.result.AppResult

/**
 * Por aqui pasan las fotos antes de salir. El texto (mensajes y notas) ya se modera en sus casos de uso.
 *
 * Las fotos salen directo: el backend solo modera texto, asi que el moderador nunca aprobaria una imagen.
 */
object ContentGate {

    suspend fun <T> image(jpeg: ByteArray, send: suspend (ByteArray) -> AppResult<T>): AppResult<T> = send(jpeg)
}
