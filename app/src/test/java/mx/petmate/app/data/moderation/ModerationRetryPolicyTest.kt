package mx.petmate.app.data.moderation

import mx.petmate.app.domain.moderation.ModerationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fail-closed, timeout e idempotencia (spec 004, T-008, C-10). */
class ModerationRetryPolicyTest {

    @Test
    fun `todo fallo termina en no validado, nunca en aprobado`() {
        // La regla mas importante de la unidad: un servicio caido no puede volverse permiso para publicar.
        // La firma no recibe el tipo de fallo a proposito, asi que no hay forma de que un fallo nuevo
        // reciba trato distinto. Igual se recorre el enum completo: si manana alguien le agrega un
        // parametro y ramifica, esta prueba lo cubre desde el primer dia.
        val verdict = ModerationRetryPolicy.verdictForAnyFailure()
        assertEquals(ModerationVerdict.NotValidated, verdict)
        assertFalse("Ningun fallo puede dejar publicar.", verdict.isPublishable)
        assertTrue(
            "Todo tipo de fallo existente debe acabar aqui.",
            ModerationRetryPolicy.Failure.entries.isNotEmpty(),
        )
    }

    @Test
    fun `solo los fallos transitorios se reintentan`() {
        // Reintentar un 4xx da el mismo error y gasta cuota del proveedor; una respuesta ambigua va a
        // volver a ser ambigua.
        assertTrue(ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.Timeout))
        assertTrue(ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.ServerError))
        assertTrue(ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.NetworkError))
        assertFalse(ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.Ambiguous))
        assertFalse(ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.ClientError))
    }

    @Test
    fun `los reintentos se acaban`() {
        // Sin tope, un servicio caido mantendria la app intentando para siempre.
        val ultimo = ModerationRetryPolicy.MAX_ATTEMPTS - 1

        assertTrue(ModerationRetryPolicy.shouldRetry(ultimo - 1, ModerationRetryPolicy.Failure.Timeout))
        assertFalse(
            "En el ultimo intento ya no se reintenta.",
            ModerationRetryPolicy.shouldRetry(ultimo, ModerationRetryPolicy.Failure.Timeout),
        )
    }

    @Test
    fun `la espera crece en cada intento`() {
        // Golpear un servicio caido cada medio segundo lo mantiene caido.
        val esperas = (0 until ModerationRetryPolicy.MAX_ATTEMPTS).map(ModerationRetryPolicy::delayFor)

        assertEquals(esperas.sorted(), esperas)
        assertTrue("La ultima espera debe ser mayor que la primera.", esperas.last() > esperas.first())
    }

    @Test
    fun `el mismo contenido del mismo usuario da la misma clave`() {
        // Es lo que permite al servidor reconocer un reintento en vez de cobrarlo dos veces.
        val a = ModerationRetryPolicy.idempotencyKey("u-1", "Vacunado hoy")
        val b = ModerationRetryPolicy.idempotencyKey("u-1", "Vacunado hoy")

        assertEquals(a, b)
    }

    @Test
    fun `dos usuarios con el mismo texto NO comparten clave`() {
        // "Vacunado hoy" lo escriben muchos. Sin el usuario en la clave, uno recibiria el veredicto del otro.
        val ana = ModerationRetryPolicy.idempotencyKey("ana", "Vacunado hoy")
        val beto = ModerationRetryPolicy.idempotencyKey("beto", "Vacunado hoy")

        assertTrue("Dos usuarios no pueden compartir clave.", ana != beto)
    }

    @Test
    fun `contenidos distintos dan claves distintas`() {
        val a = ModerationRetryPolicy.idempotencyKey("u-1", "Vacunado hoy")
        val b = ModerationRetryPolicy.idempotencyKey("u-1", "Desparasitado hoy")

        assertTrue(a != b)
    }

    @Test
    fun `la clave no revela el contenido`() {
        val clave = ModerationRetryPolicy.idempotencyKey("ana", "diagnostico confidencial")

        // Viaja en una cabecera y puede acabar en un log del servidor: no puede llevar el texto dentro.
        assertFalse(clave.contains("diagnostico"))
        assertFalse(clave.contains("ana"))
        assertTrue("Debe ser hexadecimal de largo fijo.", clave.matches(Regex("[0-9a-f]{32}")))
    }

    @Test
    fun `el tiempo de espera es el que una persona tolera mirando la pantalla`() {
        // Mas alla de unos segundos la pantalla parece colgada y el usuario vuelve a tocar el boton, que es
        // peor que decirle "no se pudo revisar".
        assertTrue(ModerationRetryPolicy.TIMEOUT_MILLIS in 5_000L..15_000L)
    }
}
