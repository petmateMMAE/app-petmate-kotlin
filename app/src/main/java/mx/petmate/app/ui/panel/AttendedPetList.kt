package mx.petmate.app.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import mx.petmate.app.domain.model.AttendedPet
import mx.petmate.app.domain.usecase.PetDates
import mx.petmate.app.ui.business.AttendedUiState
import mx.petmate.app.ui.business.SelectChip
import mx.petmate.app.ui.business.scannedText
import mx.petmate.app.ui.pets.PetDateField
import mx.petmate.app.ui.theme.petMateColors

/** Mascotas atendidas con filtro Hoy, Ayer, Semana o un dia (spec 012, T-012). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendedPetList(
    state: AttendedUiState,
    onPeriod: (String) -> Unit,
    onDay: (String) -> Unit,
    onPetClick: (AttendedPet) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.petMateColors
    val yesterday = daysAgo(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip(stringResource(R.string.attended_today), state.period == "day", { onPeriod("day") })
            SelectChip(stringResource(R.string.attended_yesterday), state.day == yesterday, { onDay(yesterday) })
            SelectChip(
                stringResource(R.string.attended_week),
                state.period == "week" && state.day == null,
                { onPeriod("week") }
            )
        }
        PetDateField(
            stringResource(R.string.attended_pick_day),
            state.day,
            { picked -> picked?.let(onDay) },
            hint = stringResource(R.string.attended_pick_day_hint)
        )
        if (!state.loading && state.error == null && state.visible.isEmpty()) {
            val empty = when {
                state.day != null -> R.string.attended_empty_day
                state.period == "day" -> R.string.attended_empty_today
                else -> R.string.attended_empty_week
            }
            Text(stringResource(empty), color = colors.ink2)
        }
        if (!state.loading && state.error == null) {
            state.visible.forEach { pet ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp))
                        .clickable { onPetClick(pet) }
                        .padding(14.dp)
                ) {
                    Text(pet.name, fontWeight = FontWeight.Bold)
                    Text(scannedText(pet.scannedAt), color = colors.ink2)
                }
            }
        }
    }
}

private fun daysAgo(days: Int): String {
    val millis = PetDates.toMillisUtc(PetDates.today()) ?: return PetDates.today()
    return PetDates.fromMillisUtc(millis - days * DAY_MILLIS)
}

private const val DAY_MILLIS = 24L * 60 * 60 * 1000
