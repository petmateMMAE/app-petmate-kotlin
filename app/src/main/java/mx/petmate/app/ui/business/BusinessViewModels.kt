package mx.petmate.app.ui.business

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.AffiliationDraft
import mx.petmate.app.domain.model.AffiliationRules
import mx.petmate.app.domain.model.AffiliationStep
import mx.petmate.app.domain.model.AttendedPet
import mx.petmate.app.domain.model.BusinessDraft
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.BusinessService
import mx.petmate.app.domain.model.DraftedService
import mx.petmate.app.domain.model.NearbyBusiness
import mx.petmate.app.domain.model.OwnBusiness
import mx.petmate.app.domain.model.PublicBusiness
import mx.petmate.app.domain.model.SCHEDULE_DAYS
import mx.petmate.app.domain.model.ScanFicha
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.ShareDuration
import mx.petmate.app.domain.model.SharedData
import mx.petmate.app.domain.model.TimeRange
import mx.petmate.app.domain.moderation.ModerationRejected
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.repository.BusinessRepository
import mx.petmate.app.domain.usecase.ValidateAffiliationStepUseCase
import mx.petmate.app.ui.map.MapViewModel

/** Mensaje para el usuario segun el error del backend (docs/api/endpoints.md). */
fun AppError.businessMessage(): String = when (this) {
    AppError.Network -> "Sin conexión. Revisa tu internet e intenta de nuevo."
    AppError.Timeout -> "El servidor tardó en responder. Intenta de nuevo."
    AppError.Unauthorized -> "Tu sesión expiró. Vuelve a iniciar sesión."
    is AppError.Validation -> "Revisa el campo $field."
    is AppError.Server -> when (code) {
        400 -> "Revisa los datos: alguno no es válido."
        403 -> "Tu cuenta no tiene permiso para esto."
        404 -> "No lo encontramos. Puede que ya no exista."
        409 -> "Tu cuenta ya tiene un negocio afiliado."
        413 -> "Los datos son demasiado grandes."
        429 -> "Demasiados intentos. Espera unos minutos."
        else -> "Algo salió mal en el servidor ($code). Intenta más tarde."
    }
    is AppError.Unknown -> when (cause) {
        is ModerationRejected.NotAllowed -> "Ese texto no está permitido. Cámbialo e intenta de nuevo."
        ModerationRejected.CouldNotValidate -> "No pudimos revisar el texto ahora. Intenta de nuevo."
        else -> "Algo salió mal. Intenta de nuevo."
    }
}

/**
 * Valida telefono de 10 digitos (se admite +52, pm-107).
 *
 * Delega en el dominio: la regla vive en `AffiliationRules` (spec 011, T-003).
 */
fun isValidPhone(value: String): Boolean = AffiliationRules.isValidPhone(value)

/** Formulario de datos del negocio: el mismo para afiliar y para editar. */
data class BusinessForm(
    val kind: BusinessKind? = null,
    val name: String = "",
    val phone: String = "",
    val whatsApp: String = "",
    val address: String = "",
    val description: String = "",
    val licenseNumber: String = "",
    val days: Set<String> = setOf("monday", "tuesday", "wednesday", "thursday", "friday"),
    val open: String = "09:00",
    val close: String = "18:00",
    /** Error de cada campo como recurso de `strings.xml`; nunca texto incrustado (spec 011, T-003). */
    val errors: Map<String, Int> = emptyMap()
) {
    fun schedule(): Map<String, List<TimeRange>> = days.associateWith { listOf(TimeRange(open, close)) }

    fun toDraft() = BusinessDraft(
        kind,
        name,
        cleanPhone(phone),
        cleanPhone(whatsApp),
        address,
        description,
        licenseNumber,
        schedule()
    )

    /**
     * Errores por campo; vacio si todo esta bien. [editing] = el tipo, la
     * direccion y la cedula no se editan.
     *
     * No valida nada por su cuenta: las reglas son las del dominio
     * (`ValidateAffiliationStepUseCase`, spec 011, T-003).
     */
    fun validate(editing: Boolean = false): Map<String, Int> =
        ValidateAffiliationStepUseCase().data(toDraft(), editing).toFormErrors()

    companion object {
        fun cleanPhone(value: String) = value.filter { it.isDigit() || it == '+' }

        /** Un borrador de afiliacion vuelve a ser formulario (spec 011, T-004). */
        fun fromDraft(d: BusinessDraft): BusinessForm {
            val first = d.schedule.values.firstOrNull { it.isNotEmpty() }?.first()
            return BusinessForm(
                kind = d.kind,
                name = d.name,
                phone = d.phone,
                whatsApp = d.whatsApp,
                address = d.address,
                description = d.description,
                licenseNumber = d.licenseNumber,
                days = d.schedule.filterValues { it.isNotEmpty() }.keys.ifEmpty { BusinessForm().days },
                open = first?.open ?: "09:00",
                close = first?.close ?: "18:00"
            )
        }

        fun from(b: OwnBusiness): BusinessForm {
            val withHours = b.schedule.filterValues { it.isNotEmpty() }
            val first = withHours.values.firstOrNull()?.firstOrNull()
            return BusinessForm(
                kind = b.kind,
                name = b.name,
                phone = b.phone,
                whatsApp = b.whatsApp.orEmpty(),
                address = b.address,
                description = b.description.orEmpty(),
                licenseNumber = b.licenseNumber.orEmpty(),
                days = withHours.keys.toSet(),
                open = first?.open ?: "09:00",
                close = first?.close ?: "18:00"
            )
        }
    }
}

