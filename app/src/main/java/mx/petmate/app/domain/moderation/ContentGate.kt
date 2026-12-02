package mx.petmate.app.domain.moderation

import mx.petmate.app.core.result.AppResult

/**
 * Por aqui pasa todo lo que el usuario escribe o adjunta antes de salir: nota de seguimiento, mensaje y fotos.
 *
 * Hoy envia directo: el backend no modera y el moderador de la app todavia no aprueba nada. Cuando exista, la
 * moderacion va aqui (consultar `ModerationGateway` y no llamar a [send] si no es publicable) y en ningun otro lado.
 */
object ContentGate {

    suspend fun <T> text(text: String, send: suspend (String) -> AppResult<T>): AppResult<T> = send(text)

    suspend fun <T> image(jpeg: ByteArray, send: suspend (ByteArray) -> AppResult<T>): AppResult<T> = send(jpeg)
}
