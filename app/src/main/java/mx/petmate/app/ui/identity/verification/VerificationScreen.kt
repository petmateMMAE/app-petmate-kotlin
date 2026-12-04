package mx.petmate.app.ui.identity.verification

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
import mx.petmate.app.ui.auth.AuthHeader
import mx.petmate.app.ui.components.ErrorNotice
import mx.petmate.app.ui.components.PetMateBackBar
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateTextField

object VerificationTags {
    const val VERIFIED = "verification_verified"
    const val RESENT = "verification_resent"
}

/** Verificacion de correo (spec 002, T-013): codigo de 6 digitos, reenvio y estado. No bloquea el uso de la app. */
@Composable
fun VerificationScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VerificationViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
                title = stringResource(R.string.verify_title),
                lead = stringResource(R.string.verify_lead)
            )
            state.error?.let { ErrorNotice(text = it.asString()) }
            if (state.isVerified) {
                Text(
                    text = stringResource(R.string.verify_done),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp).testTag(VerificationTags.VERIFIED)
                )
            } else {
                if (state.resent) {
                    Text(
                        text = stringResource(R.string.verify_resent),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 16.dp).testTag(VerificationTags.RESENT)
                    )
                }
                PetMateTextField(
                    value = state.code,
                    onValueChange = viewModel::onCodeChanged,
                    label = stringResource(R.string.verify_code),
                    placeholder = stringResource(R.string.verify_code_placeholder),
                    leadingIcon = R.drawable.ic_pm_lock,
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                    enabled = !state.isSubmitting
                )
                PetMateButton(
                    text = stringResource(R.string.verify_submit),
                    onClick = viewModel::onSubmit,
                    loading = state.isSubmitting
                )
                PetMateButton(
                    text = stringResource(R.string.verify_resend),
                    onClick = viewModel::onResend,
                    style = PetMateButtonStyle.Ghost,
                    loading = state.isResending
                )
            }
        }
    }
}
