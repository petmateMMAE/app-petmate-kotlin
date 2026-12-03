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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.ErrorNotice
import mx.petmate.app.ui.components.PetMateBackBar
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateTextField

/** Etiquetas para las pruebas de interfaz (spec 002, T-015). */
object ResetPasswordTags {
    const val DONE = "reset_done"
}

/**
 * "Ya tengo un codigo" (spec 002, T-015): el codigo llega por correo y aqui se pega junto con la contrasena nueva.
 * Al terminar, [onDone] lleva al inicio de sesion.
 */
@Composable
fun ResetPasswordScreen(
    onBackClick: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ResetPasswordViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) onDone() }
    ResetPasswordContent(
        uiState = uiState,
        onCodeChange = viewModel::onCodeChanged,
        onPasswordChange = viewModel::onPasswordChanged,
        onConfirmationChange = viewModel::onConfirmationChanged,
        onSubmit = viewModel::onSubmit,
        onBackClick = onBackClick,
        modifier = modifier
    )
}

@Composable
internal fun ResetPasswordContent(
    uiState: ResetPasswordUiState,
    onCodeChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmationChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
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
                title = stringResource(R.string.reset_title),
                lead = stringResource(R.string.reset_lead)
            )
            uiState.generalError?.let { ErrorNotice(text = it.asString()) }
            if (uiState.isDone) {
                Text(
                    text = stringResource(R.string.reset_done),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .testTag(ResetPasswordTags.DONE)
                )
            }
            PetMateTextField(
                value = uiState.code,
                onValueChange = onCodeChange,
                label = stringResource(R.string.reset_code),
                placeholder = stringResource(R.string.reset_code_placeholder),
                leadingIcon = R.drawable.ic_pm_lock,
                error = uiState.codeError,
                enabled = !uiState.isSubmitting
            )
            PetMateTextField(
                value = uiState.password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.reset_new_password),
                placeholder = stringResource(R.string.login_password_placeholder),
                leadingIcon = R.drawable.ic_pm_lock,
                error = uiState.passwordError,
                isPassword = true,
                enabled = !uiState.isSubmitting
            )
            PetMateTextField(
                value = uiState.confirmation,
                onValueChange = onConfirmationChange,
                label = stringResource(R.string.reset_confirm_password),
                placeholder = stringResource(R.string.reset_confirm_placeholder),
                leadingIcon = R.drawable.ic_pm_lock,
                error = uiState.confirmationError,
                isPassword = true,
                imeAction = ImeAction.Done,
                enabled = !uiState.isSubmitting
            )
            PetMateButton(
                text = stringResource(R.string.reset_submit),
                onClick = onSubmit,
                loading = uiState.isSubmitting
            )
        }
    }
}