/** Servicio sugerido o agregado durante la afiliacion. */
data class DraftService(val name: String, val price: String, val selected: Boolean)

fun suggestedServices(kind: BusinessKind?): List<DraftService> = when (kind) {
    BusinessKind.Veterinary -> listOf(
        DraftService("Consulta general", "350", true),
        DraftService("Vacunación", "250", false),
        DraftService("Desparasitación", "150", false)
    )
    BusinessKind.Store -> listOf(
        DraftService("Alimento", "", true),
        DraftService("Accesorios", "", false),
        DraftService("Juguetes", "", false)
    )
    BusinessKind.Grooming -> listOf(
        DraftService("Baño", "250", true),
        DraftService("Corte de pelo", "300", false),
        DraftService("Corte de uñas", "80", false)
    )
    null -> emptyList()
}

fun parsePrice(text: String): Double? = text.replace(",", "").filter { it.isDigit() || it == '.' }.toDoubleOrNull()

// ---------- Afiliar negocio (affiliate, affServices, affPin) ----------

data class AffiliateUiState(
    val step: Int = 1,
    val form: BusinessForm = BusinessForm(),
    val services: List<DraftService> = emptyList(),
    val newServiceName: String = "",
    val newServicePrice: String = "",
    /** Error de los servicios como recurso de `strings.xml` (spec 011, T-003). */
    @param:StringRes val servicesError: Int? = null,
    val latitude: Double = MapViewModel.DEFAULT_CENTER.first,
    val longitude: Double = MapViewModel.DEFAULT_CENTER.second,
    val saving: Boolean = false,
    val error: String? = null,
    val done: Boolean = false
)

