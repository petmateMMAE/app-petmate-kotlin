package mx.petmate.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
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
import mx.petmate.app.ui.chat.ChatListScreen
import mx.petmate.app.ui.chat.ChatScreen
import mx.petmate.app.ui.chat.unreadTotal
import mx.petmate.app.ui.home.DeleteAccountScreen
import mx.petmate.app.ui.home.HomeScreen
import mx.petmate.app.ui.home.LegalScreen
import mx.petmate.app.ui.home.ProfileActions
import mx.petmate.app.ui.identity.verification.VerificationScreen
import mx.petmate.app.ui.panel.LocalUnreadMessages

/** Refresca el tablero al abrir el panel y dice si lo que se ve es una copia desactualizada (spec 012). */
@Composable
private fun dashboardIsStale(): Boolean {
    val freshness: DashboardFreshnessViewModel = hiltViewModel()
    val stale by freshness.stale.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { freshness.refresh() }
    return stale
}

/** Modo negocio (el vendedor): Panel, Escanear, Atendidas y Perfil. [onSwitchToOwner] vuelve a "mis mascotas". */
internal fun NavGraphBuilder.businessGraph(
    navController: NavHostController,
    userState: State<User?>,
    onSwitchToOwner: () -> Unit
) {
    val back: () -> Unit = { navController.popBackStack() }
    val bar: @Composable (BusinessTab) -> Unit = { tab ->
        BusinessBottomBar(selected = tab, onTabSelected = { navController.openBusinessTab(it) })
    }
    composable<Route.BizPanel> {
        CompositionLocalProvider(LocalUnreadMessages provides unreadTotal()) {
            BusinessPanelScreen(
                stale = dashboardIsStale(),
                viewModel = hiltViewModel(),
                onEditClick = { navController.navigate(Route.BizEdit) },
                onServicesClick = { navController.navigate(Route.BizServices) },
                onScanClick = { navController.openBusinessTab(BusinessTab.Scanner) },
                onAttendedClick = { navController.openBusinessTab(BusinessTab.Attended) },
                bottomBar = { bar(BusinessTab.Panel) }
            )
        }
    }
    composable<Route.BizScanner> {
        ScannerScreen(
            viewModel = hiltViewModel(),
            bottomBar = { bar(BusinessTab.Scanner) },
            onChatsClick = { navController.navigate(Route.Chats) }
        )
    }
    composable<Route.BizAttended> {
        AttendedScreen(
            viewModel = hiltViewModel(),
            bottomBar = { bar(BusinessTab.Attended) },
            onPetClick = { navController.openBusinessTab(BusinessTab.Scanner) },
            onChatsClick = { navController.navigate(Route.Chats) }
        )
    }
    composable<Route.Chats> {
        ChatListScreen(onBackClick = back, onOpen = { id, pet -> navController.navigate(Route.Chat(id, pet)) })
    }
    composable<Route.Chat> { entry ->
        val route = entry.toRoute<Route.Chat>()
        ChatScreen(route.conversationId, isClosed = false, onClose = back, petName = route.petName)
    }
    composable<Route.BizProfileTab> {
        val user = userState.value ?: return@composable
        HomeScreen(
            isGuest = false,
            userName = user.name,
            userEmail = user.email,
            isAffiliate = true,
            businessMode = true,
            bottomBar = { bar(BusinessTab.Profile) },
            actions = ProfileActions(
                onPrivacyClick = { navController.navigate(Route.Legal) },
                onDeleteAccountClick = { navController.navigate(Route.DeleteAccount) },
                onVerifyEmailClick = { navController.navigate(Route.EmailCode) },
                onSwitchModeClick = onSwitchToOwner
            )
        )
    }
    composable<Route.Legal> { LegalScreen(onBackClick = back, isGuest = false, onCreateAccountClick = {}) }
    composable<Route.DeleteAccount> { DeleteAccountScreen(onBackClick = back) }
    composable<Route.EmailCode> { VerificationScreen(onBackClick = back) }
    composable<Route.BizEdit> {
        BizEditScreen(viewModel = hiltViewModel(), onBackClick = back, onEditLocationClick = {
            navController.navigate(Route.BizLocation)
        })
    }
    composable<Route.BizLocation> { EditLocationScreen(viewModel = hiltViewModel(), onBackClick = back) }
    composable<Route.BizServices> {
        ServicesScreen(
            viewModel = hiltViewModel(),
            onBackClick = back,
            onAddClick = { navController.navigate(Route.BizServiceForm()) },
            onEditClick = { navController.navigate(Route.BizServiceForm(it)) }
        )
    }
    composable<Route.BizServiceForm> { entry ->
        ServiceFormScreen(
            viewModel = hiltViewModel(),
            serviceId = entry.toRoute<Route.BizServiceForm>().serviceId,
            onBackClick = back
        )
    }
}

private fun NavHostController.openBusinessTab(tab: BusinessTab) {
    val route = when (tab) {
        BusinessTab.Panel -> {
            popBackStack<Route.BizPanel>(inclusive = false)
            return
        }
        BusinessTab.Scanner -> Route.BizScanner
        BusinessTab.Attended -> Route.BizAttended
        BusinessTab.Profile -> Route.BizProfileTab
    }
    if (currentDestination?.hasRoute(route::class) == true) return
    navigate(route) {
        popUpTo<Route.BizPanel>()
        launchSingleTop = true
    }
}
