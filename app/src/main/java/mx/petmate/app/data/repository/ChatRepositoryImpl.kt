package mx.petmate.app.data.repository

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.local.entity.MessageEntity
import mx.petmate.app.data.moderation.ModeratedContent
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ChatApiService
import mx.petmate.app.data.remote.dto.MarkReadRequestDto
import mx.petmate.app.data.remote.dto.MessageDto
import mx.petmate.app.data.remote.dto.SendMessageRequestDto
import mx.petmate.app.data.remote.toDomain
import mx.petmate.app.data.sync.AttachmentPayload
import mx.petmate.app.data.sync.SyncOutbox
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.model.MessageStatus
import mx.petmate.app.domain.moderation.ModerationApproval
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejected
import mx.petmate.app.domain.moderation.ModerationRequest
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncOperation

/**
 * Chat de seguimiento offline-first (spec 016, T-005; constitucion P4).
 *
 * - **Lecturas:** salen de Room y no tocan la red. Lo nuevo entra con [refresh], que la pantalla
 *   llama al abrir la conversacion.
 * - **Un error de red no borra lo local** (C-10): [refresh] falla y deja el historial intacto. Lo
 *   que llego antes se sigue leyendo sin conexion.
 * - **Aislamiento por cuenta:** todo se lee y se guarda con el usuario de la sesion
 *   ([currentUserId]). Dos cuentas en el mismo telefono no se ven los mensajes (C-14). Sin sesion
 *   no se lee ni se guarda nada.
 * - **Paginacion hacia adelante por cursor:** se le pide al servidor lo que sigue al ultimo
 *   mensaje **confirmado** que hay en Room, mandando su `id` (no su `seq`). Ver [ChatRepository],
 *   donde esta escrito por que el contrato decia lo contrario.
 */