@HiltViewModel
class AffiliateViewModel @Inject constructor(
    private val repository: BusinessRepository,
    private val auth: AuthRepository
) : ViewModel() {

    private val _state = MutableStateFlow(AffiliateUiState())
    val state: StateFlow<AffiliateUiState> = _state.asStateFlow()

    init {
        restoreDraft()
        saveDraftOnChanges()
    }

    /** Si el usuario salio a medias, encuentra lo que ya capturo (spec 011, C-08). */
    private fun restoreDraft() = viewModelScope.launch {
        val draft = (repository.readAffiliationDraft() as? AppResult.Success)?.data ?: return@launch
        if (_state.value != AffiliateUiState()) return@launch
        val form = BusinessForm.fromDraft(draft.business)
        val saved = draft.services.map { DraftService(it.name, it.price?.toString().orEmpty(), true) }
        val unchosen = suggestedServices(form.kind).filter { s -> saved.none { it.name == s.name } }
            .map { it.copy(selected = false) }
        _state.update {
            it.copy(
                step = draft.step.ordinal + 1,
                form = form,
                services = saved + unchosen,
                latitude = draft.latitude ?: it.latitude,
                longitude = draft.longitude ?: it.longitude
            )
        }
    }

    @OptIn(FlowPreview::class)
    private fun saveDraftOnChanges() = viewModelScope.launch {
        _state.debounce(DRAFT_SAVE_DELAY_MS).collect { s ->
            // Lo que aun no se ha tocado no es un borrador.
            if (!s.done && s != AffiliateUiState()) repository.saveAffiliationDraft(s.toDraft())
        }
    }

    fun onForm(change: (BusinessForm) -> BusinessForm) = _state.update {
        it.copy(form = change(it.form).copy(errors = emptyMap()), error = null)
    }

    fun onKind(kind: BusinessKind) = _state.update {
        it.copy(form = it.form.copy(kind = kind, errors = emptyMap()), services = suggestedServices(kind))
    }

    fun toggleDay(day: String) = onForm { f -> f.copy(days = if (day in f.days) f.days - day else f.days + day) }

    fun toggleService(index: Int) = _state.update {
        it.copy(
            services = it.services.mapIndexed { i, s ->
                if (i ==
                    index
                ) {
                    s.copy(selected = !s.selected)
                } else {
                    s
                }
            },
            servicesError = null
        )
    }

    fun onServicePrice(index: Int, price: String) = _state.update {
        it.copy(services = it.services.mapIndexed { i, s -> if (i == index) s.copy(price = price) else s })
    }

    fun onNewService(name: String? = null, price: String? = null) = _state.update {
        it.copy(newServiceName = name ?: it.newServiceName, newServicePrice = price ?: it.newServicePrice)
    }

    fun removeService(index: Int) = _state.update {
        it.copy(services = it.services.filterIndexed { i, _ -> i != index }, servicesError = null)
    }

    fun addService() = _state.update {
        if (it.newServiceName.isBlank()) {
            it
        } else {
            it.copy(
                services = it.services + DraftService(it.newServiceName.trim(), it.newServicePrice, true),
                newServiceName = "",
                newServicePrice = "",
                servicesError = null
            )
        }
    }

    fun onLocation(latitude: Double?, longitude: Double?) {
        if (latitude != null && longitude != null) _state.update { it.copy(latitude = latitude, longitude = longitude) }
    }

    fun next() = _state.update { s ->
        when (s.step) {
            1 -> s.form.validate().let { errors ->
                if (errors.isEmpty()) s.copy(step = 2) else s.copy(form = s.form.copy(errors = errors))
            }
            2 -> validateServices(s)
            else -> s
        }
    }

    /**
     * Paso 2 con las reglas del dominio (spec 011, T-003).
     *
     * Solo cuentan los servicios marcados: los sugeridos sin marcar no son
     * parte del borrador.
     */
    private fun validateServices(state: AffiliateUiState): AffiliateUiState {
        val chosen = state.services.filter { it.selected }.map { DraftedService(it.name, parsePrice(it.price)) }
        val issues = ValidateAffiliationStepUseCase().services(chosen)
        return if (issues.isEmpty()) {
            state.copy(step = 3, servicesError = null)
        } else {
            state.copy(servicesError = issues.first().messageRes())
        }
    }

    /** Regresa un paso; false si ya esta en el primero. */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == 1) return false
        _state.update { it.copy(step = step - 1, error = null) }
        return true
    }

    fun finish(latitude: Double, longitude: Double) {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true, error = null, latitude = latitude, longitude = longitude) }
        viewModelScope.launch {
            when (val created = repository.createBusiness(s.form.toDraft(), latitude, longitude)) {
                is AppResult.Failure -> _state.update {
                    it.copy(saving = false, error = created.error.businessMessage())
                }
                is AppResult.Success -> {
                    s.services.filter {
                        it.selected
                    }.forEach { repository.createService(it.name, null, parsePrice(it.price)) }
                    // La sesion trae el tipo de negocio hasta renovarla (pm-107).
                    auth.refreshSession()
                    repository.clearAffiliationDraft()
                    _state.update { it.copy(saving = false, done = true) }
                }
            }
        }
    }

    /** Despues de afiliar, entra directo al modo negocio. */
    fun enterBusinessMode() = auth.setBusinessMode(true)

    private companion object {
        const val DRAFT_SAVE_DELAY_MS = 300L
    }
}

