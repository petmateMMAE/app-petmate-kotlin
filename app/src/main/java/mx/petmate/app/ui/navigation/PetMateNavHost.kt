package mx.petmate.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import mx.petmate.app.R
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.ui.ajustes.SettingsScreen
import mx.petmate.app.ui.auth.LoginScreen
import mx.petmate.app.ui.auth.RecoveryScreen
import mx.petmate.app.ui.auth.RegisterScreen
import mx.petmate.app.ui.auth.ResetPasswordScreen
import mx.petmate.app.ui.auth.WelcomeScreen
import mx.petmate.app.ui.business.AffiliateScreen
import mx.petmate.app.ui.business.BizProfileScreen
import mx.petmate.app.ui.chat.ChatScreen
import mx.petmate.app.ui.chat.unreadTotal
import mx.petmate.app.ui.components.DemoStrip
import mx.petmate.app.ui.components.OwnerTab
import mx.petmate.app.ui.components.PetMateBottomBar
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.sync.PetSyncStatus
import mx.petmate.app.ui.home.DeleteAccountScreen
import mx.petmate.app.ui.home.HomeScreen
import mx.petmate.app.ui.home.LegalScreen
import mx.petmate.app.ui.home.ProfileActions
import mx.petmate.app.ui.ia.AssistantConsentSettings
import mx.petmate.app.ui.ia.AssistantScreen
import mx.petmate.app.ui.identity.verification.VerificationScreen
import mx.petmate.app.ui.map.MapScreen
import mx.petmate.app.ui.pets.AllergiesScreen
import mx.petmate.app.ui.pets.AllergyFormScreen
import mx.petmate.app.ui.pets.CarnetScreen
import mx.petmate.app.ui.pets.CarnetSection
import mx.petmate.app.ui.pets.ConsultationDetailScreen
import mx.petmate.app.ui.pets.DewormFormScreen
import mx.petmate.app.ui.pets.DewormScreen
import mx.petmate.app.ui.pets.NewPetPhoto
import mx.petmate.app.ui.pets.PetCarnetViewModel
import mx.petmate.app.ui.pets.PetFormScreen
import mx.petmate.app.ui.pets.PetHistoryScreen
import mx.petmate.app.ui.pets.PetPhotoUpload
import mx.petmate.app.ui.pets.PetPhotoViewModel
import mx.petmate.app.ui.pets.PetsScreen
import mx.petmate.app.ui.pets.PetsViewModel
import mx.petmate.app.ui.pets.QrScreen
import mx.petmate.app.ui.pets.VaccineFormScreen
import mx.petmate.app.ui.pets.VaccinesScreen
import mx.petmate.app.ui.pets.WeightScreen
import mx.petmate.app.ui.pets.uploadedPetPhotoUrl
import mx.petmate.app.ui.reminders.RemindersScreen
import mx.petmate.app.ui.reminders.RemindersViewModel
import mx.petmate.app.ui.seguimiento.FollowUpScreen
import mx.petmate.app.ui.sharing.ShareScreen
import mx.petmate.app.ui.sharing.ShareablePet
import mx.petmate.app.ui.splash.SplashScreen

/** Estado de sesion que leen los destinos. Son `State`: el grafo se arma una vez y los destinos recomponen solos. */
/** Pantalla de identidad que se abre al salir de la demo. */
private enum class AuthTarget { Welcome, Login, Register }

private class SessionUi(
    val user: State<User?>,
    val isGuest: State<Boolean>,
    val reminders: State<RemindersViewModel?>,
    val leaveDemo: (AuthTarget) -> Unit,
    val switchToBusiness: () -> Unit
) {
    val createAccount: () -> Unit = { leaveDemo(AuthTarget.Register) }

    @Composable
    fun remindersCount(): Int {
        val vm = reminders.value ?: return 0
        return vm.state.collectAsStateWithLifecycle().value.count
    }
}

/**
 * Un solo `NavHost` para toda la app.
 *
 * La sesion decide a que grafo se navega (identidad, contenido o negocio), y al cambiar se sustituye todo lo
 * anterior: el boton atras nunca regresa al login despues de autenticarse (spec 002, C-07). El grafo se arma una
 * sola vez; lo que cambia con la sesion lo leen los destinos desde [SessionUi].
 *
 * "Probar sin cuenta" (SessionState.Guest) usa el mismo grafo de contenido que una sesion real, con la franja DEMO
 * arriba. Al salir de la demo se abre el registro, el login o la bienvenida segun el boton que se toco.
 */
