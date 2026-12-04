package mx.petmate.app.ui.ia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.theme.petMateColors

/** Estado del consentimiento en Ajustes, con la opcion de retirarlo. */
@Composable
fun AssistantConsentSettings(modifier: Modifier = Modifier, viewModel: AssistantViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(Unit) { viewModel.loadConsent() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        Text(stringResource(R.string.assistant_settings_title), style = MaterialTheme.typography.titleSmall)
        when (state.accepted) {
            true -> {
                Text(stringResource(R.string.assistant_settings_on), color = colors.ink2)
                PetMateButton(
                    stringResource(R.string.assistant_settings_withdraw),
                    { viewModel.changeConsent(false) },
                    style = PetMateButtonStyle.Outline,
                    loading = state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            false -> AssistantConsentContent(state.isLoading, onAccept = { viewModel.changeConsent(true) })
            null -> Unit
        }
        state.problem?.let { Text(stringResource(it), color = colors.alert) }
    }
}
