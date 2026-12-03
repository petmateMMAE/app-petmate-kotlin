package mx.petmate.app.ui.consulta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.theme.petMateColors

/** Servicio nuevo sin salir de la consulta (spec 014, T-014). */
@Composable
fun NewServiceDialog(isSaving: Boolean, error: UiText?, onCreate: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.service_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PetMateTextField(name, { name = it.take(80) }, stringResource(R.string.service_new_name))
                PetMateTextField(
                    price,
                    { price = it.take(10) },
                    stringResource(R.string.charge_price),
                    keyboardType = KeyboardType.Decimal
                )
                error?.let { Text(it.asString(), color = MaterialTheme.petMateColors.alert) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, price) }, enabled = !isSaving) {
                Text(stringResource(R.string.service_new_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.profile_cancel)) } }
    )
}
