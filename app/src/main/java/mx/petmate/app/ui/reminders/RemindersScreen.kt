package mx.petmate.app.ui.reminders

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.OwnerTab
import mx.petmate.app.ui.components.PetMateBottomBar
import mx.petmate.app.ui.pets.PetEmptyState
import mx.petmate.app.ui.pets.PetError
import mx.petmate.app.ui.pets.PetLoading
import mx.petmate.app.ui.pets.PetScaffoldColumn
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.pets.formatDate
import mx.petmate.app.ui.pets.whenText
import mx.petmate.app.ui.theme.petMateColors

/** Pestana "Avisos". */
@Composable
fun RemindersScreen(
    onTabSelected: (OwnerTab) -> Unit,
    onPetClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RemindersViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(Unit) { viewModel.refresh() }

    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = { PetTopBar(title = stringResource(R.string.reminders_title), onBackClick = null) },
        bottom = {
            PetMateBottomBar(
                selected = OwnerTab.Reminders,
                onTabSelected = onTabSelected,
                remindersCount = state.count
            )
        }
    ) {
        val error = state.error
        when {
            state.isLoading -> PetLoading()
            error != null && state.pets.isEmpty() -> PetError(error, onRetry = viewModel::refresh)
            state.pets.isEmpty() -> PetEmptyState(
                icon = R.drawable.ic_pm_bell,
                title = stringResource(R.string.reminders_empty_title),
                text = stringResource(R.string.reminders_empty_text)
            )
            else -> Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)
            ) {
                state.pets.forEach { pet ->
                    Text(pet.petName, style = MaterialTheme.typography.titleMedium)
                    pet.items.forEach { item ->
                        val kind = if (item.isVaccine) R.string.reminders_vaccine else R.string.reminders_deworming
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp))
                                .clickable { onPetClick(pet.petId) }
                                .padding(14.dp)
                        ) {
                            Text(stringResource(kind, item.name), fontWeight = FontWeight.Bold)
                            Text("${formatDate(item.date)} · ${whenText(item.date)}", color = colors.ink2)
                        }
                    }
                }
            }
        }
    }
}
