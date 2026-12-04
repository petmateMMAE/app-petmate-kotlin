package mx.petmate.app.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle

@HiltViewModel
class UnreadViewModel @Inject constructor(private val repository: ChatRepository) : ViewModel() {

    fun total() = repository.observeUnreadCount()

    fun of(conversationId: String) = repository.observeUnread(conversationId)

    fun refresh() {
        viewModelScope.launch { repository.refreshUnread() }
    }
}

/** Boton que abre el chat, con el numero de mensajes sin leer (spec 016, T-007 y T-012). */
@Composable
fun OpenChatButton(
    conversationId: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UnreadViewModel = hiltViewModel()
) {
    val flow = remember(conversationId) { viewModel.of(conversationId) }
    val count by flow.collectAsStateWithLifecycle(0)
    LifecycleResumeEffect(conversationId) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val label = if (count > 0) stringResource(R.string.chat_open_unread, count) else stringResource(R.string.chat_open)
    PetMateButton(label, onClick, style = PetMateButtonStyle.Outline, modifier = modifier)
}

/** Total sin leer de la cuenta; 0 mientras no se sepa. */
@Composable
fun unreadTotal(viewModel: UnreadViewModel = hiltViewModel()): Int {
    val flow = remember { viewModel.total() }
    val count by flow.collectAsStateWithLifecycle(0)
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    return count
}