private fun AffiliateUiState.toDraft() = AffiliationDraft(
    business = form.toDraft(),
    services = services.filter { it.selected }.map { DraftedService(it.name, parsePrice(it.price)) },
    latitude = latitude,
    longitude = longitude,
    step = AffiliationStep.entries[(step - 1).coerceIn(0, AffiliationStep.entries.lastIndex)]
)

// ---------- Mi negocio: panel, edicion, servicios ----------

data class MyBusinessUiState(
    val business: OwnBusiness? = null,
    val kind: BusinessKind? = null,
    val form: BusinessForm = BusinessForm(),
    val services: List<BusinessService> = emptyList(),
    val loadingServices: Boolean = true,
    val saving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val deleted: Boolean = false
)

@HiltViewModel
class MyBusinessViewModel @Inject constructor(
    private val repository: BusinessRepository,
    private val auth: AuthRepository
) : ViewModel() {

    private val _state = MutableStateFlow(MyBusinessUiState())
    val state: StateFlow<MyBusinessUiState> = _state.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        val cached = repository.cachedOwnBusiness()
        viewModelScope.launch {
            val kind =
                cached?.kind
                    ?: (auth.sessionState.first() as? SessionState.SignedIn)?.user?.businessType.let(
                        BusinessKind::fromApi
                    )
            _state.update {
                it.copy(
                    business = cached,
                    kind = kind,
                    form =
                    cached?.let(BusinessForm::from) ?: it.form.copy(kind = kind)
                )
            }
            loadServices()
        }
    }

    fun loadServices() {
        _state.update { it.copy(loadingServices = true) }
        viewModelScope.launch {
            when (val r = repository.getServices()) {
                is AppResult.Success -> _state.update { it.copy(services = r.data, loadingServices = false) }
                is AppResult.Failure -> _state.update {
                    it.copy(loadingServices = false, error = r.error.businessMessage())
                }
            }
        }
    }

    fun onForm(change: (BusinessForm) -> BusinessForm) = _state.update {
        it.copy(form = change(it.form).copy(errors = emptyMap()), error = null, message = null)
    }

    fun toggleDay(day: String) = onForm { f -> f.copy(days = if (day in f.days) f.days - day else f.days + day) }

    fun save(onSaved: () -> Unit) {
        val form = _state.value.form
        val errors = form.validate(editing = true)
        if (errors.isNotEmpty()) return _state.update { it.copy(form = form.copy(errors = errors)) }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            when (val r = repository.updateBusiness(form.toDraft())) {
                is AppResult.Success -> {
                    _state.update { it.copy(saving = false, business = r.data, message = "Cambios guardados") }
                    onSaved()
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = r.error.businessMessage()) }
            }
        }
    }

    fun saveLocation(latitude: Double, longitude: Double, onSaved: () -> Unit) {
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            when (val r = repository.updateLocation(latitude, longitude)) {
                is AppResult.Success -> {
                    _state.update { it.copy(saving = false, business = r.data) }
                    onSaved()
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = r.error.businessMessage()) }
            }
        }
    }

    fun delete() {
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            when (val r = repository.deleteBusiness()) {
                is AppResult.Success -> {
                    auth.setBusinessMode(false)
                    auth.refreshSession()
                    _state.update { it.copy(saving = false, deleted = true) }
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = r.error.businessMessage()) }
            }
        }
    }

    fun saveService(id: String?, name: String, description: String, price: String, onSaved: () -> Unit) {
        if (name.isBlank()) return _state.update { it.copy(error = "Escribe el nombre del servicio.") }
        val parsed = price.takeIf { it.isNotBlank() }?.let {
            parsePrice(it)
                ?: return _state.update { s -> s.copy(error = "El precio debe ser un número, por ejemplo 300.") }
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val r = if (id ==
                null
            ) {
                repository.createService(name, description, parsed)
            } else {
                repository.updateService(id, name, description, parsed)
            }
            when (r) {
                is AppResult.Success -> {
                    _state.update { it.copy(saving = false) }
                    loadServices()
                    onSaved()
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = r.error.businessMessage()) }
            }
        }
    }

    fun deleteService(id: String) {
        viewModelScope.launch {
            when (val r = repository.deleteService(id)) {
                is AppResult.Success -> loadServices()
                is AppResult.Failure -> _state.update { it.copy(error = r.error.businessMessage()) }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    fun switchToOwner() = auth.setBusinessMode(false)
}

// ---------- Escaneo y ficha ----------

data class ScanUiState(
    val code: String = "",
    val resolving: Boolean = false,
    val error: String? = null,
    val ficha: ScanFicha? = null,
    val isVet: Boolean = false,
    val lastCode: String? = null
)

@HiltViewModel
class ScanViewModel @Inject constructor(private val repository: BusinessRepository, private val auth: AuthRepository) :
    ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    fun onCode(code: String) = _state.update { it.copy(code = code.take(64), error = null) }

    /** Acepta el contenido del QR (token o URL que termina en el token) o el codigo corto. */
    fun resolve(raw: String = _state.value.code) {
        // El QR trae el token de 43 caracteres (base64url, puede llevar - y _); el codigo corto se escribe a mano.
        val trimmed = raw.trim().substringAfterLast('/')
        val code = if (trimmed.length == 43) trimmed else trimmed.filter { it.isLetterOrDigit() }.uppercase()
        if (code.length != 8 &&
            code.length != 43
        ) {
            return _state.update { it.copy(error = "El código tiene 8 caracteres (o escanea el QR).") }
        }
        _state.update { it.copy(resolving = true, error = null, lastCode = code) }
        viewModelScope.launch {
            when (val r = repository.resolveScan(code)) {
                is AppResult.Success -> {
                    val isVet =
                        (auth.sessionState.first() as? SessionState.SignedIn)?.user?.businessType.let(
                            BusinessKind::fromApi
                        ) ==
                            BusinessKind.Veterinary
                    _state.update {
                        it.copy(resolving = false, ficha = r.data, code = "", isVet = isVet, lastCode = code)
                    }
                }
                is AppResult.Failure -> _state.update {
                    val code = (r.error as? AppError.Server)?.code
                    val message = when (code) {
                        403 ->
                            "El dueño no ha compartido el historial con tu negocio, o ya venció. " +
                                "Pídele que genere el QR para compartir."
                        404 ->
                            "No encontramos ese código. Revisa que esté bien escrito o que el QR " +
                                "no se haya cambiado."
                        else -> r.error.businessMessage()
                    }
                    // Si el servidor ya no autoriza (403/404) al refrescar, la ficha vieja se cierra (spec 013, G-07).
                    if (it.ficha != null && (code == 403 || code == 404)) {
                        ScanUiState(error = message)
                    } else {
                        it.copy(
                            resolving = false,
                            error = message,
                            lastCode = if (it.ficha == null) null else it.lastCode
                        )
                    }
                }
            }
        }
    }

    fun closeFicha() = _state.update { ScanUiState() }

    fun refreshFicha() {
        _state.value.lastCode?.let { resolve(it) }
    }
}

data class AttendedUiState(
    val period: String = "day",
    val loading: Boolean = true,
    val items: List<AttendedPet> = emptyList(),
    val error: String? = null,
    /** Dia concreto (`yyyy-MM-dd`, hora local) dentro de la semana; null sin filtro por dia. */
    val day: String? = null
) {
    val visible: List<AttendedPet> get() = if (day == null) items else items.filter { localDay(it.scannedAt) == day }
}

/** Dia local de una marca ISO-8601 UTC. Sin `java.time` (minSdk 24). */
private fun localDay(iso: String): String? {
    val parser = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
    parser.timeZone = java.util.TimeZone.getTimeZone("UTC")
    val date = parser.parse(iso, java.text.ParsePosition(0)) ?: return null
    return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(date)
}

@HiltViewModel
class AttendedViewModel @Inject constructor(private val repository: BusinessRepository) : ViewModel() {
    private val _state = MutableStateFlow(AttendedUiState())
    val state: StateFlow<AttendedUiState> = _state.asStateFlow()

    init {
        load("day")
    }

    fun load(period: String) = fetch(period, day = null)

    /** El backend solo entrega "day" o "week": un dia concreto se recorta de la semana. */
    fun showDay(day: String) = fetch("week", day)

    private fun fetch(period: String, day: String?) {
        _state.update { it.copy(period = period, day = day, loading = true, error = null) }
        viewModelScope.launch {
            when (val r = repository.getAttended(period)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, items = r.data) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.businessMessage()) }
            }
        }
    }
}

