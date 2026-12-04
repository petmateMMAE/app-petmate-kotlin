package mx.petmate.app.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.local.entity.MessageEntity
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ChatApiService
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.ConversationSummaryDto
import mx.petmate.app.data.remote.dto.MarkReadRequestDto
import mx.petmate.app.data.remote.dto.MessageDto
import mx.petmate.app.data.remote.dto.MessageListDto
import mx.petmate.app.data.remote.dto.MessagePhotoDto
import mx.petmate.app.data.remote.dto.PagedDto
import mx.petmate.app.data.remote.dto.ReopenConversationRequestDto
import mx.petmate.app.data.remote.dto.SendMessageRequestDto
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.util.testDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Chat offline-first (spec 016, T-005).
 *
 * Las pruebas verifican **comportamiento**: que sin red el historial siga ahi, que el cursor sea el
 * id del ultimo confirmado y que dos cuentas no se vean los mensajes. No comparan constantes.
 *
 * [AuthorizedCaller] se dobla con `mockk` y su `call` **ejecuta el bloque de verdad**, traduciendo
 * la excepcion a [AppError] como hace el real. Asi la prueba ejercita el codigo del repositorio
 * (que arma la peticion y guarda el resultado) sin montar sesion, `SessionStore` ni renovacion de
 * token, que son de 002 y ya tienen sus propias pruebas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatRepositoryImplTest {

    private val dispatchers = testDispatcherProvider(UnconfinedTestDispatcher())
    private val dao = InMemoryMessageDao()
    private val api = FakeChatApi()
    private var user: String? = "ana"

    private val caller: AuthorizedCaller = mockk()

    private val moderation: ModerationGateway = mockk {
        coEvery { moderateText(any()) } returns ModerationVerdict.Approved
    }

    private val repository = ChatRepositoryImpl(
        api = api,
        caller = caller,
        messageDao = dao,
        currentUserId = { user },
        dispatchers = dispatchers,
        moderation = moderation
    )

    init {
        // El caller de verdad ejecuta el bloque y traduce la excepcion; esto hace lo mismo, sin
        // sesion ni renovacion de token (eso es de 002 y ya esta probado alla).
        coEvery { caller.call<Any>(any()) } coAnswers {
            val bloque = firstArg<suspend (String) -> Any>()
            runCatching { bloque("Bearer de-prueba") }
                .fold(
                    { AppResult.Success(it) },
                    { AppResult.Failure(if (it is Rechazo) AppError.Server(it.codigo) else AppError.Network) }
                )
        }
    }

    private fun dto(id: String, seq: Long, text: String = "hola", mine: Boolean = false) = MessageDto(
        id = id,
        conversationId = "c1",
        seq = seq.toString(),
        kind = MessageDto.KIND_TEXT,
        isMine = mine,
        text = text,
        createdAt = "2026-11-27T10:00:00Z"
    )

    /**
     * Lo que ya se bajo se lee sin tocar la red, y un error de red **no borra el historial**
     * (C-10). Es la razon de ser de la tarea: la veterinaria en un sotano sin senal tiene que
     * poder leer lo que el dueno le escribio.
     */
    @Test
    fun `sin conexion el historial se sigue leyendo y no se borra`() = runTest {
        api.paginas = listOf(MessageListDto(listOf(dto("m1", 1), dto("m2", 2)), hasMore = false))
        assertEquals(AppResult.Success(2), repository.refresh("c1"))

        api.falla = IOException("sin red")
        val resultado = repository.refresh("c1")

        assertTrue("un error de red se propaga", resultado is AppResult.Failure)
        assertEquals(
            "el historial local sigue completo despues del fallo",
            listOf("m1", "m2"),
            repository.observeMessages("c1").first().map { it.id }
        )
    }

    /**
     * El cursor es el **id** del ultimo mensaje confirmado, no su `seq` ni el de un pendiente.
     * Mandar un `seq` donde el backend espera un uuid revienta el parseo del Guid; mandar el id de
     * un pendiente da 404, porque el servidor no lo conoce.
     */
    @Test
    fun `pagina hacia adelante con el id del ultimo confirmado`() = runTest {
        dao.filas += MessageEntity(
            ownerId = "ana", id = "m5", conversationId = "c1", seq = 5,
            kind = "Text", isMine = false, text = "viejo", createdAt = "2026-11-27T10:00:01Z",
            hasPhoto = false, status = "Sent", localId = null
        )
        // Un pendiente: seq 0 e id local. No debe usarse como cursor.
        dao.filas += MessageEntity(
            ownerId = "ana", id = "local-9", conversationId = "c1", seq = MessageEntity.PENDING_SEQ,
            kind = "Text", isMine = true, text = "sin enviar", createdAt = "2026-11-27T10:01:39Z",
            hasPhoto = false, status = "Pending", localId = "idem-9"
        )
        api.paginas = listOf(MessageListDto(listOf(dto("m6", 6)), hasMore = false))

        repository.refresh("c1")

        assertEquals("m5", api.cursoresPedidos.single())
    }

    /** Varias paginas: sigue pidiendo mientras `hasMore` sea cierto, avanzando el cursor. */
    @Test
    fun `sigue trayendo mientras el servidor diga que hay mas`() = runTest {
        api.paginas = listOf(
            MessageListDto(listOf(dto("m1", 1), dto("m2", 2)), hasMore = true),
            MessageListDto(listOf(dto("m3", 3)), hasMore = false)
        )

        assertEquals(AppResult.Success(3), repository.refresh("c1"))
        assertEquals(listOf(null, "m2"), api.cursoresPedidos)
        assertEquals(
            listOf("m1", "m2", "m3"),
            repository.observeMessages("c1").first().map { it.id }
        )
    }

    /**
     * Dos cuentas en el mismo telefono no se ven los mensajes (C-14). No es negociable: la
     * consulta filtra por `ownerId` y al cambiar de sesion la otra cuenta no hereda nada.
     */
    @Test
    fun `el historial paginado entrega solo los mas recientes, en orden`() = runTest {
        api.paginas = listOf(MessageListDto((1..5).map { dto("m$it", it.toLong()) }, hasMore = false))
        repository.refresh("c1")

        val latest = repository.observeMessages("c1", 2).first()

        assertEquals(listOf("m4", "m5"), latest.map { it.id })
    }

    @Test
    fun `dos cuentas en el mismo telefono no se ven los mensajes`() = runTest {
        api.paginas = listOf(MessageListDto(listOf(dto("m1", 1, text = "secreto de ana")), hasMore = false))
        repository.refresh("c1")
        assertEquals(1, repository.observeMessages("c1").first().size)

        user = "beto"
        // El flujo SI emite para beto, pero vacio: la consulta filtra por ownerId y el no tiene filas.
        // Lo que importa no es que el flujo calle, sino que no aparezca ni un mensaje de ana. Esperar null
        // aqui era una suposicion sobre como lo expresa Room, no sobre el aislamiento.
        val deBeto = repository.observeMessages("c1").firstOrNull().orEmpty()
        assertTrue(
            "beto no puede ver ningun mensaje de ana: $deBeto",
            deBeto.isEmpty()
        )
    }

    /** Sin sesion no se lee ni se escribe nada: ni la base ni la red se tocan. */
    @Test
    fun `sin sesion no se toca la base ni la red`() = runTest {
        user = null

        assertEquals(AppResult.Failure(AppError.Unauthorized), repository.refresh("c1"))
        assertEquals(
            AppResult.Failure(AppError.Unauthorized),
            repository.send("c1", MessageContent.Text("hola"))
        )
        // Sin sesion el flujo no emite **nada**, en lugar de emitir una lista vacia: no hay cuenta
        // por la que filtrar, asi que no hay nada que observar. Por eso `firstOrNull` y no `first`,
        // que sobre un flujo vacio lanza NoSuchElementException.
        assertNull(repository.observeMessages("c1").firstOrNull())
        assertTrue("la red no se llamo", api.cursoresPedidos.isEmpty())
    }

    /**
     * Los pendientes se muestran **al final**, no al principio. Su `seq` es 0, que es menor que
     * cualquier secuencia real: ordenar por `seq` a secas los pondria arriba de todo, como si
     * fueran los mas viejos de la conversacion.
     */
    @Test
    fun `un mensaje pendiente se muestra al final y no al principio`() = runTest {
        dao.filas += MessageEntity(
            ownerId = "ana", id = "local-1", conversationId = "c1", seq = MessageEntity.PENDING_SEQ,
            kind = "Text", isMine = true, text = "sin enviar", createdAt = "2026-11-27T10:08:20Z",
            hasPhoto = false, status = "Pending", localId = "idem-1"
        )
        api.paginas = listOf(MessageListDto(listOf(dto("m1", 1), dto("m2", 2)), hasMore = false))
        repository.refresh("c1")

        assertEquals(
            listOf("m1", "m2", "local-1"),
            repository.observeMessages("c1").first().map { it.id }
        )
    }

    /** Al enviar, el mensaje que confirma el servidor queda guardado y visible. */
    @Test
    fun `al enviar se guarda el mensaje que confirma el servidor`() = runTest {
        api.enviado = dto("m7", 7, text = "ya voy", mine = true)

        val resultado = repository.send("c1", MessageContent.Text("ya voy"))

        assertTrue(resultado is AppResult.Success)
        assertEquals("ya voy", ((resultado as AppResult.Success).data.content as MessageContent.Text).text)
        assertEquals(listOf("m7"), repository.observeMessages("c1").first().map { it.id })
    }

    /**
     * `mark-read` manda el `upToMessageId` que se le pide y devuelve el contador del servidor.
     * No se marca "toda la conversacion": un mensaje que llego mientras el usuario leia no se da
     * por leido sin verse.
     */
    @Test
    fun `marcar como leido manda el mensaje hasta el que se leyo`() = runTest {
        api.resumen = ConversationSummaryDto(
            id = "c1",
            followupId = "f1",
            isClosed = false,
            unreadCount = "0",
            updatedAt = "2026-11-27T10:00:00Z"
        )

        assertEquals(AppResult.Success(0), repository.markAsRead("c1", "m9"))
        assertEquals(MarkReadRequestDto("c1", "m9"), api.ultimoLeido)
    }

    private fun resumenDe(id: String, sinLeer: Int) = ConversationSummaryDto(
        id = id,
        followupId = "f-$id",
        unreadCount = sinLeer.toString(),
        updatedAt = "2026-11-27T10:00:00Z"
    )

    /** Spec 016, T-006: sin red el texto queda pendiente en el telefono y sale una sola vez al volver la red. */
    @Test
    fun `un mensaje sin red queda pendiente y al refrescar con red sale una sola vez`() = runTest {
        val local = (repository.queue("c1", "hola vet") as AppResult.Success).data
        assertEquals(1, dao.byStatus("ana", "Pending").size)

        api.enviado = dto("m1", 1, text = "hola vet", mine = true)
        repository.refresh("c1")
        repository.refresh("c1")

        assertEquals("sale una sola vez", 1, api.enviados.size)
        assertEquals("hola vet", api.enviados.single().text)
        assertTrue("ya no hay pendientes", dao.byStatus("ana", "Pending").isEmpty())
        assertTrue(
            "el confirmado reemplaza al local",
            dao.filas.none { it.id == local.id } && dao.filas.any { it.id == "m1" }
        )
    }

    @Test
    fun `sin red el pendiente se queda y no se pierde`() = runTest {
        repository.queue("c1", "uno")
        api.falla = IOException("sin red")

        repository.refresh("c1")

        assertEquals(1, dao.byStatus("ana", "Pending").size)
        assertTrue(api.enviados.isEmpty())
    }

    /** Un 4xx deja el mensaje como "No enviado"; Reintentar lo devuelve a la cola y sale. */
    @Test
    fun `un mensaje rechazado queda fallido y reintentar lo vuelve a mandar`() = runTest {
        val local = (repository.queue("c1", "malo") as AppResult.Success).data
        api.rechazoEnvio = Rechazo(400)

        repository.refresh("c1")

        assertEquals("Failed", dao.get("ana", local.id)!!.status)
        assertTrue(dao.byStatus("ana", "Pending").isEmpty())

        api.rechazoEnvio = null
        api.enviado = dto("m7", 7, text = "malo", mine = true)
        repository.retry("c1", local.id)

        assertEquals(listOf("malo"), api.enviados.map { it.text })
        assertTrue(dao.byStatus("ana", "Failed").isEmpty())
    }

    @Test
    fun `al refrescar cada pendiente se modera antes de salir`() = runTest {
        repository.queue("c1", "prohibido")
        repository.queue("c1", "permitido")
        repository.queue("c1", "sin revisar")
        repository.queue("c1", "detras")
        coEvery { moderation.moderateText("prohibido") } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        coEvery { moderation.moderateText("sin revisar") } returns ModerationVerdict.NotValidated
        api.enviado = dto("m1", 1, text = "permitido", mine = true)

        repository.refresh("c1")

        assertEquals(listOf("permitido"), api.enviados.map { it.text })
        assertEquals(listOf("prohibido"), dao.byStatus("ana", "Failed").map { it.text })
        assertEquals(setOf("sin revisar", "detras"), dao.byStatus("ana", "Pending").map { it.text }.toSet())
        coVerify(exactly = 0) { moderation.moderateText("detras") }
    }

    @Test
    fun `un error del servidor 5xx detiene el envio y el mensaje sigue pendiente`() = runTest {
        repository.queue("c1", "uno")
        api.rechazoEnvio = Rechazo(503)

        repository.refresh("c1")

        assertEquals(1, dao.byStatus("ana", "Pending").size)
        assertTrue(dao.byStatus("ana", "Failed").isEmpty())
    }

    /** Spec 016: el contador de no leidos viene del servidor y no se hereda al cambiar de cuenta. */
    @Test
    fun `el contador suma los no leidos y no lo hereda otra cuenta`() = runTest {
        api.conversaciones = listOf(resumenDe("c1", 2), resumenDe("c2", 3))

        repository.refreshUnread()

        assertEquals(5, repository.observeUnreadCount().first())
        assertEquals(2, repository.observeUnread("c1").first())

        user = "beto"
        assertEquals("otra cuenta no hereda el contador", 0, repository.observeUnreadCount().first())

        user = "ana"
        assertEquals(5, repository.observeUnreadCount().first())
    }

    @Test
    fun `al abrir el chat y marcar leido el contador de esa conversacion baja a cero`() = runTest {
        api.conversaciones = listOf(resumenDe("c1", 4))
        repository.refreshUnread()
        assertEquals(4, repository.observeUnread("c1").first())

        api.resumen = resumenDe("c1", 0)
        repository.markAsRead("c1", "m9")

        assertEquals(0, repository.observeUnread("c1").first())
        assertEquals(0, repository.observeUnreadCount().first())
    }

    /** Una foto no se envia por `messages/send`: eso es T-011 y va por otro endpoint. */
    @Test
    fun `enviar una foto por el endpoint de texto no se intenta`() = runTest {
        val resultado = repository.send("c1", MessageContent.Image(url = "x"))

        assertTrue(resultado is AppResult.Failure)
        assertNull("no se llamo al endpoint de texto", api.ultimoEnviado)
    }
}

