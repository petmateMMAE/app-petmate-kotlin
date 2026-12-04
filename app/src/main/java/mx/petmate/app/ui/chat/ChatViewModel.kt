package mx.petmate.app.ui.chat

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.moderation.ContentGate
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejected
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.domain.usecase.SendMessageUseCase

/** Estado del chat de un seguimiento (spec 016, T-008). Los mensajes van del mas viejo al mas nuevo. */
data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val draft: String = "",
    val isLoading: Boolean = true,
    val isSending: Boolean = false,
    /** El seguimiento esta dado de alta o el backend rechazo escribir: solo lectura (T-013). */
    val isClosed: Boolean = false,
    @param:StringRes val error: Int? = null,
    /** Puede haber mensajes anteriores a los que se ven. */
    val hasOlder: Boolean = false,
    /** URL temporal de cada mensaje con foto. */
    val photos: Map<String, String> = emptyMap()
) {
    val canSend: Boolean get() = !isClosed && !isSending && draft.isNotBlank()
}

/** Chat de un seguimiento: sin red el texto queda pendiente y sale al siguiente refresco. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val repository: ChatRepository,
    private val photoRepository: PhotoRepository,
    private val moderation: ModerationGateway
) : ViewModel() {

    private val sendMessage = SendMessageUseCase(repository, moderation)
    private val askedPhotos = mutableSetOf<String>()

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var conversationId: String? = null
    private var observation: Job? = null
    private val limit = MutableStateFlow(ChatRepository.PAGE_SIZE)
    private var lastReadId: String? = null

    fun open(id: String, closed: Boolean) {
        _state.update { it.copy(isClosed = it.isClosed || closed) }
        if (conversationId == id) return refresh()
        conversationId = id
        observation?.cancel()
        limit.value = ChatRepository.PAGE_SIZE
        observation = viewModelScope.launch {
            limit.flatMapLatest { size -> repository.observeMessages(id, size).map { it to size } }
                .collect { (messages, size) ->
                    _state.update { it.copy(messages = messages, hasOlder = messages.size >= size) }
                    loadPhotos(id, messages)
                    markRead(id, messages)
                }
        }
        refresh()
    }

    /** Muestra una pagina mas hacia atras de lo que ya esta guardado. */
    fun loadOlder() {
        if (_state.value.hasOlder) limit.update { it + ChatRepository.PAGE_SIZE }
    }

    fun refresh(silent: Boolean = false) {
        val id = conversationId ?: return
        if (!silent) _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            // Las URL de foto vencen: se vuelven a pedir.
            askedPhotos.clear()
            val failed = repository.refresh(id) is AppResult.Failure
            loadPhotos(id, _state.value.messages)
            _state.update { it.copy(isLoading = false, error = if (failed && !silent) R.string.chat_error_refresh else it.error.takeIf { silent }) }
        }
    }

    fun retry(messageId: String) {
        val id = conversationId ?: return
        viewModelScope.launch {
            if (repository.retry(id, messageId) is AppResult.Failure) {
                _state.update { it.copy(error = R.string.chat_error_send) }
            }
        }
    }

    fun onDraft(value: String) = _state.update { it.copy(draft = value.take(Message.MAX_TEXT_LENGTH), error = null) }

    fun send() {
        val id = conversationId ?: return
        val current = _state.value
        if (!current.canSend) return
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            when (val result = sendMessage(id, current.draft)) {
                // Solo se limpia si no se escribio otra cosa mientras salia.
                is AppResult.Success -> _state.update {
                    it.copy(isSending = false, draft = if (it.draft == current.draft) "" else it.draft)
                }
                is AppResult.Failure -> fail(result.error)
            }
        }
    }

    /** La foto no se encola: sin red se avisa y hay que volver a elegirla. El texto escrito se conserva. */
    fun sendPhoto(jpeg: ByteArray) {
        val id = conversationId ?: return
        if (_state.value.isSending || _state.value.isClosed) return
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            when (
                val result = ContentGate.image(moderation, jpeg) { bytes, ok ->
                    photoRepository.sendChatPhoto(id, bytes, ok)
                }
            ) {
                is AppResult.Success -> _state.update { it.copy(isSending = false) }
                is AppResult.Failure -> fail(result.error)
            }
        }
    }

    private fun loadPhotos(id: String, messages: List<Message>) {
        messages.filter { it.content is MessageContent.Image && askedPhotos.add(it.id) }.forEach { message ->
            viewModelScope.launch {
                val url = (photoRepository.chatPhotoUrl(id, message.id) as? AppResult.Success)?.data
                if (url != null) _state.update { it.copy(photos = it.photos + (message.id to url)) }
            }
        }
    }

    private fun fail(error: AppError) {
        val code = (error as? AppError.Server)?.code
        val cause = (error as? AppError.Unknown)?.cause
        val message = when {
            cause is ModerationRejected.NotAllowed -> R.string.moderation_content_not_allowed
            cause == ModerationRejected.CouldNotValidate -> R.string.moderation_not_validated
            code == HTTP_CONFLICT -> R.string.chat_closed
            code == HTTP_BAD_REQUEST -> R.string.chat_error_rejected
            else -> R.string.chat_error_send
        }
        _state.update { it.copy(isSending = false, isClosed = it.isClosed || code == HTTP_CONFLICT, error = message) }
    }

    /** Marca leido hasta el ultimo mensaje ajeno visto (T-007); si falla se reintenta con el siguiente cambio. */
    private suspend fun markRead(id: String, messages: List<Message>) {
        val last = messages.lastOrNull { !it.isFrom(Message.AUTHOR_ME) } ?: return
        if (last.id == lastReadId) return
        if (repository.markAsRead(id, last.id) is AppResult.Success) lastReadId = last.id
    }

    private companion object {
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_CONFLICT = 409
    }
}
