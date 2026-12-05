package mx.petmate.app.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.Alignment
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

private const val POLL_MILLIS = 5_000L

/** Chat de un seguimiento (spec 016, T-008, T-012 y T-013). */
@Composable
fun ChatScreen(
    conversationId: String,
    isClosed: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    petName: String? = null,
    viewModel: ChatViewModel = hiltViewModel(key = "chat-$conversationId")
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val petName = petName ?: ChatPetNames.get(conversationId)
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(conversationId, isClosed) { viewModel.open(conversationId, isClosed) }
    // Mientras el chat esta a la vista se pide lo nuevo cada pocos segundos: sin esto un mensaje solo llegaba al reabrirlo.
    LaunchedEffect(conversationId) {
        while (true) {
            kotlinx.coroutines.delay(POLL_MILLIS)
            viewModel.refresh(silent = true)
        }
    }
    BackHandler(onBack = onClose)

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        // Encabezado como la maqueta: atras, nombre de la mascota y subtitulo.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            mx.petmate.app.ui.components.PetMateIconButton(R.drawable.ic_pm_back, stringResource(R.string.action_back), onClose)
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    petName ?: stringResource(R.string.chat_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                )
                Text(stringResource(R.string.chat_title), color = colors.ink2, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp)) { ChatDisclaimer() }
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (!state.isLoading && state.messages.isEmpty()) {
                Text(stringResource(R.string.chat_empty), color = colors.ink2)
            }
            state.error?.let { Text(stringResource(it), color = colors.alert) }
            if (state.isClosed) {
                Text(stringResource(R.string.chat_closed), color = colors.ink2)
            } else {
                // Respuestas rapidas de la maqueta.
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Ya comió bien", "Sigue igual", "Se ve mejor", "Más tarde le aviso")) { q ->
                        Text(
                            q,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
                                .clickable(enabled = !state.isSending) { viewModel.onDraft(q); viewModel.send() }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                PhotoPicker(PhotoRepository.CHAT_MAX_BYTES, viewModel::sendPhoto, enabled = !state.isSending)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.draft,
                        onValueChange = viewModel::onDraft,
                        placeholder = { Text("Escribe un mensaje…") },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = viewModel::send,
                        enabled = state.canSend,
                        modifier = Modifier.size(48.dp).background(
                            if (state.canSend) MaterialTheme.colorScheme.primary else colors.line,
                            CircleShape
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.chat_send), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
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