// ---------- Perfil publico del negocio (bizProfile) ----------

data class BizProfileUiState(
    val loading: Boolean = true,
    val business: PublicBusiness? = null,
    val error: String? = null
)

@HiltViewModel
class BizProfileViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: BusinessRepository
) : ViewModel() {
    private val id: String = checkNotNull(savedState[ARG_BUSINESS_ID])
    private val _state = MutableStateFlow(BizProfileUiState())
    val state: StateFlow<BizProfileUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val r = repository.getPublicBusiness(id)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, business = r.data) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.businessMessage()) }
            }
        }
    }

    companion object {
        const val ARG_BUSINESS_ID = "businessId"
    }
}

// ---------- Compartir historial (dueno, share) ----------

data class ShareUiState(
    val vets: List<NearbyBusiness> = emptyList(),
    val loadingVets: Boolean = true,
    /** null = cualquier negocio que escanee. */
    val businessId: String? = null,
    val data: Set<SharedData> = setOf(SharedData.Vaccines, SharedData.Dewormings, SharedData.Weights),
    val duration: ShareDuration = ShareDuration.OneDay,
    val saving: Boolean = false,
    val error: String? = null,
    val sharedWith: String? = null,
    /** No se pudo cargar el directorio: distinto de un directorio sin veterinarias. */
    val vetsFailed: Boolean = false,
    /** Fallo por falta de red: se ofrece mostrar el QR vigente (spec 009, T-008). */
    val offline: Boolean = false,
    /** Vencimiento que mando el servidor para la ultima autorizacion. */
    val expiresAt: String? = null,
    /** Otra mascota elegida en la pantalla; null es aquella desde la que se entro. */
    val selectedPetId: String? = null
)