@Composable
fun PetMateNavHost(
    modifier: Modifier = Modifier,
    viewModel: SessionViewModel = hiltViewModel(),
    deepLink: String? = null,
    onDeepLinkOpened: () -> Unit = {}
) {
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    // Pantalla de identidad que se abre al salir de la demo (null = flujo normal desde la splash).
    val authTarget = rememberSaveable { mutableStateOf<AuthTarget?>(null) }
    val navController = rememberNavController()
    val session = rememberUpdatedState(sessionState)
    val reminders = remember { mutableStateOf<RemindersViewModel?>(null) }
    val ui = remember {
        SessionUi(
            user = derivedStateOf { (session.value as? SessionState.SignedIn)?.user },
            isGuest = derivedStateOf { session.value == SessionState.Guest },
            reminders = reminders,
            leaveDemo = { target ->
                authTarget.value = target
                viewModel.exitGuestMode()
            },
            switchToBusiness = { viewModel.setBusinessMode(true) }
        )
    }
    val state = sessionState
    val inContent = state == SessionState.Guest || (state is SessionState.SignedIn && !state.businessMode)
    // Una sola instancia para toda la sesion de contenido: Avisos y el numero de la pestana salen de lo mismo.
    reminders.value = if (inContent) {
        hiltViewModel<RemindersViewModel>(key = "reminders-${(state as? SessionState.SignedIn)?.user?.id}")
    } else {
        null
    }
    val entry by navController.currentBackStackEntryAsState()
    reminders.value?.let { vm -> LaunchedEffect(entry?.destination?.route) { vm.reloadSaved() } }

    androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = Route.Boot,
        modifier = Modifier.fillMaxSize()
    ) {
        // Mientras se revisa la sesion se ve la splash, sin el boton de empezar.
        composable<Route.Boot> { SplashScreen() }
        navigation<Route.AuthGraph>(startDestination = Route.Splash) {
            authGraph(navController, onDemoClick = viewModel::enterGuestMode)
        }
        navigation<Route.MainGraph>(startDestination = Route.Map) { mainGraph(navController, ui) }
        navigation<Route.BizGraph>(startDestination = Route.BizPanel) {
            businessGraph(navController, ui.user, onSwitchToOwner = { viewModel.setBusinessMode(false) })
        }
    }
    val dest = entry?.destination
    val onTab = dest != null && listOf(Route.Map::class, Route.Pets::class, Route.Reminders::class, Route.Home::class,
        Route.BizPanel::class, Route.BizScanner::class, Route.BizAttended::class, Route.BizProfileTab::class)
        .any { dest.hasRoute(it) }
    if (onTab && state is SessionState.SignedIn) ChatFab(
        unread = unreadTotal(),
        onClick = { navController.navigate(Route.Chats) { launchSingleTop = true } },
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
    )
    }

    // La sesion decide el grafo: al cambiar, se sustituye todo lo anterior.
    val graphKey = graphKeyOf(state)
    LaunchedEffect(graphKey) { navController.openGraphFor(session.value, authTarget) }
    // Despues de armar el grafo de contenido: ya existe cuando se navega.
    LaunchedEffect(deepLink, graphKey) {
        if (deepLink != null && state is SessionState.SignedIn && !state.businessMode) {
            navController.navigate(routeForLink(deepLink)) { launchSingleTop = true }
            onDeepLinkOpened()
        }
    }
}

/** Boton verde flotante de mensajes: siempre visible en las pestañas principales. */
@Composable
private fun ChatFab(unread: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(modifier.navigationBarsPadding().padding(end = 16.dp, bottom = 96.dp)) {
        androidx.compose.material3.FloatingActionButton(
            onClick = onClick,
            containerColor = androidx.compose.ui.graphics.Color(0xFF22A06B),
            contentColor = androidx.compose.ui.graphics.Color.White
        ) {
            androidx.compose.material3.Icon(
                androidx.compose.ui.res.painterResource(R.drawable.ic_pm_chat),
                contentDescription = "Mensajes"
            )
        }
        if (unread > 0) androidx.compose.material3.Badge(Modifier.align(androidx.compose.ui.Alignment.TopEnd)) {
            androidx.compose.material3.Text("$unread")
        }
    }
}

