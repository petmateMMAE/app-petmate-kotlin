package mx.petmate.app.data.moderation

import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.log.Logger
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Matriz de moderacion (spec 004, T-011, C-01 a C-13).
 *
 * Una sola suite que recorre texto en linea, texto diferido e imagen contra cada respuesta posible del servicio
 * (aprobar, rechazar, no responder) con el MISMO doble, que cuenta las llamadas. Es lo que demuestra que no hay
 * atajos: lo que se guarda o se sube siempre paso por el servicio, una vez por contenido, y nada se publica
 * cuando no hubo un "aprobado".
 *
 * VIDEO: no se cubre porque esta entrega no sube video (decision registrada en la spec; el contrato lo admite,
 * la app no lo usa). Cuando exista un llamador, se agrega la fila aqui.
 */
class ModerationMatrixTest {

    @get:Rule val folder = TemporaryFolder()

    /** Responde lo que se le diga, o falla si [verdict] es null, y cuenta cada llamada. */
    private class CountingGateway(private val verdict: ModerationVerdict?) : ModerationGateway {
        var textCalls = 0
        var imageCalls = 0
        val total get() = textCalls + imageCalls

        override suspend fun moderateText(text: String): ModerationVerdict {
            textCalls++
            return verdict ?: throw IllegalStateException("sin respuesta")
        }

        override suspend fun moderateImage(bytes: ByteArray, mimeType: String): ModerationVerdict {
            imageCalls++
            return verdict ?: throw IllegalStateException("sin respuesta")
        }

        override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
    }

    private object SilentLogger : Logger {
        override fun debug(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private val audit = ModerationAuditLogger(SilentLogger)
    private val rechazo = ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x00)

    // ---- Texto en linea -------------------------------------------------------------------------------------

    @Test
    fun `texto en linea aprobado llama una vez y guarda una vez`() = runTest {
        val gateway = CountingGateway(ModerationVerdict.Approved)
        val guardados = mutableListOf<String>()

        InlineTextModerator(gateway, audit).moderateThenSave("hola") { guardados += it }

        assertEquals(1, gateway.textCalls)
        assertEquals(listOf("hola"), guardados)
    }

    @Test
    fun `texto en linea rechazado o sin respuesta no se guarda`() = runTest {
        for (verdict in listOf(rechazo, null)) {
            val gateway = CountingGateway(verdict)
            val guardados = mutableListOf<String>()

            val resultado = InlineTextModerator(gateway, audit).moderateThenSave("hola") { guardados += it }

            assertEquals("Siempre debe consultar al servicio.", 1, gateway.textCalls)
            assertTrue("Con $verdict no se guarda nada.", guardados.isEmpty())
            assertFalse(resultado.isPublishable)
        }
    }

    // ---- Texto diferido -------------------------------------------------------------------------------------

    @Test
    fun `texto diferido llama una vez por texto y solo envia lo aprobado`() = runTest {
        val gateway = CountingGateway(ModerationVerdict.Approved)

        val lote = DeferredTextModerator(gateway, audit).moderateBatch(mapOf("a" to "uno", "b" to "dos", "c" to "tres"))

        assertEquals("Una llamada por texto, ni mas ni menos.", 3, gateway.textCalls)
        assertEquals(listOf("a", "b", "c"), lote.sendable)
    }

    @Test
    fun `texto diferido rechazado no se envia y sin respuesta queda pendiente`() = runTest {
        val rechazado = DeferredTextModerator(CountingGateway(rechazo), audit).moderate("x")
        val sinRespuesta = DeferredTextModerator(CountingGateway(null), audit).moderate("x")

        assertEquals(ModerationState.Rejected(ModerationRejection.ContentNotAllowed), rechazado)
        // Sin veredicto no es un rechazo: se queda esperando y no se envia.
        assertEquals(ModerationState.Pending, sinRespuesta)
        assertFalse(rechazado.isSendable)
        assertFalse(sinRespuesta.isSendable)
    }

    @Test
    fun `reintentar un pendiente vuelve a consultar al servicio`() = runTest {
        // Sin atajos: un pendiente no se da por aprobado ni se recuerda como rechazado, se vuelve a preguntar.
        val gateway = CountingGateway(null)
        val moderator = DeferredTextModerator(gateway, audit)

        moderator.moderateBatch(mapOf("a" to "uno"))
        moderator.moderateBatch(mapOf("a" to "uno"))

        assertEquals(2, gateway.textCalls)
    }

    // ---- Imagen ---------------------------------------------------------------------------------------------

    @Test
    fun `imagen aprobada llama una vez, sube una vez y no deja temporal`() = runTest {
        val gateway = CountingGateway(ModerationVerdict.Approved)
        val store = FileSystemTemporaryStore(folder.newFolder())
        val subidas = mutableListOf<String>()

        ImageModerator(gateway, store, audit).moderateThenUpload(jpeg, "image/jpeg") { subidas += it.name }

        assertEquals(1, gateway.imageCalls)
        assertEquals(1, subidas.size)
        assertEquals(0, store.count())
    }

    @Test
    fun `imagen rechazada o sin respuesta no se sube y no deja temporal`() = runTest {
        for (verdict in listOf(rechazo, null)) {
            val gateway = CountingGateway(verdict)
            val store = FileSystemTemporaryStore(folder.newFolder())
            val subidas = mutableListOf<String>()

            ImageModerator(gateway, store, audit).moderateThenUpload(jpeg, "image/jpeg") { subidas += it.name }

            assertEquals(1, gateway.imageCalls)
            assertTrue("Con $verdict no se sube nada.", subidas.isEmpty())
            assertEquals("Con $verdict no puede quedar copia en la cache.", 0, store.count())
        }
    }

    // ---- Transversal ----------------------------------------------------------------------------------------

    @Test
    fun `una imagen nunca se consulta como texto ni al reves`() = runTest {
        val gateway = CountingGateway(ModerationVerdict.Approved)
        val store = FileSystemTemporaryStore(folder.newFolder())

        ImageModerator(gateway, store, audit).moderateThenUpload(jpeg, "image/jpeg") { }
        InlineTextModerator(gateway, audit).moderateThenSave("hola") { }

        assertEquals(1, gateway.imageCalls)
        assertEquals(1, gateway.textCalls)
        assertEquals(2, gateway.total)
    }

    @Test
    fun `la politica de reintento solo insiste en fallos transitorios y con limite`() {
        assertTrue(ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.Timeout))
        assertFalse(
            "Un error del cliente no se arregla reintentando.",
            ModerationRetryPolicy.shouldRetry(0, ModerationRetryPolicy.Failure.ClientError)
        )
        assertFalse(
            "Se acaba el limite de intentos.",
            ModerationRetryPolicy.shouldRetry(
                ModerationRetryPolicy.MAX_ATTEMPTS - 1,
                ModerationRetryPolicy.Failure.Timeout
            )
        )
    }
}
