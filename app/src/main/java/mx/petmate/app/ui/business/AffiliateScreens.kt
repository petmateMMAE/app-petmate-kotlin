package mx.petmate.app.ui.business

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.Money
import mx.petmate.app.ui.components.ErrorNotice
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateIconButton
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.map.MapCamera
import mx.petmate.app.ui.map.MapCommands
import mx.petmate.app.ui.map.MapSurface
import mx.petmate.app.ui.map.MapSurfaceState
import mx.petmate.app.ui.map.OsmMapSurface
import mx.petmate.app.ui.map.rememberLocationRequest
import mx.petmate.app.ui.map.rememberMapCommands
import mx.petmate.app.ui.pets.PetBottomAction
import mx.petmate.app.ui.pets.PetFieldLabel
import mx.petmate.app.ui.pets.PetScaffoldColumn
import mx.petmate.app.ui.pets.PetSectionTitle
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.pets.VSpace
import mx.petmate.app.ui.theme.petMateColors

/* Afiliar negocio en tres pasos: datos, servicios y ubicacion (SCREENS.affiliate, affServices y affPin). */

@Composable
fun AffiliateScreen(viewModel: AffiliateViewModel, onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val handle = rememberMapCommands()
    val requestLocation = rememberLocationRequest(viewModel::onLocation)
    LaunchedEffect(Unit) { requestLocation(true) }
    // Al terminar, la sesion ya trae el negocio: se entra al modo negocio y el grafo cambia solo.
    LaunchedEffect(state.done) { if (state.done) viewModel.enterBusinessMode() }
    BackHandler { if (!viewModel.back()) onBackClick() }

    val (title, subtitle) = when (state.step) {
        1 -> "Afilia tu negocio" to "Paso 1 de 3: tus datos"
        2 -> "Tus servicios" to "Paso 2 de 3: lo que ofreces"
        else -> "¿Dónde está tu negocio?" to "Paso 3 de 3: ubicación"
    }
    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = { PetTopBar(title = title, subtitle = subtitle, onBackClick = { if (!viewModel.back()) onBackClick() }) },
        bottom = {
            PetBottomAction {
                Column {
                    state.error?.let { ErrorNotice(it, modifier = Modifier.padding(bottom = 10.dp)) }
                    when (state.step) {
                        1 -> PetMateButton(
                            "Siguiente: tus servicios",
                            viewModel::next,
                            icon = R.drawable.ic_pm_next,
                            modifier = Modifier.fillMaxWidth()
                        )
                        2 -> PetMateButton(
                            "Siguiente: ubicación",
                            viewModel::next,
                            icon = R.drawable.ic_pm_pin,
                            modifier = Modifier.fillMaxWidth()
                        )
                        else -> PetMateButton(
                            "Confirmar y terminar",
                            onClick = {
                                val (lat, lng) = handle.center() ?: (state.latitude to state.longitude)
                                viewModel.finish(lat, lng)
                            },
                            icon = R.drawable.ic_pm_check,
                            loading = state.saving,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    ) {
        when (state.step) {
            1 -> BusinessDataForm(
                form = state.form,
                onForm = viewModel::onForm,
                onKind = viewModel::onKind,
                onToggleDay = viewModel::toggleDay,
                editing = false
            )
            2 -> ServicesStep(
                state,
                ServicesCallbacks(
                    onToggle = viewModel::toggleService,
                    onPrice = viewModel::onServicePrice,
                    onNewName = { viewModel.onNewService(name = it) },
                    onNewPrice = { viewModel.onNewService(price = it) },
                    onAdd = viewModel::addService,
                    onRemove = viewModel::removeService
                )
            )
            else -> PinPicker(
                latitude = state.latitude,
                longitude = state.longitude,
                address = state.form.address,
                handle = handle,
                hint = "Mueve el mapa hasta que el pin quede en la puerta de tu negocio. Así te encontrarán más fácil."
            )
        }
    }
}

/** Formulario de datos (paso 1 y "Mi negocio"). Con [editing] no se cambian tipo, direccion ni cedula (pm-109). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessDataForm(
    form: BusinessForm,
    onForm: ((BusinessForm) -> BusinessForm) -> Unit,
    onToggleDay: (String) -> Unit,
    editing: Boolean,
    modifier: Modifier = Modifier,
    onKind: (BusinessKind) -> Unit = {},
    header: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {}
) {
    val extra = MaterialTheme.petMateColors
    val err = { key: String -> form.errors[key]?.let { UiText.Resource(it) } }
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        header()
        if (!editing) {
            PetFieldLabel(stringResource(R.string.business_form_kind_title), required = true)
            Text(
                stringResource(R.string.business_form_kind_hint),
                color = extra.ink2,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BusinessKind.entries.forEach { kind ->
                    KindOption(kind, selected = form.kind == kind, onClick = {
                        onKind(kind)
                    }, modifier = Modifier.weight(1f))
                }
            }
            form.errors["kind"]?.let {
                Text(
                    stringResource(it),
                    color = extra.alert,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            VSpace(14.dp)
        }
        PetMateTextField(
            form.name,
            { v ->
                onForm { it.copy(name = v.take(80)) }
            },
            stringResource(
                R.string.business_form_name_label
            ),
            placeholder = stringResource(
                R.string.business_form_name_placeholder
            ),
            leadingIcon = R.drawable.ic_pm_store,
            required = true,
            error = err("name")
        )
        PetMateTextField(
            form.phone,
            { v ->
                onForm { it.copy(phone = v.take(13)) }
            },
            stringResource(
                R.string.business_form_phone_label
            ),
            placeholder = stringResource(
                R.string.business_form_phone_placeholder
            ),
            leadingIcon = R.drawable.ic_pm_phone,
            required = true,
            keyboardType = KeyboardType.Phone,
            error = err(
                "phone"
            )
        )
        PetMateTextField(
            form.whatsApp,
            { v ->
                onForm { it.copy(whatsApp = v.take(13)) }
            },
            stringResource(
                R.string.business_form_whatsapp_label
            ),
            placeholder = stringResource(
                R.string.business_form_whatsapp_placeholder
            ),
            leadingIcon = R.drawable.ic_pm_chat,
            keyboardType = KeyboardType.Phone,
            error = err("whatsApp")
        )
        if (!editing) {
            PetMateTextField(
                form.address,
                { v ->
                    onForm { it.copy(address = v.take(200)) }
                },
                stringResource(
                    R.string.business_form_address_label
                ),
                placeholder = stringResource(
                    R.string.business_form_address_placeholder
                ),
                leadingIcon = R.drawable.ic_pm_pin,
                required = true,
                error = err("address")
            )
        }
        PetMateTextField(
            form.description,
            { v ->
                onForm { it.copy(description = v.take(500)) }
            },
            stringResource(
                R.string.business_form_description_label
            ),
            placeholder = stringResource(R.string.business_form_description_placeholder)
        )
        if (!editing && form.kind == BusinessKind.Veterinary) {
            PetMateTextField(
                form.licenseNumber,
                { v -> onForm { it.copy(licenseNumber = v.take(20)) } },
                stringResource(R.string.business_form_license_label),
                placeholder = stringResource(R.string.business_form_license_placeholder),
                leadingIcon = R.drawable.ic_pm_file,
                required = true,
                keyboardType = KeyboardType.Number,
                hint = stringResource(R.string.business_form_license_hint),
                error = err("license")
            )
        }
        PetFieldLabel(stringResource(R.string.business_form_schedule_label))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ORDERED_DAYS.forEach { day ->
                SelectChip(DAY_LABELS.getValue(day), selected = day in form.days, onClick = { onToggleDay(day) })
            }
        }
        VSpace(10.dp)
        if (form.days.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PetMateTextField(
                    form.open,
                    { v ->
                        onForm { it.copy(open = v.take(5)) }
                    },
                    stringResource(
                        R.string.business_form_open_label
                    ),
                    placeholder = "09:00",
                    leadingIcon = R.drawable.ic_pm_calendar,
                    modifier = Modifier.weight(
                        1f
                    ),
                    bottomSpacing = 4.dp
                )
                PetMateTextField(
                    form.close,
                    { v ->
                        onForm { it.copy(close = v.take(5)) }
                    },
                    stringResource(
                        R.string.business_form_close_label
                    ),
                    placeholder = "18:00",
                    modifier = Modifier.weight(1f),
                    bottomSpacing = 4.dp
                )
            }
            Text(
                form.errors["hours"]?.let { stringResource(it) }
                    ?: stringResource(R.string.business_form_hours_hint),
                color = if (form.errors["hours"] != null) extra.alert else extra.ink2,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 14.dp)
            )
        } else {
            Text(
                stringResource(R.string.business_form_no_days),
                color = extra.ink2,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 14.dp)
            )
        }
        if (!editing) {
            TipBox(stringResource(R.string.business_form_photo_tip), modifier = Modifier.padding(bottom = 24.dp))
        }
        footer()
    }
}

@Composable
private fun KindOption(kind: BusinessKind, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val s = kind.style()
    val extra = MaterialTheme.petMateColors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .heightIn(min = 92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) s.soft else MaterialTheme.colorScheme.surface)
            .border(2.dp, if (selected) s.ink else extra.line, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(Modifier.size(40.dp).background(s.soft, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(painterResource(s.icon), contentDescription = null, tint = s.ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.heightIn(min = 6.dp))
        Text(
            stringResource(s.nameRes),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (selected) s.ink else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Lo que el paso de servicios le pide a quien lo usa. */
data class ServicesCallbacks(
    val onToggle: (Int) -> Unit = {},
    val onPrice: (Int, String) -> Unit = { _, _ -> },
    val onNewName: (String) -> Unit = {},
    val onNewPrice: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onRemove: (Int) -> Unit = {}
)

/** Suma de los precios capturados en los servicios elegidos (spec 011, T-011). */
private fun capturedTotal(services: List<DraftService>): Money =
    Money.sum(services.filter { it.selected }.mapNotNull { Money.parse(it.price) })

/** Paso 2 de la afiliacion: servicios con precio, sin ViewModel (spec 011, T-011). */
@Composable
internal fun ServicesStep(state: AffiliateUiState, callbacks: ServicesCallbacks, modifier: Modifier = Modifier) {
    val extra = MaterialTheme.petMateColors
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        TipBox(stringResource(R.string.affiliate_services_tip))
        state.form.kind?.let { PetSectionTitle(stringResource(it.style().nameRes)) }
        state.services.forEachIndexed { index, service ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(2.dp, if (service.selected) primary else extra.line, RoundedCornerShape(16.dp))
                    .clickable { callbacks.onToggle(index) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    Modifier.size(
                        26.dp
                    ).background(if (service.selected) primary else extra.surface2, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (service.selected) {
                        Icon(
                            painterResource(R.drawable.ic_pm_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(service.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                PetMateTextField(
                    service.price,
                    { callbacks.onPrice(index, it.take(10)) },
                    label = "",
                    placeholder = stringResource(R.string.affiliate_price_hint),
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.width(96.dp),
                    bottomSpacing = 0.dp
                )
                Spacer(Modifier.width(8.dp))
                PetMateIconButton(
                    icon = R.drawable.ic_pm_trash,
                    contentDescription = stringResource(R.string.affiliate_service_remove, service.name),
                    onClick = { callbacks.onRemove(index) }
                )
            }
        }
        Text(
            stringResource(R.string.affiliate_services_total, capturedTotal(state.services).format()),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        state.servicesError?.let {
            Text(stringResource(it), color = extra.alert, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        PetSectionTitle(stringResource(R.string.affiliate_service_other))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PetMateTextField(
                state.newServiceName,
                { callbacks.onNewName(it.take(80)) },
                stringResource(R.string.affiliate_service_name),
                placeholder = stringResource(R.string.affiliate_service_name_hint),
                modifier = Modifier.weight(1f)
            )
            PetMateTextField(
                state.newServicePrice,
                { callbacks.onNewPrice(it.take(10)) },
                stringResource(R.string.affiliate_service_price),
                placeholder = stringResource(R.string.affiliate_price_hint),
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.width(110.dp)
            )
        }
        PetMateButton(
            stringResource(R.string.affiliate_service_add),
            callbacks.onAdd,
            style = PetMateButtonStyle.Soft,
            icon = R.drawable.ic_pm_plus,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
        )
    }
}

/** Mapa con un pin fijo al centro: el usuario mueve el mapa (affPin). */
@Composable
fun PinPicker(
    latitude: Double,
    longitude: Double,
    address: String,
    handle: MapCommands,
    hint: String,
    modifier: Modifier = Modifier,
    /** Quien dibuja el mapa. Por omision el adaptador del proveedor (spec 010, T-007). */
    mapSurface: MapSurface = { state, mapModifier -> OsmMapSurface(state, mapModifier) }
) {
    val extra = MaterialTheme.petMateColors
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        TipBox(hint, icon = R.drawable.ic_pm_pin, soft = extra.sunSoft, ink = extra.sunInk)
        VSpace(12.dp)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, extra.line, RoundedCornerShape(24.dp))
        ) {
            mapSurface(
                MapSurfaceState(
                    businesses = emptyList(),
                    selectedBusinessId = null,
                    showUserLocation = false,
                    camera = MapCamera(latitude, longitude),
                    commands = handle
                ),
                Modifier
            )
            // Pin al centro: la punta queda exactamente en el centro del mapa.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-22).dp)
                    .size(44.dp)
                    .shadow(6.dp, CircleShape)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            ) {
                Icon(
                    painterResource(R.drawable.ic_pm_store),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Box(Modifier.align(Alignment.Center).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        if (address.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                Icon(
                    painterResource(R.drawable.ic_pm_pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(address, fontWeight = FontWeight.Bold)
            }
        } else {
            VSpace(12.dp)
        }
    }
}
