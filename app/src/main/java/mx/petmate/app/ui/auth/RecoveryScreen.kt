package mx.petmate.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.PetMateBackBar
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.theme.petMateColors

@Composable
fun RecoveryScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecoveryViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RecoveryContent(state, viewModel::onEmail, viewModel::send, onBackClick, modifier)
}

/** La pantalla sin ViewModel (spec 002, T-015). */
@Composable
fun RecoveryContent(
    state: RecoveryUiState,
    onEmail: (String) -> Unit,
    onSend: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.petMateColors
    Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        PetMateBackBar(onBackClick = onBackClick)
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            Text(stringResource(R.string.recovery_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.recovery_lead), color = colors.ink2)
            PetMateTextField(
                state.email,
                onEmail,
                stringResource(R.string.recovery_email),
                keyboardType = KeyboardType.Email
            )
            state.error?.let { Text(stringResource(it), color = colors.alert) }
            if (state.isSent) Text(stringResource(R.string.recovery_sent))
            PetMateButton(
                stringResource(R.string.recovery_send),
                onSend,
                loading = state.isSending,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
