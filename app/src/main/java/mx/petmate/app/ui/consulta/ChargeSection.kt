package mx.petmate.app.ui.consulta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.ui.business.SelectChip
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateSmallButton
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.theme.petMateColors

/** Lo que la seccion de cobro le pide a quien la usa. */
data class ChargeCallbacks(
    val onAdd: (concept: String, type: ChargeType, price: String, quantity: Int) -> Boolean = { _, _, _, _ -> true },
    val onRemove: (Int) -> Unit = {},
    val onTax: (String) -> Unit = {},
    val onPayment: (PaymentMethod) -> Unit = {},
    val onNewService: () -> Unit = {}
)

/** Cobro desglosado con total en vivo (spec 014, T-013). PetMate no cobra: solo lo registra. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChargeSection(state: ConsultationUiState, callbacks: ChargeCallbacks, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.petMateColors
    var concept by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("1") }
    var type by rememberSaveable { mutableStateOf(ChargeType.Service) }
    var invalid by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        Text(stringResource(R.string.charge_title), style = MaterialTheme.typography.titleMedium)
        state.lines.forEachIndexed { index, line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    AmountRow(stringResource(R.string.charge_line, line.quantity, line.concept), line.total)
                }
                PetMateSmallButton(stringResource(R.string.consultation_remove), { callbacks.onRemove(index) })
            }
        }
        if (state.services.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.services.forEach { service ->
                    SelectChip(service.name, selected = false, onClick = {
                        val known = service.price?.toString().orEmpty()
                        // Sin precio en el catalogo se rellena el concepto y se pide el precio.
                        if (!callbacks.onAdd(service.name, ChargeType.Service, known, 1)) concept = service.name
                    })
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChargeType.entries.forEach {
                SelectChip(stringResource(it.label()), selected = type == it, onClick = { type = it })
            }
        }
        PetMateTextField(concept, { concept = it.take(100) }, stringResource(R.string.charge_concept))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PetMateTextField(
                price,
                { price = it.take(10) },
                stringResource(R.string.charge_price),
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
            PetMateTextField(
                quantity,
                { quantity = it.filter(Char::isDigit).take(4) },
                stringResource(R.string.charge_quantity),
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f)
            )
        }
        if (invalid) Text(stringResource(R.string.charge_line_invalid), color = colors.alert)
        PetMateButton(
            stringResource(R.string.charge_add_line),
            {
                invalid = !callbacks.onAdd(concept, type, price, quantity.toIntOrNull() ?: 0)
                if (!invalid) {
                    concept = ""
                    price = ""
                    quantity = "1"
                }
            },
            style = PetMateButtonStyle.Outline,
            modifier = Modifier.fillMaxWidth()
        )
        PetMateSmallButton(stringResource(R.string.service_new), callbacks.onNewService)
        ChargeTotals(state, callbacks)
    }
}

/** Impuesto, totales y forma de pago. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargeTotals(state: ConsultationUiState, callbacks: ChargeCallbacks) {
    val colors = MaterialTheme.petMateColors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        PetMateTextField(
            state.taxPercent,
            callbacks.onTax,
            stringResource(R.string.charge_tax_percent),
            keyboardType = KeyboardType.Decimal
        )
        AmountRow(stringResource(R.string.charge_subtotal), state.summary.subtotal)
        AmountRow(stringResource(R.string.charge_tax, state.summary.taxRate.format()), state.summary.tax)
        AmountRow(stringResource(R.string.charge_total), state.summary.total, bold = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMethod.entries.forEach {
                SelectChip(stringResource(it.label()), state.payment == it, { callbacks.onPayment(it) })
            }
        }
        listOf("charge", "payment").mapNotNull { state.fieldErrors[it] }.forEach {
            Text(it.asString(), color = colors.alert)
        }
    }
}

private fun ChargeType.label(): Int = when (this) {
    ChargeType.Service -> R.string.charge_type_service
    ChargeType.Vaccine -> R.string.charge_type_vaccine
    ChargeType.Medicine -> R.string.charge_type_medicine
}
