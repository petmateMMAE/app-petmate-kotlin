package mx.petmate.app.ui.business

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.repository.DashboardRepository
import mx.petmate.app.domain.usecase.GetDashboardUseCase

/** Dice si el panel que se ve puede estar desactualizado: el ultimo refresco fallo (spec 012, T-013, C-11). */
@HiltViewModel
class DashboardFreshnessViewModel @Inject constructor(repository: DashboardRepository) : ViewModel() {

    private val getDashboard = GetDashboardUseCase(repository)
    private val _stale = MutableStateFlow(false)
    val stale: StateFlow<Boolean> = _stale.asStateFlow()

    /** Pide lo nuevo sin tocar lo guardado; solo marca si fallo. */
    fun refresh() {
        viewModelScope.launch { _stale.value = getDashboard.refresh() is AppResult.Failure }
    }
}
