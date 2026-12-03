package mx.petmate.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import mx.petmate.app.domain.model.User
import mx.petmate.app.ui.business.AttendedScreen
import mx.petmate.app.ui.business.BizEditScreen
import mx.petmate.app.ui.business.BusinessBottomBar
import mx.petmate.app.ui.business.BusinessPanelScreen
import mx.petmate.app.ui.business.BusinessTab
import mx.petmate.app.ui.business.DashboardFreshnessViewModel
import mx.petmate.app.ui.business.EditLocationScreen
import mx.petmate.app.ui.business.ScannerScreen
import mx.petmate.app.ui.business.ServiceFormScreen
import mx.petmate.app.ui.business.ServicesScreen
import mx.petmate.app.ui.chat.unreadTotal
import mx.petmate.app.ui.home.DeleteAccountScreen
import mx.petmate.app.ui.home.HomeScreen
import mx.petmate.app.ui.home.LegalScreen
import mx.petmate.app.ui.home.ProfileActions
import mx.petmate.app.ui.identity.verification.VerificationScreen
import mx.petmate.app.ui.panel.LocalUnreadMessages

/**
 * Modo negocio (el vendedor): Panel, Escanear, Atendidas y Perfil.
 * Desde Perfil o el panel se regresa a "mis mascotas" con [onSwitchToOwner].
 */
@Composable
fun BusinessGraph(user: User, onSwitchToOwner: () -> Unit, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val back: () -> Unit = { navController.popBackStack() }
    val bar: @Composable (
        BusinessTab
    ) -> Unit = { tab -> BusinessBottomBar(selected = tab, onTabSelected = { navController.openBusinessTab(it) }) }

    Column(modifier = modifier.fillMaxSize()) {
        ModeSwitcher(onSwitchToOwner = onSwitchToOwner, unread = unreadTotal())
        BusinessHost(
            navController,
            user,
            onSwitchToOwner,
            back,
            bar,
            Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)
        )
    }
}

/** Refresca el tablero al abrir el panel y dice si lo que se ve es una copia desactualizada (spec 012). */
@Composable
private fun dashboardIsStale(): Boolean {
    val freshness: DashboardFreshnessViewModel = hiltViewModel()
    val stale by freshness.stale.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { freshness.refresh() }
    return stale
}

@Composable
private fun BusinessHost(
    navController: NavHostController,
    user: User,
    onSwitchToOwner: () -> Unit,
    back: () -> Unit,
    bar: @Composable (BusinessTab) -> Unit,
    modifier: Modifier
) {
    NavHost(navController = navController, startDestination = Route.BIZ_PANEL, modifier = modifier) {
        composable(Route.BIZ_PANEL) {
            CompositionLocalProvider(LocalUnreadMessages provides unreadTotal()) {
                BusinessPanelScreen(
                    stale = dashboardIsStale(),
                    viewModel = hiltViewModel(),
                    onEditClick = { navController.navigate(Route.BIZ_EDIT) },
                    onServicesClick = { navController.navigate(Route.BIZ_SERVICES) },
                    onScanClick = { navController.openBusinessTab(BusinessTab.Scanner) },
                    onAttendedClick = { navController.openBusinessTab(BusinessTab.Attended) },
                    bottomBar = { bar(BusinessTab.Panel) }
                )
            }
        }
        composable(Route.BIZ_SCANNER) {
            ScannerScreen(viewModel = hiltViewModel(), bottomBar = { bar(BusinessTab.Scanner) })
        }
        composable(Route.BIZ_ATTENDED) {
            AttendedScreen(
                viewModel = hiltViewModel(),
                bottomBar = { bar(BusinessTab.Attended) },
                onPetClick = { navController.openBusinessTab(BusinessTab.Scanner) }
            )
        }
        composable(Route.BIZ_PROFILE_TAB) {
            HomeScreen(
                isGuest = false,
                userName = user.name,
                userEmail = user.email,
                isAffiliate = true,
                businessMode = true,
                bottomBar = { bar(BusinessTab.Profile) },
                actions = ProfileActions(
                    onPrivacyClick = { navController.navigate(Route.LEGAL) },
                    onDeleteAccountClick = { navController.navigate(Route.DELETE_ACCOUNT) },
                    onVerifyEmailClick = { navController.navigate(Route.EMAIL_CODE) },
                    onSwitchModeClick = onSwitchToOwner
                )
            )
        }
        composable(Route.LEGAL) { LegalScreen(onBackClick = back, isGuest = false, onCreateAccountClick = {}) }
        composable(Route.DELETE_ACCOUNT) { DeleteAccountScreen(onBackClick = back) }
        composable(Route.EMAIL_CODE) { VerificationScreen(onBackClick = back) }
        composable(Route.BIZ_EDIT) {
            BizEditScreen(viewModel = hiltViewModel(), onBackClick = back, onEditLocationClick = {
                navController.navigate(Route.BIZ_LOCATION)
            })
        }
        composable(Route.BIZ_LOCATION) { EditLocationScreen(viewModel = hiltViewModel(), onBackClick = back) }
        composable(Route.BIZ_SERVICES) {
            ServicesScreen(
                viewModel = hiltViewModel(),
                onBackClick = back,
                onAddClick = { navController.navigate(Route.serviceForm()) },
                onEditClick = { navController.navigate(Route.serviceForm(it)) }
            )
        }
        composable(
            Route.BIZ_SERVICE_FORM,
            arguments = listOf(
                navArgument(Route.ARG_SERVICE_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue =
                        null
                }
            )
        ) { entry ->
            ServiceFormScreen(
                viewModel = hiltViewModel(),
                serviceId = entry.arguments?.getString(Route.ARG_SERVICE_ID),
                onBackClick = back
            )
        }
    }
}

private fun NavHostController.openBusinessTab(tab: BusinessTab) {
    val route = when (tab) {
        BusinessTab.Panel -> {
            popBackStack(Route.BIZ_PANEL, inclusive = false)
            return
        }
        BusinessTab.Scanner -> Route.BIZ_SCANNER
        BusinessTab.Attended -> Route.BIZ_ATTENDED
        BusinessTab.Profile -> Route.BIZ_PROFILE_TAB
    }
    if (currentDestination?.route == route) return
    navigate(route) {
        popUpTo(Route.BIZ_PANEL)
        launchSingleTop = true
    }
}
