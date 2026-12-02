package mx.petmate.app.ui.ia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.ui.components.PetMateButton

/** Texto aprobado en el backend (docs/legal/consentimiento-asistente.md, pm-170). La casilla nace sin marcar. */
@Composable
fun AssistantConsentContent(isSaving: Boolean, onAccept: () -> Unit, modifier: Modifier = Modifier) {
    var checked by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        Text(stringResource(R.string.assistant_consent_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.assistant_consent_body))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox) { checked = it }
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Text(stringResource(R.string.assistant_consent_check), modifier = Modifier.weight(1f))
        }
        PetMateButton(
            stringResource(R.string.assistant_consent_accept),
            onAccept,
            enabled = checked,
            loading = isSaving,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
