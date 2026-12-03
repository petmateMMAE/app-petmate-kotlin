package mx.petmate.app.ui.pets

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import mx.petmate.app.R
import mx.petmate.app.ui.theme.petMateColors

/** La raza es una sugerencia, no una determinacion (spec 018, T-007, R-06). */
@Composable
fun SuggestionDisclaimer() {
    Text(
        stringResource(R.string.breed_suggestion_disclaimer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.petMateColors.ink2
    )
}
