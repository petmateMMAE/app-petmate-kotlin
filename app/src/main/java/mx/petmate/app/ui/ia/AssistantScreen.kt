package mx.petmate.app.ui.ia

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.pets.PetScaffoldColumn
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.theme.petMateColors

/** "Preguntar sobre mi mascota". */
@Composable
fun AssistantScreen(
    petId: String,
    petName: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(petId) { viewModel.loadConsent() }

    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = {
            PetTopBar(
                title = stringResource(R.string.assistant_title),
                subtitle = petName.ifBlank { null },
                onBackClick = onBackClick
            )
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(18.dp)
        ) {
            state.exchanges.forEach { ExchangeCard(it) }
            state.pending?.let {
                Text(it, fontWeight = FontWeight.Bold)
                CircularProgressIndicator()
            }
            state.problem?.let { Text(stringResource(it), color = colors.alert) }
            when (state.accepted) {
                null -> if (state.isLoading) {
                    CircularProgressIndicator()
                } else {
                    PetMateButton(
                        stringResource(R.string.assistant_retry),
                        viewModel::loadConsent,
                        style = PetMateButtonStyle.Outline,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                false -> {
                    Text(stringResource(R.string.assistant_needs_consent), color = colors.ink2)
                    AssistantConsentContent(state.isLoading, onAccept = { viewModel.changeConsent(true) })
                }
                true -> {
                    PetMateTextField(
                        value = state.question,
                        onValueChange = viewModel::onQuestion,
                        label = stringResource(R.string.assistant_question),
                        placeholder = stringResource(R.string.assistant_question_hint)
                    )
                    PetMateButton(
                        stringResource(R.string.assistant_ask),
                        { viewModel.ask(petId) },
                        enabled = state.canAsk,
                        loading = state.pending != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** La respuesta siempre lleva la marca de IA y la advertencia que manda el backend. */
@Composable
private fun ExchangeCard(exchange: Exchange) {
    val colors = MaterialTheme.petMateColors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(exchange.question, fontWeight = FontWeight.Bold)
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().background(colors.surface2, RoundedCornerShape(16.dp)).padding(12.dp)
        ) {
            Text(stringResource(R.string.assistant_generated), color = colors.brandText, fontWeight = FontWeight.Bold)
            Text(exchange.answer)
            Text(exchange.disclaimer, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
        }
    }
}