/** Un rechazo del servidor con su codigo; el doble del `caller` lo traduce a [AppError.Server]. */
private class Rechazo(val codigo: Int) : RuntimeException("rechazo $codigo")

/** [ChatApiService] falso: guarda lo que se le pidio y devuelve lo que la prueba programe. */
private class FakeChatApi : ChatApiService {
    var paginas: List<MessageListDto> = emptyList()
    var falla: Throwable? = null
    var enviado: MessageDto? = null
    var resumen: ConversationSummaryDto? = null
    var rechazoEnvio: Rechazo? = null
    var conversaciones: List<ConversationSummaryDto> = emptyList()
    val enviados = mutableListOf<SendMessageRequestDto>()

    val cursoresPedidos = mutableListOf<String?>()
    var ultimoEnviado: SendMessageRequestDto? = null
    var ultimoLeido: MarkReadRequestDto? = null
    private var pagina = 0

    override suspend fun getMessages(
        bearer: String,
        conversationId: String,
        after: String?,
        pageSize: Int
    ): ApiResponse<MessageListDto> {
        falla?.let { throw it }
        cursoresPedidos += after
        val datos = paginas.getOrNull(pagina) ?: MessageListDto()
        pagina++
        return ApiResponse(200, "ok", datos)
    }

    override suspend fun sendMessage(
        bearer: String,
        body: SendMessageRequestDto,
        key: String?
    ): ApiResponse<MessageDto> {
        falla?.let { throw it }
        rechazoEnvio?.let { throw it }
        ultimoEnviado = body
        enviados += body
        return ApiResponse(200, "ok", enviado)
    }

