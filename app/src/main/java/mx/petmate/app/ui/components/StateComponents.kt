package mx.petmate.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.ui.theme.PetMateEdelTheme
import mx.petmate.app.ui.theme.petMateColors

/**
 * Estado de carga compartido y sin estado propio (spec 001, T-021).
 *
 * El indicador lleva [contentDescription] para que un lector de pantalla anuncie la espera
 * incluso cuando se muestra sin texto visible.
 */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String? = null,
) {
    val defaultDescription = stringResource(R.string.state_loading_description)
    val accessibilityLabel = message ?: defaultDescription
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityLabel
            },
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(36.dp),
            strokeWidth = 3.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        if (!message.isNullOrBlank()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.petMateColors.ink2,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Estado vacío compartido y sin estado propio (spec 001, T-021).
 *
 * Muestra ícono, título, explicación y una acción opcional con área táctil >= 48 dp.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_pm_info,
    iconContentDescription: String? = null,
    iconBackground: Color = MaterialTheme.petMateColors.brandSoft,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .background(iconBackground, RoundedCornerShape(22.dp)),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = iconContentDescription,
                tint = iconTint,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.petMateColors.ink2,
            textAlign = TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(Modifier.height(18.dp))
            PetMateButton(
                text = actionLabel,
                onClick = onAction,
                style = PetMateButtonStyle.Soft,
            )
        }
    }
}

/**
 * Estado de error con botón explícito de reintento (spec 001, T-021).
 *
 * El botón usa [PetMateButton] (>= 48 dp de alto) para garantizar el área táctil mínima.
 */
@Composable
fun RetryErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.state_error_title),
    retryLabel: String = stringResource(R.string.action_retry),
) {
    val extra = MaterialTheme.petMateColors
    EmptyState(
        title = title,
        message = message,
        modifier = modifier,
        icon = R.drawable.ic_pm_alert,
        iconBackground = extra.alertSoft,
        iconTint = extra.alert,
        actionLabel = retryLabel,
        onAction = onRetry,
    )
}

@PetMatePreviews
@Composable
private fun LoadingStatePreview() {
    PetMateEdelTheme {
        LoadingState(message = "Cargando historial…")
    }
}

@PetMatePreviews
@Composable
private fun EmptyStatePreview() {
    PetMateEdelTheme {
        EmptyState(
            title = "Nada por aquí todavía",
            message = "Cuando registres elementos aparecerán en esta lista.",
            actionLabel = "Agregar",
            onAction = {},
        )
    }
}

@PetMatePreviews
@Composable
private fun RetryErrorStatePreview() {
    PetMateEdelTheme {
        RetryErrorState(
            message = "No pudimos conectarnos con el servidor.",
            onRetry = {},
        )
    }
}
