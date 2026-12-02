package mx.petmate.app.ui.chat

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.repository.ChatRepository

/** Estado del chat de un seguimiento (spec 016, T-008). Los mensajes van del mas viejo al mas nuevo. */
data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val draft: String = "",
    val isLoading: Boolean = true,
    val isSending: Boolean = false,
    /** El seguimiento esta dado de alta o el backend rechazo escribir: solo lectura (T-013). */
    val isClosed: Boolean = false,
    @param:StringRes val error: Int? = null
) {
    val canSend: Boolean get() = !isClosed && !isSending && draft.isNotBlank()
}

/**
 * La moderacion del texto la aplica el backend al enviar. Sin red el mensaje no se encola: el texto se
 * queda escrito para reintentar.
 */
@HiltViewModel
class ChatViewModel @Inject constructor(private val repository: ChatRepository) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var conversationId: String? = null
    private var observation: Job? = null
    private var lastReadId: String? = null

    fun open(id: String, closed: Boolean) {
        _state.update { it.copy(isClosed = it.isClosed || closed) }
        if (conversationId == id) return refresh()
        conversationId = id
        observation?.cancel()
        observation = viewModelScope.launch {
            repository.observeMessages(id).collect { messages ->
                _state.update { it.copy(messages = messages) }
                markRead(id, messages)
            }
        }
        refresh()
    }

    fun refresh() {
        val id = conversationId ?: return
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val failed = repository.refresh(id) is AppResult.Failure
            _state.update { it.copy(isLoading = false, error = if (failed) R.string.chat_error_refresh else null) }
        }
    }

    fun onDraft(value: String) = _state.update { it.copy(draft = value.take(Message.MAX_TEXT_LENGTH), error = null) }

    fun send() {
        val id = conversationId ?: return
        val current = _state.value
        if (!current.canSend) return
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.send(id, MessageContent.Text(current.draft.trim()))) {
                // Solo se limpia si no se escribio otra cosa mientras salia.
                is AppResult.Success -> _state.update {
                    it.copy(isSending = false, draft = if (it.draft == current.draft) "" else it.draft)
                }
                is AppResult.Failure -> fail(result.error)
            }
        }
    }

    private fun fail(error: AppError) {
        val code = (error as? AppError.Server)?.code
        val message = when (code) {
            HTTP_CONFLICT -> R.string.chat_closed
            HTTP_BAD_REQUEST -> R.string.chat_error_rejected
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