    override suspend fun markRead(bearer: String, body: MarkReadRequestDto): ApiResponse<ConversationSummaryDto> {
        falla?.let { throw it }
        ultimoLeido = body
        return ApiResponse(200, "ok", resumen)
    }

    override suspend fun getPhotoUrl(
        bearer: String,
        conversationId: String,
        messageId: String
    ): ApiResponse<MessagePhotoDto> = throw UnsupportedOperationException("T-011")

    override suspend fun getConversations(
        bearer: String,
        page: Int,
        pageSize: Int
    ): ApiResponse<PagedDto<ConversationSummaryDto>> {
        falla?.let { throw it }
        return ApiResponse(200, "ok", PagedDto(items = conversaciones))
    }

    override suspend fun reopen(bearer: String, body: ReopenConversationRequestDto): ApiResponse<Unit> =
        ApiResponse(200, "ok", Unit)
}

/**
 * [MessageDao] en memoria. Replica el **orden real de la consulta**
 * (`ORDER BY seq = 0, seq ASC, createdAt ASC`) y el filtro por `ownerId`: si solo devolviera
 * las filas tal cual, la prueba del orden de los pendientes no probaria nada.
 */
private class InMemoryMessageDao : MessageDao {

    override fun observeLatest(ownerId: String, conversationId: String, limit: Int) =
        observeConversation(ownerId, conversationId).map { it.takeLast(limit) }