private fun graphKeyOf(state: SessionState): String = when (state) {
    SessionState.Checking -> "boot"
    SessionState.SignedOut -> "auth"
    SessionState.Guest -> "guest"
    is SessionState.SignedIn -> if (state.businessMode) "business" else "owner-${state.user.id}"
}

/** Lleva al grafo que le toca a la sesion, borrando la pila anterior. */
private fun NavHostController.openGraphFor(state: SessionState, authTarget: MutableState<AuthTarget?>) {
    val target = authTarget.value
    val signedOut = state == SessionState.SignedOut
    val business = state is SessionState.SignedIn && state.businessMode
    val destination: Any = when {
        state == SessionState.Checking -> return
        signedOut -> if (target != null) Route.Welcome else Route.AuthGraph
        business -> Route.BizGraph
        else -> Route.MainGraph
    }
    // Tras recrear la actividad la pila se restaura sola: si ya estamos en ese grafo, no se reinicia.
    val alreadyThere = currentDestination?.hierarchy?.any {
        when {
            signedOut -> it.hasRoute<Route.AuthGraph>()
            business -> it.hasRoute<Route.BizGraph>()
            else -> it.hasRoute<Route.MainGraph>()
        }
    } == true
    if (alreadyThere && target == null) return
    navigate(destination) { popUpTo(graph.id) { inclusive = true } }
    // Viene de "Crear cuenta" o "Ya tengo cuenta" en la demo: se abre esa pantalla encima de la bienvenida.
    if (state == SessionState.SignedOut && target != null) {
        when (target) {
            AuthTarget.Login -> navigate(Route.Login)
            AuthTarget.Register -> navigate(Route.Register)
            else -> Unit
        }
        authTarget.value = null
    }
}

private fun NavGraphBuilder.authGraph(navController: NavHostController, onDemoClick: () -> Unit) {
    composable<Route.Splash> {
        SplashScreen(
            onStartClick = {
                navController.navigate(Route.Welcome) {
                    popUpTo<Route.Splash> { inclusive = true }
                }
            }
        )
    }
    composable<Route.Welcome> {
        WelcomeScreen(
            onLoginClick = { navController.navigate(Route.Login) },
            onRegisterClick = { navController.navigate(Route.Register) },
            onDemoClick = onDemoClick,
            onPrivacyClick = { navController.navigate(Route.Legal) }
        )
    }
    composable<Route.Legal> { LegalScreen(onBackClick = { navController.popBackStack() }) }
    composable<Route.Login> {
        LoginScreen(
            // Al autenticarse cambia el estado de sesion y el grafo entero
            // se sustituye: esta pantalla no navega por su cuenta.
            onSignedIn = {},
            onGoToRegister = {
                navController.navigate(Route.Register) {
                    popUpTo<Route.Welcome>()
                }
            },
            onBackClick = { navController.popBackStack() },
            onForgotPasswordClick = { navController.navigate(Route.Recovery) }
        )
    }
    composable<Route.Recovery> {
        RecoveryScreen(
            onBackClick = { navController.popBackStack() },
            onHaveCodeClick = { navController.navigate(Route.ResetPassword) }
        )
    }
    composable<Route.ResetPassword> {
        ResetPasswordScreen(
            onBackClick = { navController.popBackStack() },
            onDone = { navController.popBackStack<Route.Login>(inclusive = false) }
        )
    }
    composable<Route.Register> {
        RegisterScreen(
            onSignedIn = {},
            onGoToLogin = {
                navController.navigate(Route.Login) {
                    popUpTo<Route.Welcome>()
                }
            },
            onBackClick = { navController.popBackStack() }
        )
    }
}

/**
 * Contenido de la app: el mapa es la pantalla de inicio (spec 010, A-01).
 * El usuario es nulo en el modo demo.
 */
