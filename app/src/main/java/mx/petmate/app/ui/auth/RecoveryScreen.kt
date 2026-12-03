package mx.petmate.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.ErrorNotice
import mx.petmate.app.ui.components.PetMateBackBar
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateTextField

/** Etiquetas para las pruebas de interfaz (spec 002, T-015). */
object RecoveryTags {
    const val SENT = "recovery_sent"
}

/**
 * Recuperar el acceso (spec 002, T-015, A-07, C-17).
 *
 * Pide el correo y, al enviarlo, muestra **siempre** el mismo aviso: no revela si la cuenta existe. El enlace
 * llega por correo y cambia la contrasena (Q-08); esta pantalla no recibe codigos.
 */
@Composable
fun RecoveryScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHaveCodeClick: (() -> Unit)? = null,
    viewModel: RecoveryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RecoveryContent(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChanged,
        onSubmit = viewModel::onSubmit,
        onBackClick = onBackClick,
        onHaveCodeClick = onHaveCodeClick,
        modifier = modifier
    )
}

@Composable
internal fun RecoveryContent(
    uiState: RecoveryUiState,
    onEmailChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHaveCodeClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        PetMateBackBar(onBackClick = onBackClick)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 24.dp)
        ) {
            AuthHeader(
                title = stringResource(R.string.recovery_title),
                lead = stringResource(R.string.recovery_lead)
            )
            uiState.generalError?.let { ErrorNotice(text = it.asString()) }
            if (uiState.isSent) {
                Text(
                    text = stringResource(R.string.recovery_sent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .testTag(RecoveryTags.SENT)
                )
            }
            PetMateTextField(
                value = uiState.email,
                onValueChange = onEmailChange,
                label = stringResource(R.string.field_email),
                placeholder = stringResource(R.string.field_email_placeholder),
                leadingIcon = R.drawable.ic_pm_mail,
                error = uiState.emailError,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
                enabled = !uiState.isSubmitting
            )
            PetMateButton(
                text = stringResource(R.string.recovery_submit),
                onClick = onSubmit,
                loading = uiState.isSubmitting
            )
            if (onHaveCodeClick != null) {
                AuthLink(text = stringResource(R.string.recovery_have_code), onClick = onHaveCodeClick)
            }
        }
    }
}