class ChatRepositoryImpl(
    private val api: ChatApiService,
    private val caller: AuthorizedCaller,
    private val messageDao: MessageDao,
    private val currentUserId: () -> String?,
    private val dispatchers: DispatcherProvider,
    private val moderation: ModerationGateway,
    /** La cola de la spec 005. Sin ella (pruebas) los pendientes salen en [refresh]. */
    private val syncQueue: SyncOutbox? = null,
    private val onQueued: () -> Unit = {}
) : ChatRepository {

    private val outbox = Mutex()

    // ---------------- Lecturas: solo Room ----------------

    override fun observeMessages(conversationId: String): Flow<List<Message>> {
        val owner = currentUserId() ?: return emptyFlow()
        return messageDao.observeConversation(owner, conversationId)
            .map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeMessages(conversationId: String, limit: Int): Flow<List<Message>> {
        val owner = currentUserId() ?: return emptyFlow()
        return messageDao.observeLatest(owner, conversationId, limit).map { rows -> rows.map { it.toDomain() } }
    }

    /** El unico origen del contador, tal como lo dice el servidor, separado por cuenta. */
    private val unread = MutableStateFlow(UnreadCounts(owner = null, byConversation = emptyMap()))

    override fun observeUnreadCount(): Flow<Int> = unread.map { mine(it).values.sum() }

    override fun observeUnread(conversationId: String): Flow<Int> = unread.map { mine(it)[conversationId] ?: 0 }

    private fun mine(counts: UnreadCounts) = if (counts.owner == currentUserId()) counts.byConversation else emptyMap()

    // shortcut: solo la primera pagina (50 conversaciones); paginar si una cuenta llega a tener mas.
    override suspend fun refreshUnread(): AppResult<Unit> = io { owner ->
        when (val page = caller.call { api.getConversations(it, pageSize = CONVERSATIONS_PAGE).data!! }) {
            is AppResult.Failure -> AppResult.Failure(page.error)
            is AppResult.Success -> {
                val counts = page.data.items.associate { it.id to it.toDomain().unreadCount }
                unread.value = UnreadCounts(owner, counts)
                AppResult.Success(Unit)
            }
        }
    }

    override suspend fun retry(conversationId: String, messageId: String): AppResult<Int> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        withContext(dispatchers.io) {
            messageDao.get(owner, messageId)
                ?.takeIf { it.status == MessageStatus.Failed.name }
                ?.let {
                    messageDao.upsert(it.copy(status = MessageStatus.Pending.name))
                    enqueue(owner, conversationId, messageId)
                }
        }
        return refresh(conversationId)
    }

    // ---------------- Traer del servidor ----------------

    /**
     * Pide lo que falta y lo guarda. Devuelve cuantos mensajes nuevos entraron.
     *
     * El cursor es el `id` del ultimo mensaje **confirmado**: un pendiente tiene id local y el
     * servidor responderia 404. Si no hay ninguno, se pide desde el principio.
     *
     * Se trae en ciclo mientras el servidor diga `hasMore`, porque una conversacion que estuvo
     * dias sin abrirse puede tener mas de una pagina. El tope de [MAX_PAGES] evita quedarse
     * girando si el servidor devolviera `hasMore` siempre.
     */
    override suspend fun refresh(conversationId: String): AppResult<Int> = io { owner ->
        if (syncQueue == null) {
            sendPending(owner, conversationId)
        } else {
            onQueued()
        }
        var cursor = messageDao.lastConfirmed(owner, conversationId)?.id
        var guardados = 0
        var paginas = 0

        while (paginas < MAX_PAGES) {
            val pagina = caller.call { bearer ->
                api.getMessages(bearer, conversationId, after = cursor).data
            }
            val datos = when (pagina) {
                is AppResult.Failure -> return@io AppResult.Failure(pagina.error)
                is AppResult.Success -> pagina.data ?: break
            }
            if (datos.items.isEmpty()) break

            val filas = datos.items.map { it.toEntity(owner) }
            messageDao.upsert(filas)
            guardados += filas.size
            cursor = filas.maxByOrNull { it.seq }?.id
            paginas++
            if (!datos.hasMore) break
        }
        AppResult.Success(guardados)
    }

    // ---------------- Escrituras ----------------

    /**
     * Envia el mensaje y guarda el que confirma el servidor.
     *
     * La moderacion y la cola para enviar sin conexion son de T-006, que depende de Q-04: aqui un
     * fallo de red devuelve el error y **no** se guarda nada como pendiente, para no dejar en la
     * conversacion un mensaje que nadie va a reintentar. Cuando T-006 exista, este es el punto
     * donde entra la cola.
     *
     * Solo texto: la foto va por `messages/send-photo` y es T-011.
     */
    override suspend fun send(conversationId: String, content: MessageContent): AppResult<Message> = io { owner ->
        val texto = when (content) {
            is MessageContent.Text -> content.text
            is MessageContent.Image -> return@io AppResult.Failure(AppError.Unknown())
        }
        val enviado = caller.call { bearer ->
            api.sendMessage(bearer, SendMessageRequestDto(conversationId, texto), null).data
        }
        when (enviado) {
            is AppResult.Failure -> AppResult.Failure(enviado.error)
            is AppResult.Success -> {
                val dto = enviado.data ?: return@io AppResult.Failure(AppError.Unknown())
                messageDao.upsert(dto.toEntity(owner))
                AppResult.Success(dto.toDomain())
            }
        }
    }

    override suspend fun queue(conversationId: String, text: String): AppResult<Message> = io { owner ->
        val localId = UUID.randomUUID().toString()
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        val row = MessageEntity(
            ownerId = owner,
            id = localId,
            conversationId = conversationId,
            seq = MessageEntity.PENDING_SEQ,
            kind = MessageDto.KIND_TEXT,
            isMine = true,
            text = text,
            createdAt = format.format(Date()),
            hasPhoto = false,
            status = MessageStatus.Pending.name,
            localId = localId
        )
        messageDao.upsert(row)
        enqueue(owner, conversationId, localId)
        AppResult.Success(row.toDomain())
    }

    /**
     * Envia lo pendiente, en orden. Sin red se detiene; un rechazo del servidor deja el mensaje como fallido.
     * El candado evita que dos refrescos manden el mismo mensaje.
     *
     * shortcut: el backend no usa `Idempotency-Key`; si una respuesta se pierde despues de guardar, el reenvio
     * duplica. Se arregla en el backend.
     */
    private suspend fun sendPending(owner: String, conversationId: String) = outbox.withLock {
        // `all` se detiene en el primero que obliga a cortar: asi se respeta el orden.
        messageDao.byStatus(owner, MessageStatus.Pending.name)
            .filter { it.conversationId == conversationId }
            .all { sendOne(owner, it) }
    }

    /** @return false si hay que dejar de enviar: no se pudo revisar, no hay red o el servidor fallo. */
    private suspend fun sendOne(owner: String, row: MessageEntity): Boolean {
        val moderated = ModeratedContent(moderation).publish(ModerationRequest.Text(row.text)) { ok ->
            AppResult.Success(ok.deliver(owner, row))
        }
        return when ((moderated as? AppResult.Failure)?.error.let { (it as? AppError.Unknown)?.cause }) {
            ModerationRejected.CouldNotValidate -> false
            is ModerationRejected.NotAllowed -> {
                messageDao.upsert(row.copy(status = MessageStatus.Failed.name))
                true
            }
            else -> (moderated as AppResult.Success).data
        }
    }

    /** Solo se llega aqui con el comprobante de moderacion (001/T-038). */
    private suspend fun ModerationApproval.deliver(owner: String, row: MessageEntity): Boolean {
        val sent = caller.call { bearer ->
            api.sendMessage(bearer, SendMessageRequestDto(row.conversationId, row.text), row.localId).data
        }
        val dto = (sent as? AppResult.Success)?.data
        if (dto != null) {
            messageDao.delete(owner, row.id)
            messageDao.upsert(dto.toEntity(owner))
            return true
        }
        val error = (sent as? AppResult.Failure)?.error
        val refused = error is AppError.Server && error.code < SERVER_ERROR
        if (refused) messageDao.upsert(row.copy(status = MessageStatus.Failed.name))
        return refused
    }

    /**
     * Marca como leido hasta [upToMessageId] y devuelve el contador que quedo.
     *
     * El backend exige ese id: no se marca "toda la conversacion", asi un mensaje que llego
     * mientras el usuario leia no se da por leido sin verse.
     */
    override suspend fun markAsRead(conversationId: String, upToMessageId: String): AppResult<Int> = io {
        val resumen = caller.call { bearer ->
            api.markRead(bearer, MarkReadRequestDto(conversationId, upToMessageId)).data
        }
        when (resumen) {
            is AppResult.Failure -> AppResult.Failure(resumen.error)
            is AppResult.Success -> {
                val count = resumen.data?.unreadCount?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                currentUserId()?.let { owner ->
                    unread.update { UnreadCounts(owner, mine(it) + (conversationId to count)) }
                }
                AppResult.Success(count)
            }
        }
    }

    private suspend fun enqueue(owner: String, conversationId: String, messageId: String) {
        val queue = syncQueue ?: return
        queue.enqueue(
            SyncOperation(
                target = SyncEntityRef(SyncEntityType.ChatMessage, messageId),
                action = SyncAction.Create,
                payload = AttachmentPayload.chat(owner, conversationId, messageId),
                dependsOn = null,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        onQueued()
    }

    // ---------------- Plomeria ----------------

    /** Corre en IO y exige sesion: sin ella no se toca la base ni la red. */
    private suspend fun <T> io(block: suspend (owner: String) -> AppResult<T>): AppResult<T> =
        withContext(dispatchers.io) {
            val owner = currentUserId() ?: return@withContext AppResult.Failure(AppError.Unauthorized)
            block(owner)
        }

    private companion object {
        /** Tope de paginas por refresco: con 30 por pagina son 300 mensajes de una vez. */
        const val MAX_PAGES = 10

        /** Desde aqui el fallo es del servidor y vale la pena reintentar. */
        const val SERVER_ERROR = 500

        const val CONVERSATIONS_PAGE = 50
    }
}

private data class UnreadCounts(val owner: String?, val byConversation: Map<String, Int>)

// ---------------- Transporte <-> Room ----------------

/**
 * La foto **no** se guarda: solo [MessageEntity.hasPhoto]. La URL viene firmada y expira, asi que
 * guardarla seria guardar una URL muerta (D-05).
 *
 * `createdAt` se guarda tal cual, en el texto ISO-8601 UTC del servidor: `java.time` no existe con
 * minSdk 24 sin desugaring, y un ISO-8601 UTC ordena igual como texto que como instante. El orden
 * de la conversacion lo sostiene `seq` de todas formas.
 */
internal fun MessageDto.toEntity(ownerId: String): MessageEntity = MessageEntity(
    ownerId = ownerId,
    id = id,
    conversationId = conversationId,
    seq = seq.trim().toLongOrNull() ?: MessageEntity.PENDING_SEQ,
    kind = kind,
    isMine = isMine,
    text = text,
    createdAt = createdAt,
    hasPhoto = hasPhoto || kind == MessageDto.KIND_PHOTO,
    status = MessageStatus.Sent.name,
    localId = null
)

internal fun MessageEntity.toDomain(): Message = Message(
    id = id,
    conversationId = conversationId,
    authorId = if (isMine) mx.petmate.app.data.remote.AUTHOR_ME else mx.petmate.app.data.remote.AUTHOR_OTHER,
    content = if (hasPhoto) {
        MessageContent.Image(url = "", caption = text.takeIf { it.isNotBlank() })
    } else {
        MessageContent.Text(text)
    },
    sentAt = createdAt,
    status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.Sent)
)