private fun NavGraphBuilder.mainGraph(navController: NavHostController, ui: SessionUi) {
    val user by ui.user
    val isGuest by ui.isGuest
    val createAccount = ui.createAccount
    composable<Route.Map> {
        if (isGuest) {
            // La franja DEMO va arriba del mapa; statusBarsPadding consume el inset
            // para que el mapa no lo vuelva a sumar.
            Column(modifier = Modifier.statusBarsPadding()) {
                DemoStrip(onCreateAccountClick = createAccount)
                MapScreen(
                    onTabSelected = { navController.openTab(it) },
                    onBusinessDetailsClick = { createAccount() },
                    remindersCount = ui.remindersCount(),
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            MapScreen(
                onTabSelected = { navController.openTab(it) },
                onBusinessDetailsClick = { navController.navigate(Route.BizProfile(it)) },
                remindersCount = ui.remindersCount()
            )
        }
    }
    composable<Route.Home> {
        HomeScreen(
            isGuest = isGuest,
            bottomBar = {
                PetMateBottomBar(
                    selected = OwnerTab.Profile,
                    onTabSelected = { navController.openTab(it) },
                    remindersCount = ui.remindersCount()
                )
            },
            userName = user?.name.orEmpty(),
            userEmail = user?.email.orEmpty(),
            isAffiliate = user?.isAffiliate ?: false,
            actions = ProfileActions(
                onTabSelected = { navController.openTab(it) },
                onCreateAccountClick = createAccount,
                onLoginClick = { ui.leaveDemo(AuthTarget.Login) },
                onExitDemoClick = { ui.leaveDemo(AuthTarget.Welcome) },
                onRemindersClick = { navController.navigate(Route.Settings) },
                onPrivacyClick = { navController.navigate(Route.Legal) },
                onDeleteAccountClick = { navController.navigate(Route.DeleteAccount) },
                onVerifyEmailClick = { navController.navigate(Route.EmailCode) },
                onAffiliateClick = { if (isGuest) createAccount() else navController.navigate(Route.Affiliate) },
                onSwitchModeClick = ui.switchToBusiness
            )
        )
    }
    composable<Route.Chat> { entry ->
        ChatScreen(
            conversationId = entry.toRoute<Route.Chat>().conversationId,
            petName = entry.toRoute<Route.Chat>().petName,
            isClosed = false,
            onClose = { navController.popBackStack() }
        )
    }
    composable<Route.Chats> {
        mx.petmate.app.ui.chat.ChatListScreen(
            onBackClick = { navController.popBackStack() },
            onOpen = { id, pet -> navController.navigate(Route.Chat(id, pet)) }
        )
    }
    composable<Route.Legal> {
        LegalScreen(
            onBackClick = { navController.popBackStack() },
            isGuest = isGuest,
            onCreateAccountClick = createAccount
        )
    }
    composable<Route.DeleteAccount> {
        DeleteAccountScreen(onBackClick = { navController.popBackStack() })
    }
    composable<Route.EmailCode> {
        VerificationScreen(onBackClick = { navController.popBackStack() })
    }
    composable<Route.Settings> {
        val uriHandler = LocalUriHandler.current
        SettingsScreen(
            onBack = { navController.popBackStack() },
            // Al cerrar sesion el estado pasa a SignedOut y PetMateNavHost cambia solo de MainGraph a
            // AuthGraph: navegar aqui tambien pelearia con ese cambio.
            onLoggedOut = {},
            onOpenLegal = { url -> uriHandler.openUri(url) },
            onDeleteAccount = { navController.navigate(Route.DeleteAccount) },
            assistantSection = { if (!isGuest) AssistantConsentSettings() }
        )
    }

    petsGraph(navController, ui)

    composable<Route.Affiliate> {
        AffiliateScreen(viewModel = hiltViewModel(), onBackClick = { navController.popBackStack() })
    }
    composable<Route.BizProfile> {
        BizProfileScreen(viewModel = hiltViewModel(), onBackClick = { navController.popBackStack() })
    }
    composable<Route.Share> { entry ->
        val pets: PetsViewModel = hiltViewModel(entry)
        val petsState by pets.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { pets.refresh() }
        val originPet = entry.toRoute<Route.Share>().petId
        ShareScreen(
            viewModel = hiltViewModel(entry),
            pets = petsState.pets.map { ShareablePet(it.pet.id, it.pet.name) },
            onBackClick = { navController.popBackStack() },
            onShared = { petId, expiresAt ->
                // La cuenta regresiva del QR anterior solo aplica a su misma mascota.
                if (petId == originPet) {
                    navController.previousBackStackEntry?.savedStateHandle?.set(SHARE_EXPIRES_AT, expiresAt)
                }
            }
        )
    }
}

/** Llave con la que "compartir" le devuelve al QR el vencimiento. */
private const val SHARE_EXPIRES_AT = "shareExpiresAt"

/** Mascotas, carnet y QR (specs 007, 008 y 009). En el modo demo se ven las mascotas de ejemplo y guardar pide cuenta. */
private fun NavGraphBuilder.petsGraph(navController: NavHostController, ui: SessionUi) {
    val user by ui.user
    val isGuest by ui.isGuest
    val onNeedAccount = ui.createAccount
    val back: () -> Unit = { navController.popBackStack() }

    composable<Route.Pets> {
        PetsScreen(
            userName = user?.name.orEmpty(),
            isGuest = isGuest,
            onTabSelected = { navController.openTab(it) },
            onPetClick = { navController.navigate(Route.Carnet(it)) },
            onAddPet = { navController.navigate(Route.PetForm()) },
            remindersCount = ui.remindersCount(),
            onNeedAccount = onNeedAccount,
            syncStatus = { PetSyncStatus(it) },
            uploadedPhoto = { uploadedPetPhotoUrl(it) }
        )
    }
    composable<Route.PetForm> {
        val editedId = it.toRoute<Route.PetForm>().petId
        val photos: PetPhotoViewModel = hiltViewModel(it)
        val photoState by photos.state.collectAsStateWithLifecycle()
        // Mientras sube la foto no se puede salir: si se cierra, la foto se pierde.
        androidx.activity.compose.BackHandler(enabled = photoState.isUploading) {}
        PetFormScreen(
            photoSection = {
                if (!isGuest) {
                    if (editedId != null) PetPhotoUpload(editedId, photos) else NewPetPhoto(photos)
                }
            },
            uploadedPhotoUrl = if (editedId != null && !isGuest) uploadedPetPhotoUrl(editedId, photos) else null,
            onBackClick = { if (!photoState.isUploading) back() },
            onSaved = { petId, isNew ->
                if (isNew) {
                    // Recien creada: directo a su carnet (petSaved de la maqueta), sin regresar al formulario.
                    photos.attachToNewPet(petId) {
                        navController.navigate(Route.Carnet(petId)) { popUpTo<Route.PetForm> { inclusive = true } }
                    }
                } else {
                    navController.popBackStack()
                }
            },
            onDeleted = { navController.popBackStack<Route.Pets>(inclusive = false) }
        )
    }
    composable<Route.Reminders> {
        ui.reminders.value?.let { reminders ->
            RemindersScreen(
                viewModel = reminders,
                onTabSelected = { navController.openTab(it) },
                onPetClick = { navController.navigate(Route.Carnet(it)) }
            )
        }
    }
    composable<Route.Assistant> { entry ->
        val pets: PetCarnetViewModel = hiltViewModel(entry)
        val petState by pets.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { pets.refresh() }
        AssistantScreen(petId = pets.petId, petName = petState.pet?.name.orEmpty(), onBackClick = back)
    }
    composable<Route.Carnet> { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        val petId = viewModel.petId
        CarnetScreen(
            onAskAssistant = if (isGuest) null else ({ navController.navigate(Route.Assistant(petId)) }),
            syncStatus = { PetSyncStatus(it) },
            onChatClick = if (isGuest) null else ({ navController.navigate(Route.Chats) }),
            uploadedPhoto = { if (isGuest) null else uploadedPetPhotoUrl(it) },
            viewModel = viewModel,
            isGuest = isGuest,
            onBackClick = back,
            onEditClick = { navController.navigate(Route.PetForm(petId)) },
            onOpen = { section ->
                navController.navigate(
                    when (section) {
                        CarnetSection.Vaccines -> Route.Vaccines(petId)
                        CarnetSection.Deworm -> Route.Deworm(petId)
                        CarnetSection.Weight -> Route.Weight(petId)
                        CarnetSection.Allergies -> Route.Allergies(petId)
                        CarnetSection.Qr -> Route.Qr(petId)
                        CarnetSection.History -> Route.History(petId)
                    }
                )
            },
            onNeedAccount = onNeedAccount
        )
    }
    composable<Route.History> { entry ->
        val pets: PetCarnetViewModel = hiltViewModel(entry)
        val petState by pets.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { pets.refresh() }
        PetHistoryScreen(
            petId = pets.petId,
            petName = petState.pet?.name.orEmpty(),
            onBackClick = back,
            onConsultationClick = { navController.navigate(Route.Consultation(it)) }
        )
    }
    composable<Route.Consultation> { entry ->
        val consultationId = entry.toRoute<Route.Consultation>().consultationId
        Column(modifier = Modifier.fillMaxSize()) {
            ConsultationDetailScreen(
                consultationId = consultationId,
                onBackClick = back,
                modifier = Modifier.weight(1f)
            )
            // El dueno abre el seguimiento en solo lectura (spec 015, T-009).
            PetMateButton(
                stringResource(R.string.followup_view),
                { navController.navigate(Route.FollowUp(consultationId)) },
                style = PetMateButtonStyle.Outline,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }
    composable<Route.FollowUp> { entry ->
        FollowUpScreen(
            consultationId = entry.toRoute<Route.FollowUp>().consultationId,
            petName = "",
            onClose = back,
            canEdit = false
        )
    }
    composable<Route.Qr> { entry ->
        val shareExpiresAt by entry.savedStateHandle.getStateFlow<String?>(
            SHARE_EXPIRES_AT,
            null
        ).collectAsStateWithLifecycle()
        QrScreen(
            shareExpiresAt = shareExpiresAt,
            viewModel = hiltViewModel(entry),
            isGuest = isGuest,
            onBackClick = back,
            onNeedAccount = onNeedAccount,
            onShareClick = {
                entry.toRoute<Route.Share>().petId?.let { navController.navigate(Route.Share(it)) }
            }
        )
    }
    composable<Route.Vaccines> { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        VaccinesScreen(viewModel, isGuest, back, onAddClick = {
            navController.navigate(Route.VaccineForm(viewModel.petId))
        }, onNeedAccount = onNeedAccount)
    }
    composable<Route.VaccineForm> { entry ->
        VaccineFormScreen(hiltViewModel(entry), onBackClick = back, onSaved = back)
    }
    composable<Route.Deworm> { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        DewormScreen(viewModel, isGuest, back, onAddClick = {
            navController.navigate(Route.DewormForm(viewModel.petId))
        }, onNeedAccount = onNeedAccount)
    }
    composable<Route.DewormForm> { entry ->
        DewormFormScreen(hiltViewModel(entry), onBackClick = back, onSaved = back)
    }
    composable<Route.Weight> { entry ->
        WeightScreen(hiltViewModel(entry), isGuest, onBackClick = back, onNeedAccount = onNeedAccount)
    }
    composable<Route.Allergies> { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        AllergiesScreen(
            viewModel = viewModel,
            isGuest = isGuest,
            onBackClick = back,
            onAddClick = { navController.navigate(Route.AllergyForm(viewModel.petId)) },
            onEditClick = { navController.navigate(Route.AllergyForm(viewModel.petId, it)) },
            onNeedAccount = onNeedAccount
        )
    }
    composable<Route.AllergyForm> { entry ->
        AllergyFormScreen(
            viewModel = hiltViewModel(entry),
            allergyId = entry.toRoute<Route.AllergyForm>().allergyId,
            onBackClick = back,
            onSaved = back
        )
    }
}

/** Pestanas de la barra inferior. Avisos aun no tiene pantalla (spec 006). */
private fun NavHostController.openTab(tab: OwnerTab) {
    when (tab) {
        OwnerTab.Map -> popBackStack<Route.Map>(inclusive = false)
        OwnerTab.Pets -> if (currentDestination?.hasRoute<Route.Pets>() != true) {
            navigate(Route.Pets) {
                popUpTo<Route.Map>()
                launchSingleTop = true
            }
        }
        OwnerTab.Profile -> if (currentDestination?.hasRoute<Route.Home>() != true) {
            navigate(Route.Home) {
                popUpTo<Route.Map>()
                launchSingleTop = true
            }
        }
        OwnerTab.Reminders -> if (currentDestination?.hasRoute<Route.Reminders>() != true) {
            navigate(Route.Reminders) {
                popUpTo<Route.Map>()
                launchSingleTop = true
            }
        }
    }
}
