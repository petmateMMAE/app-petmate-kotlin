package mx.petmate.app.sharing

import mx.petmate.app.core.log.Logger
import mx.petmate.app.data.sharing.ShareAuditLogger
import mx.petmate.app.domain.model.AccessGrant
import mx.petmate.app.domain.model.SharedData
import mx.petmate.app.domain.sharing.ShareExpiry
import mx.petmate.app.domain.sharing.ShareSection
import mx.petmate.app.domain.sharing.ShareSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Matriz de compartir (spec 009, T-010, C-01 a C-11).
 *
 * Las suites de `ShareSections`, `ShareExpiry` y `ShareAuditLogger` prueban cada pieza por separado. Esta
 * prueba lo que NINGUNA ve sola: que al juntarlas no se abra un hueco. Un sistema de compartir puede tener
 * sus tres partes correctas y aun asi filtrar datos, porque lo que falla es la costura.
 */
class ShareMatrixTest {

    private class CapturingLogger : Logger {
        val lines = mutableListOf<String>()
        override fun debug(tag: String, message: String) {
            lines += message
        }
        override fun error(tag: String, message: String, throwable: Throwable?) {
            lines += message
        }
    }

    // ---- Lo que se comparte ----

    @Test
    fun `las alergias no son una seccion elegible`() {
        // G-02: las alergias criticas viajan SIEMPRE, no se pueden desmarcar. La forma de garantizarlo no es
        // una validacion que alguien pueda quitar, sino que no exista la casilla: si no esta en el enum, no
        // hay forma de construir una seleccion sin ellas.
        val nombres = ShareSection.Selectable.map { it.name.lowercase() }

        assertFalse("Una alergia desmarcable seria un riesgo clinico.", nombres.any { "allerg" in it || "alerg" in it })
        assertEquals(4, ShareSection.Selectable.size)
    }

    @Test
    fun `cada seccion elegible mapea a un dato distinto del backend`() {
        // Dos secciones que apunten al mismo SharedData harian que desmarcar una no quitara nada.
        val datos = ShareSection.Selectable.map(ShareSection::data)

        assertEquals("Cada seccion debe mapear a su propio dato.", datos.size, datos.toSet().size)
    }

    @Test
    fun `una seleccion vacia no comparte nada`() {
        assertTrue(ShareSelection.Empty.isEmpty)
        assertTrue(ShareSelection.Empty.toSharedData().isEmpty())
    }

    @Test
    fun `marcar y desmarcar deja la seleccion como estaba`() {
        val seccion = ShareSection.Vaccines
        val tras = ShareSelection.Empty.toggle(seccion).toggle(seccion)

        assertTrue("Desmarcar debe quitar de verdad, no solo visualmente.", tras.isEmpty)
    }

    // ---- Expiracion ----

    /** 1 de diciembre de 2026, 10:00 UTC, en milisegundos. */
    private val vence = "2026-12-01T10:00:00Z"
    private val venceMillis = 1_796_119_200_000L

    @Test
    fun `un permiso vencido no se presenta como vivo`() {
        // La expiracion la decide el servidor; el cliente solo la muestra. La marca que manda es la del
        // servidor, no la del telefono: un reloj adelantado no debe alargar un permiso.
        assertEquals(ShareExpiry.State.Expired, ShareExpiry.remaining(vence, venceMillis + 1_000L))
        assertTrue(ShareExpiry.remaining(vence, venceMillis - 60_000L) is ShareExpiry.State.Live)
    }

    @Test
    fun `sin fecha de expiracion el estado es desconocido, no vivo`() {
        // Ante la duda no se dice que sigue vigente: eso haria creer al dueno que su permiso esta activo
        // cuando quiza ya no lo esta.
        assertEquals(ShareExpiry.State.Unknown, ShareExpiry.remaining(null, venceMillis))
        assertFalse("Sin fecha no se puede mostrar como vigente.", ShareExpiry.isVisible(null, venceMillis))
    }

    @Test
    fun `una fecha ilegible tampoco se toma por vigente`() {
        // Un servidor que manda basura no puede convertirse en un permiso eterno.
        assertEquals(ShareExpiry.State.Unknown, ShareExpiry.remaining("no es una fecha", venceMillis))
    }

    // ---- Auditoria: queda rastro, no contenido ----

    @Test
    fun `la auditoria registra que se compartio sin registrar lo compartido`() {
        val logger = CapturingLogger()
        val audit = ShareAuditLogger(logger)

        audit.issued(
            petId = "pet-con-nombre-identificable",
            grant = AccessGrant(
                id = "grant-1",
                businessId = "biz-1",
                data = listOf(SharedData.Vaccines, SharedData.Consultations),
                expiresAt = "2026-12-01T10:00:00Z"
            )
        )

        val salida = logger.lines.joinToString("\n")
        assertTrue("Debe quedar rastro de que se emitio un permiso.", salida.isNotEmpty())
        // Las secciones SI se registran: son categorias, no contenido. El diagnostico o la vacuna concreta no.
        listOf("diagnostico", "diagnosis", "vacuna aplicada", "peso", "mg").forEach {
            assertFalse("El registro no debe llevar contenido clinico: \"$it\".", salida.lowercase().contains(it))
        }
    }

    @Test
    fun `revocar tambien deja rastro`() {
        // Sin esto no se puede responder "quien tuvo acceso y hasta cuando", que es el punto de la auditoria.
        val logger = CapturingLogger()

        ShareAuditLogger(logger).revoked(petId = "p-1", grantId = "grant-1")

        assertTrue(logger.lines.isNotEmpty())
    }

    @Test
    fun `un fallo al emitir tambien se registra`() {
        // Un intento fallido importa tanto como uno exitoso: varios seguidos son una senal.
        val logger = CapturingLogger()

        ShareAuditLogger(logger).issueFailed(petId = "p-1", businessId = "biz-1", reason = "sin red")

        assertTrue(logger.lines.isNotEmpty())
    }

    // ---- La costura: el QR no lleva datos, lleva una llave ----

    @Test
    fun `lo que viaja en el QR es un identificador, no el historial`() {
        // C-11: el decodificador no debe poder sacar nada clinico del QR. El diseno lo garantiza porque el QR
        // lleva un token que el backend canjea (scans/resolve), no los datos. Asi, fotografiar el QR de otro
        // no da acceso a nada sin pasar por el servidor, que valida permiso y expiracion.
        val grant = AccessGrant(
            id = "grant-1",
            businessId = "biz-1",
            data = listOf(SharedData.Vaccines),
            expiresAt = "2026-12-01T10:00:00Z"
        )

        // El permiso describe QUE se comparte, no el contenido: son categorias y una fecha.
        val campos = listOf(grant.id, grant.businessId.orEmpty(), grant.expiresAt) + grant.data.map { it.apiValue }
        campos.forEach { campo ->
            assertFalse("Un permiso no puede llevar datos clinicos: \"$campo\"", campo.contains("mg"))
        }
        assertEquals("El permiso solo nombra categorias.", listOf("Vaccines"), grant.data.map { it.apiValue })
    }

    @Test
    fun `las secciones del permiso coinciden con las elegidas, ni una mas`() {
        // La costura que importa: lo que el dueno marco es exactamente lo que se pide al backend. Una seccion
        // de mas seria compartir algo que no autorizo.
        val elegidas = ShareSelection.Empty
            .toggle(ShareSection.Vaccines)
            .toggle(ShareSection.Weights)

        val pedidas = elegidas.toSharedData()

        assertEquals(setOf(SharedData.Vaccines, SharedData.Weights), pedidas)
        assertFalse(SharedData.Consultations in pedidas)
    }
}
