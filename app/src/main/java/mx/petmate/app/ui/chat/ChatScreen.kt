package mx.petmate.app.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.ui.components.PetMateBackBar
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.components.PhotoPicker
import mx.petmate.app.ui.theme.petMateColors

/** Chat de un seguimiento (spec 016, T-008, T-012 y T-013). */
@Composable
fun ChatScreen(
    conversationId: String,
    isClosed: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = hiltViewModel(key = "chat-$conversationId")
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(conversationId, isClosed) { viewModel.open(conversationId, isClosed) }
    BackHandler(onBack = onClose)

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        PetMateBackBar(onBackClick = onClose)
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.chat_title), style = MaterialTheme.typography.headlineSmall)
            ChatDisclaimer()
        }
        if (state.isLoading) CircularProgressIndicator(Modifier.padding(horizontal = 20.dp))
        // reverseLayout: el mas reciente queda abajo y la posicion se conserva al entrar mensajes.
        LazyColumn(
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(state.messages.asReversed(), key = { it.id }) {
                MessageBubble(it, photoUrl = state.photos[it.id], onRetry = { viewModel.retry(it.id) })
            }
            // En orden invertido el final de la lista es lo mas viejo: al llegar ahi se pide otra pagina.
            if (state.hasOlder) {
                item(key = "older") { LaunchedEffect(state.messages.size) { viewModel.loadOlder() } }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            if (!state.isLoading && state.messages.isEmpty()) {
                Text(stringResource(R.string.chat_empty), color = colors.ink2)
            }
            state.error?.let { Text(stringResource(it), color = colors.alert) }
            if (state.isClosed) {
                Text(stringResource(R.string.chat_closed), color = colors.ink2)
            } else {
                PhotoPicker(PhotoRepository.CHAT_MAX_BYTES, viewModel::sendPhoto, enabled = !state.isSending)
                PetMateTextField(
                    value = state.draft,
                    onValueChange = viewModel::onDraft,
                    label = stringResource(R.string.chat_message_label)
                )
                PetMateButton(
                    stringResource(R.string.chat_send),
                    viewModel::send,
                    enabled = state.canSend,
                    loading = state.isSending,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            PetMateButton(
                stringResource(R.string.chat_refresh),
                viewModel::refresh,
                style = PetMateButtonStyle.Outline,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Advertencia siempre presente: se contrae al tocarla, pero no se puede descartar (spec 016, D-07). */
@Composable
private fun ChatDisclaimer() {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val colors = MaterialTheme.petMateColors
    Text(
        stringResource(if (expanded) R.string.chat_disclaimer else R.string.chat_disclaimer_short),
        style = MaterialTheme.typography.bodySmall,
        color = colors.sunInk,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(colors.sunSoft, RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(12.dp)
    )
}