@HiltViewModel
class ShareViewModel @Inject constructor(savedState: SavedStateHandle, private val repository: BusinessRepository) :
    ViewModel() {
    val petId: String = checkNotNull(savedState[mx.petmate.app.ui.navigation.Route.ARG_PET_ID])
    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    fun loadVets(latitude: Double?, longitude: Double?) {
        val (lat, lng) = if (latitude != null &&
            longitude != null
        ) {
            latitude to longitude
        } else {
            MapViewModel.DEFAULT_CENTER
        }
        viewModelScope.launch {
            val result = repository.getNearby(lat, lng)
            val vets = (result as? AppResult.Success)?.data.orEmpty().filter { it.kind == BusinessKind.Veterinary }
            _state.update { it.copy(vets = vets, loadingVets = false, vetsFailed = result is AppResult.Failure) }
        }
    }

    fun selectPet(id: String) = _state.update { it.copy(selectedPetId = id, error = null) }

    fun selectBusiness(id: String?) = _state.update { it.copy(businessId = id) }

    fun toggle(item: SharedData) = _state.update {
        it.copy(
            data = if (item in
                it.data
            ) {
                it.data - item
            } else {
                it.data + item
            }
        )
    }

    fun duration(value: ShareDuration) = _state.update { it.copy(duration = value) }

    fun share() {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true, error = null, offline = false) }
        viewModelScope.launch {
            when (val r = repository.shareAccess(s.selectedPetId ?: petId, s.businessId, s.data, s.duration)) {
                is AppResult.Success -> _state.update {
                    it.copy(
                        saving = false,
                        sharedWith =
                        s.vets.firstOrNull { v -> v.id == s.businessId }?.name ?: "Cualquier negocio que escanee",
                        expiresAt = r.data.expiresAt
                    )
                }
                is AppResult.Failure -> _state.update {
                    it.copy(saving = false, error = r.error.businessMessage(), offline = r.error == AppError.Network)
                }
            }
        }
    }

    fun dismissShared() = _state.update { it.copy(sharedWith = null) }
}

/** Dias en orden para los chips del horario. */
val ORDERED_DAYS: List<String> = SCHEDULE_DAYS
