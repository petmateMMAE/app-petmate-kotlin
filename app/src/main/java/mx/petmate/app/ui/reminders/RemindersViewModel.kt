package mx.petmate.app.ui.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.getOrNull
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.Carnet
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.domain.usecase.PetDates

data class Reminder(val isVaccine: Boolean, val name: String, val date: String)

data class PetReminders(val petId: String, val petName: String, val items: List<Reminder>)

data class RemindersUiState(
    val isLoading: Boolean = true,
    val pets: List<PetReminders> = emptyList(),
    val error: UiText? = null
) {
    /** Avisos pendientes: el numero rojo de la pestana. */
    val count: Int get() = pets.sumOf { it.items.size }
}

/** Proximas vacunas y desparasitaciones, de hoy en adelante. */
fun Carnet.upcoming(today: String): List<Reminder> {
    val shots = vaccines.mapNotNull { v -> v.nextDoseOn?.let { Reminder(true, v.name, it) } }
    val doses = dewormings.mapNotNull { d -> d.nextOn?.let { Reminder(false, d.product, it) } }
    return (shots + doses).filter { it.date >= today }.sortedBy { it.date }
}

/** Sale del carnet guardado en el telefono (funciona sin red) y luego se refresca. */
@HiltViewModel
class RemindersViewModel @Inject constructor(private val repository: PetRepository) : ViewModel() {

    private val _state = MutableStateFlow(RemindersUiState())
    val state: StateFlow<RemindersUiState> = _state.asStateFlow()

    private var loading: Job? = null

    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch {
            _state.update { it.copy(isLoading = it.pets.isEmpty(), error = null) }
            repository.getPets().getOrNull()?.takeIf { it.isNotEmpty() }?.let { show(it) }
            val refreshed = repository.refreshPets()
            val pets = repository.getPets().getOrNull()
            if (pets == null || (refreshed is AppResult.Failure && pets.isEmpty())) {
                _state.update { it.copy(isLoading = false, error = UiText.Resource(R.string.reminders_error)) }
                return@launch
            }
            pets.forEach { repository.refreshCarnet(it.id) }
            show(pets)
        }
    }

    /** Recalcula con lo guardado en el telefono, para el contador de las otras pestanas. */
    fun reloadSaved() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch { repository.getPets().getOrNull()?.let { show(it) } }
    }

    private suspend fun show(pets: List<Pet>) {
        val today = PetDates.today()
        val groups = pets.mapNotNull { pet ->
            val items = repository.getCarnet(pet.id).getOrNull()?.upcoming(today).orEmpty()
            if (items.isEmpty()) null else PetReminders(pet.id, pet.name, items)
        }
        _state.value = RemindersUiState(isLoading = false, pets = groups.sortedBy { it.items.first().date })
    }
}
