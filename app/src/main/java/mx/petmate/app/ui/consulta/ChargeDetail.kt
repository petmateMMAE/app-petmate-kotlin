package mx.petmate.app.ui.consulta

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.RecordedCharge

/** El cobro de una consulta tal como lo guardo el servidor; es lo que ve el dueno (spec 014, T-013). */
@Composable
fun ChargeDetail(charge: RecordedCharge?, modifier: Modifier = Modifier) {
    if (charge == null) return
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(stringResource(R.string.charge_title), style = MaterialTheme.typography.titleMedium)
        charge.lines.forEach { AmountRow(stringResource(R.string.charge_line, it.quantity, it.concept), it.total) }
        AmountRow(stringResource(R.string.charge_subtotal), charge.subtotal)
        AmountRow(stringResource(R.string.charge_tax, charge.taxRate.format()), charge.tax)
        AmountRow(stringResource(R.string.charge_total), charge.total, bold = true)
        charge.paymentMethod?.let { Text(stringResource(R.string.charge_paid_with, stringResource(it.label()))) }
    }
}

@Composable
internal fun AmountRow(label: String, amount: Money, bold: Boolean = false) {
    val weight = if (bold) FontWeight.ExtraBold else FontWeight.Normal
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.charge_amount, amount.format()), fontWeight = weight)
    }
}

internal fun PaymentMethod.label(): Int = when (this) {
    PaymentMethod.Cash -> R.string.charge_cash
    PaymentMethod.Transfer -> R.string.charge_transfer
}
