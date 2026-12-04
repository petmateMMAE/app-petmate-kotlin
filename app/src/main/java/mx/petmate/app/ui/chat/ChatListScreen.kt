package mx.petmate.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ChatApiService
import mx.petmate.app.data.remote.dto.ConversationSummaryDto
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.theme.petMateColors

data class ChatListState(
    val loading: Boolean = true,
    val items: List<ConversationSummaryDto> = emptyList(),
    val failed: Boolean = false,
    /** Mascota de cada seguimiento (followupId -> nombre). */
    val pets: Map<String, String> = emptyMap()
)

/** Lista de chats de seguimiento de la cuenta (maqueta `chats`). */
@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val api: ChatApiService,
    private val caller: AuthorizedCaller
) : ViewModel() {
    private val _state = MutableStateFlow(ChatListState())
    val state = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            when (val r = caller.call { api.getConversations(it).data }) {
                is AppResult.Success -> _state.update { ChatListState(false, r.data?.items.orEmpty(), pets = it.pets) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, failed = true) }
            }
        }
    }
}

@Composable
fun ChatListScreen(onBackClick: () -> Unit, onOpen: (String, String?) -> Unit, viewModel: ChatListViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(Unit) { viewModel.load() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        PetTopBar(title = "Chats", subtitle = "Seguimiento con los dueños", onBackClick = onBackClick)
        if (!state.loading && state.items.isEmpty()) {
            Text(
                if (state.failed) "No se pudieron cargar los chats." else "Aún no tienes chats. Aparecen cuando abres un seguimiento.",
                color = colors.ink2,
                modifier = Modifier.padding(20.dp)
            )
        }
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.items, key = { it.id }) { c ->
                val unread = c.unreadCount.toLongOrNull() ?: 0L
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                        .clickable { onOpen(c.id, ChatPetNames.get(c.id)) }
                        .padding(14.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ChatPetNames.get(c.id) ?: "Chat de seguimiento", fontWeight = FontWeight.Bold)
                        Text(
                            c.lastMessage?.let { if (it.hasPhoto) "Foto" else it.text } ?: "Sin mensajes",
                            color = colors.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Normal
                        )
                        if (c.isClosed) Text("Cerrado", color = colors.ink3, style = MaterialTheme.typography.labelSmall)
                    }
                    if (unread > 0) {
                        Text(
                            "$unread",
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
