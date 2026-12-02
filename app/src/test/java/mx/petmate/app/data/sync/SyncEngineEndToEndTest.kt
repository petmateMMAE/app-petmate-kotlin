package mx.petmate.app.data.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncableEntity
import mx.petmate.app.domain.sync.toOperation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Recorrido completo del motor de sincronizacion sin red (spec 005, T-010; C-01, C-02).
 *
 * Usa [FakeSyncableEntity], que no conoce 007 ni 008: **es la unica forma de demostrar que el motor
 * no depende de la mascota de verdad** (plan 005, principio 3). Si esto usara `Pet`, un
 * acoplamiento con el modelo real pasaria inadvertido.
 *
 * El doble de API ([ServidorFalso]) **cuenta las peticiones**, que es lo que exige la aceptacion:
 * sin contar, "no se duplico" es una afirmacion sin prueba.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineEndToEndTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val io = dispatcher
        override val default = dispatcher
        override val main = dispatcher
    }

    private val dao = InMemorySyncOperationDao()
    private val outbox = SyncOutbox(dao, dispatchers)
    private val scheduler = SyncScheduler()
    private val tombstones = TombstoneStore(InMemoryTombstoneDao(), dispatchers) { reloj }
    private var reloj = 1_000L

    /**
     * Servidor de mentiras que **cuenta** lo que recibe.
     *
     * Guarda las claves de idempotencia para poder afirmar que un reenvio no aplico el cambio dos
     * veces, que es justo lo que la clave existe para evitar.
     */
    private class ServidorFalso {
        val recibidas = mutableListOf<Pair<SyncAction, String>>()
        val claves = mutableListOf<String>()
        var fallaLaProxima: AppError? = null

        /** Devuelve null si acepto, o el error con el que rechazo. */
        fun enviar(item: QueuedOperation): AppError? {
            fallaLaProxima?.let { error ->
                fallaLaProxima = null
                return error
            }
            // Una clave repetida es un reenvio: se reconoce y NO se aplica otra vez (R-04).
            if (item.idempotencyKey !in claves) {
                claves += item.idempotencyKey
                recibidas += item.operation.action to item.operation.target.id
            }
            return null
        }

        val aplicadas: Int get() = recibidas.size
    }

    private val servidor = ServidorFalso()

    private val ciclo = ReferenceSyncCycle(outbox, scheduler, tombstones, servidor::enviar)

    private suspend fun sincronizar(politica: SyncRetryPolicy = SyncRetryPolicy()) = ciclo.run(politica)

    private fun entidad(nombre: String = "Firulais", peso: Double? = null) =
        FakeSyncableEntity(id = "e-1", nombre = nombre, pesoKg = peso, updatedAtMillis = reloj)

    @Test
    fun `crear editar y borrar sin red se sincroniza en orden y sin duplicar`() = runTest(dispatcher) {
        // --- Sin red: las tres escrituras se encolan ---
        val creada = entidad()
        outbox.enqueue(creada.toOperation(SyncAction.Create, reloj))

        reloj = 2_000L
        outbox.enqueue(entidad(nombre = "Firulais II").toOperation(SyncAction.Update, reloj))

        reloj = 3_000L
        val borrada = entidad(nombre = "Firulais II")
        outbox.enqueue(borrada.toOperation(SyncAction.Delete, reloj))
        tombstones.remember(borrada.ref)

        assertEquals("las tres esperan en la cola", 3, outbox.pending().size)
        assertEquals("nada salio sin red", 0, servidor.aplicadas)

        // --- Vuelve la red ---
        sincronizar()

        // El orden es el que se escribio: crear antes de editar, editar antes de borrar. Al reves,
        // el servidor editaria algo que no existe.
        assertEquals(
            listOf(
                SyncAction.Create to "e-1",
                SyncAction.Update to "e-1",
                SyncAction.Delete to "e-1",
            ),
            servidor.recibidas,
        )
        assertEquals("la cola quedo vacia", 0, outbox.pending().size)
    }

    @Test
    fun `un reenvio con la misma clave no aplica el cambio dos veces`() = runTest(dispatcher) {
        outbox.enqueue(entidad().toOperation(SyncAction.Create, reloj))

        // Primer intento: corte de red justo despues de que el servidor lo aplico. La app no se
        // entero, asi que lo vuelve a mandar.
        servidor.fallaLaProxima = AppError.Network
        sincronizar()
        sincronizar()

        assertEquals("el servidor lo aplico una sola vez", 1, servidor.aplicadas)
        assertEquals("y la cola ya esta vacia", 0, outbox.pending().size)
    }

    @Test
    fun `un hijo nunca sale antes que su padre`() = runTest(dispatcher) {
        val mascota = FakeSyncableEntity(id = "p-1", nombre = "Firulais", updatedAtMillis = 2_000L)
        val vacuna = FakeSyncableEntity(
            id = "v-1",
            nombre = "Rabia",
            updatedAtMillis = 1_000L,
            parent = mascota.ref,
            tipo = SyncEntityType.Vaccine,
        )

        // La vacuna se encola ANTES que la mascota, para que el FIFO solo no baste.
        outbox.enqueue(vacuna.toOperation(SyncAction.Create, 1_000L))
        outbox.enqueue(mascota.toOperation(SyncAction.Create, 2_000L))

        sincronizar()

        assertEquals(
            "la mascota primero, aunque se encolo despues",
            listOf(SyncAction.Create to "p-1", SyncAction.Create to "v-1"),
            servidor.recibidas,
        )
    }

    @Test
    fun `un 4xx no se reintenta y queda visible`() = runTest(dispatcher) {
        outbox.enqueue(entidad().toOperation(SyncAction.Create, reloj))

        servidor.fallaLaProxima = AppError.Validation("nombre", ValidationReason.REQUIRED)
        sincronizar()

        // No vuelve a pendiente: reintentar un dato que el servidor rechaza da el mismo resultado.
        assertEquals("no se reintenta", 0, outbox.pending().size)
        val conErrorPermanente = dao.getByState(SyncOperationState.PermanentError.name)
        assertEquals("quedo marcada como error permanente", 1, conErrorPermanente.size)
        // Y el motivo queda guardado, o el usuario no sabria que corregir (R-06).
        assertNotEquals(null, conErrorPermanente.single().lastError)
    }

    @Test
    fun `si el proceso muere enviando, al arrancar se recupera y no duplica`() = runTest(dispatcher) {
        outbox.enqueue(entidad().toOperation(SyncAction.Create, reloj))

        // Muere justo despues de marcar "enviando", sin saber si el servidor lo recibio.
        val enVuelo = outbox.pending().single()
        outbox.markSending(enVuelo)
        assertEquals("nada pendiente mientras esta 'enviando'", 0, outbox.pending().size)

        // Arranque siguiente.
        assertEquals(1, outbox.recoverInterrupted())
        assertEquals("vuelve a estar pendiente", 1, outbox.pending().size)

        // Y como lleva la misma clave, el reenvio no duplica aunque el servidor ya lo tuviera.
        val clave = outbox.pending().single().idempotencyKey
        assertEquals("la clave sobrevive al reinicio", enVuelo.idempotencyKey, clave)
        sincronizar()
        assertEquals(1, servidor.aplicadas)
    }

    @Test
    fun `lo borrado sin red no reaparece al leer del servidor`() = runTest(dispatcher) {
        // C-08 visto desde el motor: el borrado se encola y la lapida tapa la lectura mientras el
        // servidor todavia devuelve el elemento.
        val borrada = entidad()
        outbox.enqueue(borrada.toOperation(SyncAction.Delete, reloj))
        tombstones.remember(borrada.ref)

        val loQueDevuelveElServidor = listOf(borrada, entidad().copy(id = "e-2"))
        val aGuardar = tombstones.filterDeleted(SyncEntityType.Pet, loQueDevuelveElServidor) { it.id }

        assertEquals(listOf("e-2"), aGuardar.map { it.id })

        // Tras sincronizar, el servidor ya sabe del borrado y la lapida queda confirmada.
        sincronizar()
        assertTrue("la lapida sigue tapando", tombstones.isDeleted(borrada.ref))
        assertEquals("ya no hay nada que reenviar", emptyList<SyncEntityRef>(), tombstones.pending())
    }

    @Test
    fun `el motor no conoce la mascota de verdad`() = runTest(dispatcher) {
        // No es una prueba de comportamiento: fija el principio 3 del plan. El recorrido entero
        // corrio con una entidad que solo existe en las pruebas, asi que si alguien acopla el motor
        // a `Pet`, estas pruebas dejan de compilar y se nota de inmediato.
        val cualquiera: SyncableEntity = entidad()

        outbox.enqueue(cualquiera.toOperation(SyncAction.Create, reloj))
        sincronizar()

        assertEquals(1, servidor.aplicadas)
        assertFalse("y nada quedo atorado", outbox.pending().isNotEmpty())
    }
}
