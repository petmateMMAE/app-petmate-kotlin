package mx.petmate.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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

/**
 * Grafo unico de navegacion.
 *
 * El grafo que se muestra depende del estado de la sesion: no hay rutas de
 * identidad y de contenido mezcladas, asi que el boton atras nunca regresa al
 * login despues de autenticarse (spec 002, C-07).
 *
 * "Probar sin cuenta" (SessionState.Guest) usa el mismo grafo de contenido que una sesion real,
 * con la franja DEMO arriba. Al salir de la demo se abre el registro, el login o la bienvenida
 * segun el boton que se toco.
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
    var authTarget by rememberSaveable { mutableStateOf<String?>(null) }

    when (val state = sessionState) {
        // Mientras se revisa la sesion se ve la splash, sin el boton de empezar.
        SessionState.Checking -> SplashScreen(modifier = modifier)

        SessionState.SignedOut -> AuthGraph(
            target = authTarget,
            onTargetOpened = { authTarget = null },
            onDemoClick = viewModel::enterGuestMode,
            modifier = modifier
        )

        SessionState.Guest -> MainGraph(
            user = null,
            onLeaveDemo = { target ->
                authTarget = target
                viewModel.exitGuestMode()
            },
            modifier = modifier
        )

        // Con negocio y en modo negocio se ve el grafo del vendedor (panel, escanear, atendidas).
        is SessionState.SignedIn -> if (state.businessMode) {
            BusinessGraph(user = state.user, onSwitchToOwner = {
                viewModel.setBusinessMode(false)
            }, modifier = modifier)
        } else {
            MainGraph(
                user = state.user,
                onLeaveDemo = {},
                onSwitchToBusiness = { viewModel.setBusinessMode(true) },
                modifier = modifier,
                deepLink = deepLink,
                onDeepLinkOpened = onDeepLinkOpened
            )
        }
    }
}

@Composable
private fun AuthGraph(
    target: String?,
    onTargetOpened: () -> Unit,
    onDemoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    // Se fija una sola vez: si cambiara, NavHost rearmaria el grafo y perderia la pila.
    val startDestination = remember { if (target != null) Route.WELCOME else Route.SPLASH }
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Route.SPLASH) {
            SplashScreen(
                onStartClick = {
                    navController.navigate(Route.WELCOME) {
                        popUpTo(Route.SPLASH) { inclusive = true }
                    }
                }
            )
        }
        composable(Route.WELCOME) {
            WelcomeScreen(
                onLoginClick = { navController.navigate(Route.LOGIN) },
                onRegisterClick = { navController.navigate(Route.REGISTER) },
                onDemoClick = onDemoClick,
                onPrivacyClick = { navController.navigate(Route.LEGAL) }
            )
        }
        composable(Route.LEGAL) { LegalScreen(onBackClick = { navController.popBackStack() }) }
        composable(Route.LOGIN) {
            LoginScreen(
                // Al autenticarse cambia el estado de sesion y el grafo entero
                // se sustituye: esta pantalla no navega por su cuenta.
                onSignedIn = {},
                onGoToRegister = {
                    navController.navigate(Route.REGISTER) {
                        popUpTo(Route.WELCOME)
                    }
                },
                onBackClick = { navController.popBackStack() },
                onForgotPasswordClick = { navController.navigate(Route.RECOVERY) }
            )
        }
        composable(Route.RECOVERY) {
            RecoveryScreen(
                onBackClick = { navController.popBackStack() },
                onHaveCodeClick = { navController.navigate(Route.RESET_PASSWORD) }
            )
        }
        composable(Route.RESET_PASSWORD) {
            ResetPasswordScreen(
                onBackClick = { navController.popBackStack() },
                onDone = { navController.popBackStack(Route.LOGIN, inclusive = false) }
            )
        }
        composable(Route.REGISTER) {
            RegisterScreen(
                onSignedIn = {},
                onGoToLogin = {
                    navController.navigate(Route.LOGIN) {
                        popUpTo(Route.WELCOME)
                    }
                },
                onBackClick = { navController.popBackStack() }
            )
        }
    }

    // Viene de "Crear cuenta" o "Ya tengo cuenta" en la demo: se abre esa pantalla encima
    // de la bienvenida, para que atras regrese ahi.
    LaunchedEffect(target) {
        if (target != null) {
            if (target != Route.WELCOME) navController.navigate(target)
            onTargetOpened()
        }
    }
}

/**
 * Contenido de la app: el mapa es la pantalla de inicio (spec 010, A-01).
 * [user] es null en el modo demo.
 */
