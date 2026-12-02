package mx.petmate.app.data.moderation

import java.security.MessageDigest
import mx.petmate.app.data.remote.RetryInterceptor
import mx.petmate.app.domain.moderation.ModerationVerdict

/**
 * Que hacer cuando la moderacion falla, tarda o se repite (spec 004, T-008, C-10).
 *
 * **Fail-closed.** Timeout, 5xx y respuesta ambigua se traducen todos a `NotValidated`, que NO deja publicar.
 * Es la regla mas importante de la unidad: si un servicio caido aprobara, tirarlo seria la forma mas facil de
 * saltarse la moderacion, y eso convierte un problema de disponibilidad en un agujero de seguridad.
 *
 * **Idempotencia.** Cada solicitud lleva una clave derivada del contenido y del usuario. Repetir la misma
 * moderacion no duplica la subida ni el cargo al proveedor: el mismo texto del mismo usuario produce la misma
 * clave, asi que el servidor reconoce el reintento en vez de cobrarlo dos veces.
 *
 * Los tiempos salen de lo que el proyecto ya decidio para la red (001/T-033, `RetryInterceptor`): 3 intentos
 * con espera creciente. No se inventan numeros nuevos para la moderacion porque el fallo es el mismo —la red
 * o el servicio— y tener dos politicas distintas solo hace que una se olvide al cambiar la otra.
 */
object ModerationRetryPolicy {

    /** Intentos totales, incluido el primero. Mismo valor que la red. */
    const val MAX_ATTEMPTS = RetryInterceptor.DEFAULT_MAX_ATTEMPTS

    /** Espera inicial entre intentos; crece en cada uno. */
    const val BASE_DELAY_MILLIS = RetryInterceptor.DEFAULT_BASE_DELAY_MILLIS

    /**
     * Tiempo maximo de una moderacion antes de darla por no validada.
     *
     * 10 segundos: la moderacion ocurre con el usuario esperando a que su texto se publique. Mas alla de eso
     * la pantalla parece colgada y la persona vuelve a tocar el boton, que es peor que decirle "no se pudo
     * revisar, intentalo de nuevo".
     */
    const val TIMEOUT_MILLIS = 10_000L

    /** Si un fallo merece otro intento. Solo los transitorios. */
    fun shouldRetry(attempt: Int, failure: Failure): Boolean =
        attempt < MAX_ATTEMPTS - 1 && failure.isTransient

    /** Cuanto esperar antes del intento numero [attempt], contando desde 0. */
    fun delayFor(attempt: Int): Long = BASE_DELAY_MILLIS * (1L shl attempt)

    /**
     * Clave de idempotencia: el mismo contenido del mismo usuario siempre da la misma.
     *
     * Lleva el usuario ademas del contenido para que dos personas que escriben lo mismo —"Vacunado hoy", por
     * ejemplo— no compartan clave y una no reciba el veredicto de la otra.
     */
    fun idempotencyKey(userId: String, content: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$userId:$content".toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(KEY_LENGTH)

    /** Tipos de fallo, y si vale la pena reintentar. */
    enum class Failure(val isTransient: Boolean) {
        /** Se agoto el tiempo: el servicio puede estar lento, no caido. */
        Timeout(true),

        /** 5xx: problema del servidor, suele pasar solo. */
        ServerError(true),

        /** Corte de red. */
        NetworkError(true),

        /** Respuesta que no se entiende. No se reintenta: va a volver a no entenderse. */
        Ambiguous(false),

        /** 4xx: la peticion esta mal. Reintentarla da el mismo error y gasta cuota. */
        ClientError(false),
    }

    /**
     * Todo fallo termina en el mismo sitio: no validado, y por tanto no publicable.
     *
     * No recibe el tipo de fallo a proposito. Que la firma no lo acepte es la garantia: nadie puede agregar
     * manana un `when` que trate un fallo distinto, porque no hay nada sobre lo que ramificar. Un timeout y
     * un 5xx tienen que dar lo mismo, y aqui no hay forma de que dejen de darlo.
     */
    fun verdictForAnyFailure(): ModerationVerdict = ModerationVerdict.NotValidated

    private const val KEY_LENGTH = 32
}