    val filas = mutableListOf<MessageEntity>()
    private val cambios = MutableStateFlow(0)

    private fun ordenadas(ownerId: String, conversationId: String) = filas
        .filter { it.ownerId == ownerId && it.conversationId == conversationId }
        .sortedWith(
            compareBy({ if (it.seq == MessageEntity.PENDING_SEQ) 1 else 0 }, { it.seq }, { it.createdAt })
        )

    override fun observeConversation(ownerId: String, conversationId: String): Flow<List<MessageEntity>> =
        cambios.map { ordenadas(ownerId, conversationId) }

    override suspend fun getConversation(ownerId: String, conversationId: String) = ordenadas(ownerId, conversationId)

    override suspend fun lastConfirmed(ownerId: String, conversationId: String): MessageEntity? = filas
        .filter { it.ownerId == ownerId && it.conversationId == conversationId && it.seq > 0 }
        .maxByOrNull { it.seq }

    override suspend fun get(ownerId: String, id: String): MessageEntity? =
        filas.firstOrNull { it.ownerId == ownerId && it.id == id }

    override suspend fun byStatus(ownerId: String, status: String): List<MessageEntity> = filas
        .filter { it.ownerId == ownerId && it.status == status }
        .sortedBy { it.createdAt }

    override fun observeUnread(ownerId: String, conversationId: String, upToSeq: Long): Flow<Int> = cambios.map {
        filas.count {
            it.ownerId == ownerId && it.conversationId == conversationId && !it.isMine && it.seq > upToSeq
        }
    }

    override suspend fun upsert(messages: List<MessageEntity>) = messages.forEach { upsert(it) }

    override suspend fun upsert(message: MessageEntity) {
        filas.removeAll { it.ownerId == message.ownerId && it.id == message.id }
        filas += message
        cambios.value++
    }

    override suspend fun delete(ownerId: String, id: String) {
        filas.removeAll { it.ownerId == ownerId && it.id == id }
        cambios.value++
    }

    override suspend fun deleteOthers(ownerId: String) {
        filas.removeAll { it.ownerId != ownerId }
        cambios.value++
    }

    override suspend fun deleteAll() {
        filas.clear()
        cambios.value++
    }
}