@Composable
private fun MainGraph(
    user: User?,
    onLeaveDemo: (authRoute: String) -> Unit,
    modifier: Modifier = Modifier,
    onSwitchToBusiness: () -> Unit = {},
    deepLink: String? = null,
    onDeepLinkOpened: () -> Unit = {}
) {
    val isGuest = user == null
    val navController = rememberNavController()
    val createAccount = { onLeaveDemo(Route.REGISTER) }
    // Una sola instancia para todo el grafo: la pantalla de Avisos y el numero de la pestana salen de lo mismo.
    val reminders: RemindersViewModel = hiltViewModel(key = "reminders-${user?.id}")
    val remindersState by reminders.state.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    LaunchedEffect(entry?.destination?.route) { reminders.reloadSaved() }

    NavHost(
        navController = navController,
        startDestination = Route.MAP,
        modifier = modifier
    ) {
        composable(Route.MAP) {
            if (isGuest) {
                // La franja DEMO va arriba del mapa; statusBarsPadding consume el inset
                // para que el mapa no lo vuelva a sumar.
                Column(modifier = Modifier.statusBarsPadding()) {
                    DemoStrip(onCreateAccountClick = createAccount)
                    MapScreen(
                        onTabSelected = { navController.openTab(it) },
                        onBusinessDetailsClick = { createAccount() },
                        remindersCount = remindersState.count,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                MapScreen(
                    onTabSelected = { navController.openTab(it) },
                    onBusinessDetailsClick = { navController.navigate(Route.bizProfile(it)) },
                    remindersCount = remindersState.count
                )
            }
        }
        composable(Route.HOME) {
            HomeScreen(
                isGuest = isGuest,
                bottomBar = {
                    PetMateBottomBar(
                        selected = OwnerTab.Profile,
                        onTabSelected = { navController.openTab(it) },
                        remindersCount = remindersState.count
                    )
                },
                userName = user?.name.orEmpty(),
                userEmail = user?.email.orEmpty(),
                isAffiliate = user?.isAffiliate ?: false,
                actions = ProfileActions(
                    onTabSelected = { navController.openTab(it) },
                    onCreateAccountClick = createAccount,
                    onLoginClick = { onLeaveDemo(Route.LOGIN) },
                    onExitDemoClick = { onLeaveDemo(Route.WELCOME) },
                    onRemindersClick = { navController.navigate(Route.SETTINGS) },
                    onPrivacyClick = { navController.navigate(Route.LEGAL) },
                    onDeleteAccountClick = { navController.navigate(Route.DELETE_ACCOUNT) },
                    onVerifyEmailClick = { navController.navigate(Route.EMAIL_CODE) },
                    onAffiliateClick = { if (isGuest) createAccount() else navController.navigate(Route.AFFILIATE) },
                    onSwitchModeClick = onSwitchToBusiness
                )
            )
        }
        composable(Route.CHAT) { entry ->
            ChatScreen(
                conversationId = entry.arguments?.getString(Route.ARG_CONVERSATION_ID).orEmpty(),
                isClosed = false,
                onClose = { navController.popBackStack() }
            )
        }
        composable(Route.LEGAL) {
            LegalScreen(
                onBackClick = { navController.popBackStack() },
                isGuest = isGuest,
                onCreateAccountClick = createAccount
            )
        }
        composable(Route.DELETE_ACCOUNT) {
            DeleteAccountScreen(onBackClick = { navController.popBackStack() })
        }
        composable(Route.EMAIL_CODE) {
            VerificationScreen(onBackClick = { navController.popBackStack() })
        }
        composable(Route.SETTINGS) {
            val uriHandler = LocalUriHandler.current
            SettingsScreen(
                onBack = { navController.popBackStack() },
                // Al cerrar sesion el estado pasa a SignedOut y PetMateNavHost cambia solo de MainGraph a
                // AuthGraph: navegar aqui tambien pelearia con ese cambio.
                onLoggedOut = {},
                onOpenLegal = { url -> uriHandler.openUri(url) },
                onDeleteAccount = { navController.navigate(Route.DELETE_ACCOUNT) },
                assistantSection = { if (!isGuest) AssistantConsentSettings() }
            )
        }

        petsGraph(
            navController = navController,
            user = user,
            isGuest = isGuest,
            onNeedAccount = createAccount,
            reminders = reminders
        )

        composable(Route.AFFILIATE) {
            AffiliateScreen(viewModel = hiltViewModel(), onBackClick = { navController.popBackStack() })
        }
        composable(
            Route.BIZ_PROFILE,
            arguments = listOf(
                navArgument(Route.ARG_BUSINESS_ID) {
                    type = NavType.StringType
                }
            )
        ) {
            BizProfileScreen(viewModel = hiltViewModel(), onBackClick = { navController.popBackStack() })
        }
        composable(
            Route.SHARE,
            arguments = listOf(
                navArgument(Route.ARG_PET_ID) {
                    type = NavType.StringType
                }
            )
        ) { entry ->
            val pets: PetsViewModel = hiltViewModel(entry)
            val petsState by pets.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { pets.refresh() }
            val originPet = entry.arguments?.getString(Route.ARG_PET_ID)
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
    // Despues del NavHost: el grafo ya existe cuando se navega.
    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            navController.navigate(routeForLink(deepLink)) { launchSingleTop = true }
            onDeepLinkOpened()
        }
    }
}

/** Llave con la que "compartir" le devuelve al QR el vencimiento. */
private const val SHARE_EXPIRES_AT = "shareExpiresAt"

/** Mascotas, carnet y QR (specs 007, 008 y 009). En el modo demo se ven las mascotas de ejemplo y guardar pide cuenta. */
private fun NavGraphBuilder.petsGraph(
    navController: NavHostController,
    user: User?,
    isGuest: Boolean,
    onNeedAccount: () -> Unit,
    reminders: RemindersViewModel
) {
    val petArg = listOf(navArgument(Route.ARG_PET_ID) { type = NavType.StringType })
    val back: () -> Unit = { navController.popBackStack() }

    composable(Route.PETS) {
        PetsScreen(
            userName = user?.name.orEmpty(),
            isGuest = isGuest,
            onTabSelected = { navController.openTab(it) },
            onPetClick = { navController.navigate(Route.carnet(it)) },
            onAddPet = { navController.navigate(Route.petForm()) },
            remindersCount = reminders.state.collectAsStateWithLifecycle().value.count,
            onNeedAccount = onNeedAccount,
            syncStatus = { PetSyncStatus(it) },
            uploadedPhoto = { uploadedPetPhotoUrl(it) }
        )
    }
    composable(
        Route.PET_FORM,
        arguments = listOf(
            navArgument(Route.ARG_PET_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue =
                    null
            }
        )
    ) {
        val editedId = it.arguments?.getString(Route.ARG_PET_ID)
        val photos: PetPhotoViewModel = hiltViewModel(it)
        PetFormScreen(
            photoSection = {
                if (!isGuest) {
                    if (editedId != null) PetPhotoUpload(editedId, photos) else NewPetPhoto(photos)
                }
            },
            uploadedPhotoUrl = if (editedId != null && !isGuest) uploadedPetPhotoUrl(editedId, photos) else null,
            onBackClick = back,
            onSaved = { petId, isNew ->
                if (isNew) {
                    // Recien creada: directo a su carnet (petSaved de la maqueta), sin regresar al formulario.
                    photos.attachToNewPet(petId) {
                        navController.navigate(Route.carnet(petId)) { popUpTo(Route.PET_FORM) { inclusive = true } }
                    }
                } else {
                    navController.popBackStack()
                }
            },
            onDeleted = { navController.popBackStack(Route.PETS, inclusive = false) }
        )
    }
    composable(Route.REMINDERS) {
        RemindersScreen(
            viewModel = reminders,
            onTabSelected = { navController.openTab(it) },
            onPetClick = { navController.navigate(Route.carnet(it)) }
        )
    }
    composable(Route.ASSISTANT, arguments = petArg) { entry ->
        val pets: PetCarnetViewModel = hiltViewModel(entry)
        val petState by pets.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { pets.refresh() }
        AssistantScreen(petId = pets.petId, petName = petState.pet?.name.orEmpty(), onBackClick = back)
    }
    composable(Route.CARNET, arguments = petArg) { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        val petId = viewModel.petId
        CarnetScreen(
            onAskAssistant = if (isGuest) null else ({ navController.navigate(Route.assistant(petId)) }),
            syncStatus = { PetSyncStatus(it) },
            uploadedPhoto = { if (isGuest) null else uploadedPetPhotoUrl(it) },
            photoSection = { if (!isGuest) PetPhotoUpload(it) },
            viewModel = viewModel,
            isGuest = isGuest,
            onBackClick = back,
            onEditClick = { navController.navigate(Route.petForm(petId)) },
            onOpen = { section ->
                navController.navigate(
                    when (section) {
                        CarnetSection.Vaccines -> Route.vaccines(petId)
                        CarnetSection.Deworm -> Route.deworm(petId)
                        CarnetSection.Weight -> Route.weight(petId)
                        CarnetSection.Allergies -> Route.allergies(petId)
                        CarnetSection.Qr -> Route.qr(petId)
                        CarnetSection.History -> Route.history(petId)
                    }
                )
            },
            onNeedAccount = onNeedAccount
        )
    }
    composable(Route.HISTORY, arguments = petArg) { entry ->
        val pets: PetCarnetViewModel = hiltViewModel(entry)
        val petState by pets.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { pets.refresh() }
        PetHistoryScreen(
            petId = pets.petId,
            petName = petState.pet?.name.orEmpty(),
            onBackClick = back,
            onConsultationClick = { navController.navigate(Route.consultation(it)) }
        )
    }
    composable(
        Route.CONSULTATION,
        arguments = listOf(
            navArgument(Route.ARG_CONSULTATION_ID) {
                type = NavType.StringType
            }
        )
    ) { entry ->
        val consultationId = entry.arguments?.getString(Route.ARG_CONSULTATION_ID).orEmpty()
        Column(modifier = Modifier.fillMaxSize()) {
            ConsultationDetailScreen(
                consultationId = consultationId,
                onBackClick = back,
                modifier = Modifier.weight(1f)
            )
            // El dueno abre el seguimiento en solo lectura (spec 015, T-009).
            PetMateButton(
                stringResource(R.string.followup_view),
                { navController.navigate(Route.followUp(consultationId)) },
                style = PetMateButtonStyle.Outline,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }
    composable(
        Route.FOLLOW_UP,
        arguments = listOf(navArgument(Route.ARG_CONSULTATION_ID) { type = NavType.StringType })
    ) { entry ->
        FollowUpScreen(
            consultationId = entry.arguments?.getString(Route.ARG_CONSULTATION_ID).orEmpty(),
            petName = "",
            onClose = back,
            canEdit = false
        )
    }
    composable(Route.QR, arguments = petArg) { entry ->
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
                entry.arguments?.getString(Route.ARG_PET_ID)?.let { navController.navigate(Route.share(it)) }
            }
        )
    }
    composable(Route.VACCINES, arguments = petArg) { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        VaccinesScreen(viewModel, isGuest, back, onAddClick = {
            navController.navigate(Route.vaccineForm(viewModel.petId))
        }, onNeedAccount = onNeedAccount)
    }
    composable(Route.VACCINE_FORM, arguments = petArg) { entry ->
        VaccineFormScreen(hiltViewModel(entry), onBackClick = back, onSaved = back)
    }
    composable(Route.DEWORM, arguments = petArg) { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        DewormScreen(viewModel, isGuest, back, onAddClick = {
            navController.navigate(Route.dewormForm(viewModel.petId))
        }, onNeedAccount = onNeedAccount)
    }
    composable(Route.DEWORM_FORM, arguments = petArg) { entry ->
        DewormFormScreen(hiltViewModel(entry), onBackClick = back, onSaved = back)
    }
    composable(Route.WEIGHT, arguments = petArg) { entry ->
        WeightScreen(hiltViewModel(entry), isGuest, onBackClick = back, onNeedAccount = onNeedAccount)
    }
    composable(Route.ALLERGIES, arguments = petArg) { entry ->
        val viewModel: PetCarnetViewModel = hiltViewModel(entry)
        AllergiesScreen(
            viewModel = viewModel,
            isGuest = isGuest,
            onBackClick = back,
            onAddClick = { navController.navigate(Route.allergyForm(viewModel.petId)) },
            onEditClick = { navController.navigate(Route.allergyForm(viewModel.petId, it)) },
            onNeedAccount = onNeedAccount
        )
    }
    composable(
        Route.ALLERGY_FORM,
        arguments =
        petArg +
            navArgument(Route.ARG_ALLERGY_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
    ) { entry ->
        AllergyFormScreen(
            viewModel = hiltViewModel(entry),
            allergyId = entry.arguments?.getString(Route.ARG_ALLERGY_ID),
            onBackClick = back,
            onSaved = back
        )
    }
}

/** Pestanas de la barra inferior. Avisos aun no tiene pantalla (spec 006). */
private fun NavHostController.openTab(tab: OwnerTab) {
    when (tab) {
        OwnerTab.Map -> popBackStack(Route.MAP, inclusive = false)
        OwnerTab.Pets -> if (currentDestination?.route != Route.PETS) {
            navigate(Route.PETS) {
                popUpTo(Route.MAP)
                launchSingleTop = true
            }
        }
        OwnerTab.Profile -> if (currentDestination?.route != Route.HOME) {
            navigate(Route.HOME) {
                popUpTo(Route.MAP)
                launchSingleTop = true
            }
        }
        OwnerTab.Reminders -> if (currentDestination?.route != Route.REMINDERS) {
            navigate(Route.REMINDERS) {
                popUpTo(Route.MAP)
                launchSingleTop = true
            }
        }
    }
}
