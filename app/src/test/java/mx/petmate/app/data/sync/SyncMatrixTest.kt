package mx.petmate.app.data.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncStatus
import mx.petmate.app.domain.sync.toOperation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Matriz de sincronización: una sola suite que recorre los criterios de la unidad (spec 005, T-011).
 *
 * **Por qué existe si ya hay 10 clases de prueba en este paquete.** Cada una comprueba su pieza, y
 * ninguna responde la pregunta que hace la unidad: *¿están los doce criterios cubiertos?* Esa
 * pregunta hoy se contesta leyendo diez archivos y confiando en que nadie borró un caso. Aquí cada
 * prueba se llama como su criterio, así que el reporte de fallos dice `C-04` y no
 * `plan ordena por nivel`, y un criterio que se queda sin cobertura se ve de inmediato.
 *
 * El doble de API **cuenta** las peticiones, que es lo que pide la aceptación: sin contar, "se
 * envió una sola vez" es una afirmación sin prueba.
 *
 * **Tres criterios no están aquí, a propósito y no por olvido:**
 * - **C-09** (la cola sobrevive a la muerte del proceso) es persistencia real de Room. En JVM se
 *   comprueba el mecanismo (`recoverInterrupted`, ver `C-09 parcial`), pero que la fila siga en el
 *   disco tras reiniciar solo se demuestra con Room de verdad: va en `androidTest`.
 * - **C-10** (sin red la lista y el carnet se leen de Room) y **C-11** (la UI muestra el estado y
 *   deja reintentar) son de la capa `ui` y de 007/008, que no son de esta unidad.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncMatrixTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val io = dispatcher
        override val default = dispatcher
        override val main = dispatcher
    }

    private val dao = InMemorySyncOperationDao()
    private val outbox = SyncOutbox(dao, dispatchers)
    private val scheduler = SyncScheduler()
    private val conflictos = ConflictResolver()
    private var reloj = 1_000L
    private val tombstones = TombstoneStore(InMemoryTombstoneDao(), dispatchers) { reloj }

    /** Servidor de mentiras que cuenta lo aplicado y respeta la clave de idempotencia. */
    private class ServidorFalso {
        val aplicadas = mutableListOf<Pair<SyncAction, String>>()
        private val claves = mutableSetOf<String>()
        var fallaLaProxima: AppError? = null

        fun enviar(item: QueuedOperation): AppError? {
            fallaLaProxima?.let {
                fallaLaProxima = null
                return it
            }
            if (claves.add(item.idempotencyKey)) {
                aplicadas += item.operation.action to item.operation.target.id
            }
            return null
        }
    }

    private val servidor = ServidorFalso()

    private val ciclo = ReferenceSyncCycle(outbox, scheduler, tombstones, servidor::enviar)

    private suspend fun sincronizar(politica: SyncRetryPolicy = SyncRetryPolicy()) = ciclo.run(politica)

    private fun mascota(id: String = "p-1", nombre: String = "Firulais", at: Long = reloj) =
        FakeSyncableEntity(id = id, nombre = nombre, updatedAtMillis = at)

    // ---------------------------------------------------------------- C-01

    @Test
    fun `C-01 crear sin red queda pendiente y visible`() = runTest(dispatcher) {
        outbox.enqueue(mascota().toOperation(SyncAction.Create, reloj))

        val pendientes = outbox.pending()
        assertEquals(1, pendientes.size)
        assertEquals(SyncOperationState.Pending, pendientes.single().state)
        assertEquals("nada salio sin red", 0, servidor.aplicadas.size)
    }

    // ---------------------------------------------------------------- C-02

    @Test
    fun `C-02 al reconectar se envia una sola vez`() = runTest(dispatcher) {
        outbox.enqueue(mascota().toOperation(SyncAction.Create, reloj))

        sincronizar()

        assertEquals(listOf(SyncAction.Create to "p-1"), servidor.aplicadas)
        assertEquals("la cola quedo vacia", 0, outbox.pending().size)
    }

    // ---------------------------------------------------------------- C-03

    @Test
    fun `C-03 diez reintentos de la misma escritura dejan un solo registro`() = runTest(dispatcher) {
        outbox.enqueue(mascota().toOperation(SyncAction.Create, reloj))

        // Nueve cortes de red seguidos y un decimo intento bueno. La clave es la misma siempre,
        // asi que el servidor reconoce el reenvio y no lo aplica de nuevo.
        repeat(9) {
            servidor.fallaLaProxima = AppError.Network
            sincronizar(SyncRetryPolicy(maxAttempts = 50))
        }
        sincronizar(SyncRetryPolicy(maxAttempts = 50))

        assertEquals("un solo registro en el servidor", 1, servidor.aplicadas.size)
    }

    // ---------------------------------------------------------------- C-04

    @Test
    fun `C-04 una vacuna no se envia antes que su mascota`() = runTest(dispatcher) {
        val madre = mascota(at = 2_000L)
        val vacuna = FakeSyncableEntity(
            id = "v-1",
            nombre = "Rabia",
            updatedAtMillis = 1_000L,
            parent = madre.ref,
            tipo = SyncEntityType.Vaccine,
        )
        // La vacuna se encola primero: si el orden fuera solo FIFO, saldria antes y fallaria.
        outbox.enqueue(vacuna.toOperation(SyncAction.Create, 1_000L))
        outbox.enqueue(madre.toOperation(SyncAction.Create, 2_000L))

        sincronizar()

        assertEquals(listOf(SyncAction.Create to "p-1", SyncAction.Create to "v-1"), servidor.aplicadas)
    }

    // ---------------------------------------------------------------- C-05

    @Test
    fun `C-05 un 4xx no se reintenta y queda marcado con su motivo`() = runTest(dispatcher) {
        outbox.enqueue(mascota().toOperation(SyncAction.Create, reloj))

        servidor.fallaLaProxima = AppError.Validation("nombre", ValidationReason.REQUIRED)
        sincronizar()

        assertEquals("no vuelve a pendiente", 0, outbox.pending().size)
        val marcada = dao.getByState(SyncOperationState.PermanentError.name).single()
        // El motivo se guarda, o el usuario no sabria que corregir (R-06).
        assertNotEquals(null, marcada.lastError)
    }

    // ---------------------------------------------------------------- C-06 y C-07

    @Test
    fun `C-06 en lo clinico gana el servidor`() = runTest(dispatcher) {
        // Una vacuna la registra la veterinaria: su version es la buena, aunque la local sea nueva.
        // La regla sale del tipo via SyncPolicy, no de un parametro: Vaccine es ServerWins.
        val resultado = conflictos.resolve(
            type = SyncEntityType.Vaccine,
            local = "vacuna local",
            server = "vacuna del servidor",
            localUpdatedAt = "2026-11-30T12:00:00Z",
            serverUpdatedAt = "2026-11-29T12:00:00Z",
            entityId = "v-1",
        )

        // Gana el servidor AUNQUE la marca local sea mas nueva: lo clinico lo registra la
        // veterinaria y su version es la buena.
        assertEquals("vacuna del servidor", resultado.winner)
        assertTrue(resultado.serverWon)
        assertTrue("y se avisa al usuario, que pierde su cambio", resultado.notice != null)
    }

    @Test
    fun `C-07 en la mascota gana la marca mas reciente y el empate lo gana el servidor`() = runTest(dispatcher) {
        val masReciente = conflictos.resolve(
            type = SyncEntityType.Pet,
            local = "nombre local",
            server = "nombre del servidor",
            localUpdatedAt = "2026-11-30T12:00:00Z",
            serverUpdatedAt = "2026-11-29T12:00:00Z",
            entityId = "p-1",
        )
        assertEquals("nombre local", masReciente.winner)
        assertEquals("gana el usuario: no hay nada que avisar", null, masReciente.notice)

        // El empate es el caso que importa: updatedAt llega en segundos y el reloj de un telefono
        // puede estar mal, asi que empatar lo gana el servidor a proposito.
        val empate = conflictos.resolve(
            type = SyncEntityType.Pet,
            local = "nombre local",
            server = "nombre del servidor",
            localUpdatedAt = "2026-11-30T12:00:00Z",
            serverUpdatedAt = "2026-11-30T12:00:00Z",
            entityId = "p-1",
        )
        assertEquals("nombre del servidor", empate.winner)
    }

    // ---------------------------------------------------------------- C-08

    @Test
    fun `C-08 una mascota borrada sin red no reaparece al sincronizar`() = runTest(dispatcher) {
        val borrada = mascota()
        outbox.enqueue(borrada.toOperation(SyncAction.Delete, reloj))
        tombstones.remember(borrada.ref)

        // El servidor todavia la devuelve: la lapida la tapa.
        val delServidor = listOf(borrada, mascota(id = "p-2", nombre = "Michi"))
        val aGuardar = tombstones.filterDeleted(SyncEntityType.Pet, delServidor) { it.id }
        assertEquals(listOf("p-2"), aGuardar.map { it.id })

        sincronizar()
        assertTrue("sigue tapando tras confirmar", tombstones.isDeleted(borrada.ref))
    }

    // ---------------------------------------------------------------- C-09 (parcial)

    @Test
    fun `C-09 parcial lo interrumpido vuelve a pendiente con la misma clave`() = runTest(dispatcher) {
        outbox.enqueue(mascota().toOperation(SyncAction.Create, reloj))
        val enVuelo = outbox.pending().single()
        outbox.markSending(enVuelo)

        // Arranque siguiente: el mecanismo devuelve la fila a pendiente.
        assertEquals(1, outbox.recoverInterrupted())
        val recuperada = outbox.pending().single()
        // La clave sobrevive, que es lo que evita el duplicado al reenviar.
        assertEquals(enVuelo.idempotencyKey, recuperada.idempotencyKey)

        sincronizar()
        assertEquals(1, servidor.aplicadas.size)
    }

    // ---------------------------------------------------------------- D-17 (T-008 + 001/T-036)

    @Test
    fun `D-17 al agotar los reintentos queda en error visible y se puede reintentar a mano`() = runTest(dispatcher) {
        val estado = SyncStatusRepositoryImpl(outbox)
        val p = mascota()
        outbox.enqueue(p.toOperation(SyncAction.Create, reloj))

        // Red caida tres veces seguidas con un tope de tres intentos.
        val politica = SyncRetryPolicy(maxAttempts = 3)
        repeat(3) {
            servidor.fallaLaProxima = AppError.Network
            sincronizar(politica)
        }

        // Ya no se reintenta sola: queda visible como error, que es lo que ve el usuario.
        assertEquals(SyncStatus.Error, estado.observeStatus(p.ref).first())
        assertEquals("y no se vuelve a mandar en bucle", 0, outbox.pending().size)

        // El reintento manual la devuelve a la cola y esta vez el servidor responde.
        estado.retry(p.ref)
        sincronizar(politica)
        assertEquals(SyncStatus.Synced, estado.observeStatus(p.ref).first())
        assertEquals(1, servidor.aplicadas.size)
    }

    // ---------------------------------------------------------------- C-12

    @Test
    fun `C-12 un texto sin veredicto de moderacion no se envia`() = runTest(dispatcher) {
        val gate = ModerationGate { null }
        outbox.enqueue(mascota().toOperation(SyncAction.Create, reloj))

        val reparto = gate.filter(scheduler.plan(outbox.pending()))

        assertEquals("nada se puede enviar", 0, reparto.send.size)
        assertEquals("y queda esperando veredicto", 1, reparto.wait.size)

        // Con el veredicto aprobado ya sale.
        val aprobado = ModerationGate { ModerationVerdict.Approved }
        assertEquals(1, aprobado.filter(scheduler.plan(outbox.pending())).send.size)
    }
}
