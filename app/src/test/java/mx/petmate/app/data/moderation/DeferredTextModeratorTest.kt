package mx.petmate.app.data.moderation

import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.log.Logger
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Moderacion diferida: lo que se escribio sin red (spec 004, T-005, C-04 y C-05). */
class DeferredTextModeratorTest {

    /** Devuelve un veredicto distinto en cada llamada, para probar el ciclo completo. */
    private class ScriptedGateway(private vararg val verdicts: ModerationVerdict) : ModerationGateway {
        var calls = 0
        override suspend fun moderateText(text: String): ModerationVerdict =
            verdicts[minOf(calls++, verdicts.lastIndex)]
        override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
        override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
    }

    private object SilentLogger : Logger {
        override fun debug(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private fun moderator(vararg verdicts: ModerationVerdict) =
        DeferredTextModerator(ScriptedGateway(*verdicts), ModerationAuditLogger(SilentLogger))

    @Test
    fun `al volver la red un pendiente aprobado queda listo para enviarse`() = runTest {
        val estado = moderator(ModerationVerdict.Approved).moderate("Firulais come bien")

        assertEquals(ModerationState.Approved, estado)
        assertTrue(estado.isSendable)
    }

    @Test
    fun `un pendiente rechazado no se envia y pide atencion`() = runTest {
        val estado = moderator(
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed),
        ).moderate("algo no permitido")

        assertEquals(ModerationState.Rejected(ModerationRejection.ContentNotAllowed), estado)
        assertFalse("Lo rechazado no sale.", estado.isSendable)
        assertTrue("El usuario tiene que verlo para corregirlo.", estado.needsAttention)
    }

    @Test
    fun `sin veredicto se queda pendiente, no se envia ni se marca rechazado`() = runTest {
        // Un pendiente que se enviara "porque ya esperamos bastante" convertiria quedarse sin red en la
        // forma de saltarse la moderacion. Y marcarlo rechazado seria acusar sin que nadie lo revisara.
        val estado = moderator(ModerationVerdict.NotValidated).moderate("hola")

        assertEquals(ModerationState.Pending, estado)
        assertFalse(estado.isSendable)
        assertFalse(estado.needsAttention)
    }

    @Test
    fun `ciclo completo, sin red queda pendiente y al volver la red se aprueba`() = runTest {
        // C-04: el texto se escribe sin senal, espera, y sale cuando vuelve la red.
        val moderator = moderator(ModerationVerdict.NotValidated, ModerationVerdict.Approved)

        val sinRed = moderator.moderate("nota del veterinario")
        val conRed = moderator.moderate("nota del veterinario")

        assertEquals(ModerationState.Pending, sinRed)
        assertEquals(ModerationState.Approved, conRed)
    }

    @Test
    fun `una tanda separa lo que puede salir de lo que no`() = runTest {
        val moderator = DeferredTextModerator(
            object : ModerationGateway {
                override suspend fun moderateText(text: String) = when {
                    text.contains("malo") -> ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
                    text.contains("espera") -> ModerationVerdict.NotValidated
                    else -> ModerationVerdict.Approved
                }
                override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
                override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
            },
            ModerationAuditLogger(SilentLogger),
        )

        val resultado = moderator.moderateBatch(
            mapOf("a" to "todo bien", "b" to "esto es malo", "c" to "espera"),
        )

        assertEquals("Solo sale lo aprobado.", listOf("a"), resultado.sendable)
        assertTrue(resultado.states["b"]!!.needsAttention)
        assertEquals(ModerationState.Pending, resultado.states["c"])
    }

    @Test
    fun `un fallo del servicio deja pendiente, no aprobado`() = runTest {
        // Si una excepcion aprobara, tirar el moderador seria la forma mas facil de publicar lo que sea.
        val moderator = DeferredTextModerator(
            object : ModerationGateway {
                override suspend fun moderateText(text: String): ModerationVerdict = error("sin red")
                override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
                override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.NotValidated
            },
            ModerationAuditLogger(SilentLogger),
        )

        assertEquals(ModerationState.Pending, moderator.moderate("hola"))
    }
}
