package com.kex.pocket

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.kex.pocket.core.designsystem.components.DataFreshnessIndicator
import com.kex.pocket.core.designsystem.components.EnvironmentSelector
import com.kex.pocket.core.designsystem.components.KexBackground
import com.kex.pocket.core.designsystem.components.NotificationItem
import com.kex.pocket.core.designsystem.theme.KexTheme
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.core.security.BiometricAuthenticator
import com.kex.pocket.feature.actions.ActionsScreen
import com.kex.pocket.feature.agent.AgentScreen
import com.kex.pocket.feature.incidents.IncidentsScreen
import com.kex.pocket.feature.investigations.InvestigationsScreen
import com.kex.pocket.feature.supervision.PerformanceScreen
import com.kex.pocket.feature.supervision.SupervisionScreen
import com.kex.pocket.feature.supervision.TopicsScreen

private enum class KexTab(
    val route: String,
    val baseRoute: String,
    val label: String,
    val icon: ImageVector
) {
    SUPERVISION("supervision", "supervision", "Supervision", Icons.Default.Speed),
    INCIDENTS("incidents?incidentId={incidentId}", "incidents", "Incidents", Icons.Default.Warning),
    AGENT("agent?context={context}", "agent", "Agent IA", Icons.Default.SmartToy),
    INVESTIGATIONS("investigations?taskId={taskId}", "investigations", "Enquêtes", Icons.Default.AccountTree),
    ACTIONS("actions?actionId={actionId}", "actions", "Actions", Icons.AutoMirrored.Filled.Rule)
}

@Composable
fun KexAppRoot(
    isExpandedScreen: Boolean,
    biometricAuthenticator: BiometricAuthenticator,
    onThemeChanged: (Boolean) -> Unit = {},
    viewModel: MainViewModel = hiltViewModel()
) {
    val chrome by viewModel.state.collectAsStateWithLifecycle()

    SideEffect {
        onThemeChanged(chrome.preferences.darkTheme)
    }

    KexTheme(darkTheme = chrome.preferences.darkTheme) {
        val colors = LocalKexColors.current
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: KexTab.SUPERVISION.route
        val currentTab = KexTab.entries.firstOrNull { currentRoute.startsWith(it.baseRoute) } ?: KexTab.SUPERVISION

        var showNotificationsDialog by remember { mutableStateOf(false) }
        var showDemoControlsDialog by remember { mutableStateOf(false) }
        var apiKeyDraft by remember { mutableStateOf("") }

        fun navigateToTab(route: String) {
            // Depuis un écran ouvert par elle, l'onglet Supervision ramène à sa page d'accueil au lieu de restaurer la même.
            if (currentRoute in SUPERVISION_SUB_ROUTES && route == KexTab.SUPERVISION.baseRoute) {
                navController.popBackStack(route, inclusive = false)
                return
            }
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        KexBackground {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    CompactChrome {
                        CockpitTopBar(
                            title = currentTab.label,
                            chrome = chrome,
                            onEnvironmentSelected = viewModel::selectEnvironment,
                            onOpenSettings = { showDemoControlsDialog = true },
                            onOpenNotifications = { showNotificationsDialog = true }
                        )
                    }
                },
                bottomBar = {
                    CompactChrome {
                        NavigationBar(
                            containerColor = colors.surface.copy(alpha = 0.96f),
                            modifier = Modifier
                                .navigationBarsPadding()
                                .height(64.dp)
                        ) {
                            KexTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val badgeCount = when (tab) {
                                    KexTab.INCIDENTS -> chrome.openCriticalIncidentsBadge
                                    KexTab.INVESTIGATIONS -> chrome.runningInvestigationsBadge
                                    KexTab.ACTIONS -> chrome.pendingActionsBadge
                                    else -> 0
                                }
                                val badgeColor = when (tab) {
                                    KexTab.INCIDENTS -> colors.crimson
                                    KexTab.INVESTIGATIONS -> colors.cyan
                                    KexTab.ACTIONS -> colors.amber
                                    else -> colors.cyan
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.baseRoute) },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (badgeCount > 0) {
                                                    Badge(containerColor = badgeColor, contentColor = colors.onAccent) {
                                                        Text("$badgeCount")
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.cyan,
                                        selectedTextColor = colors.cyan,
                                        unselectedIconColor = colors.onSurfaceSecondary,
                                        unselectedTextColor = colors.onSurfaceSecondary,
                                        indicatorColor = colors.cyan.copy(alpha = 0.16f)
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = KexTab.SUPERVISION.baseRoute
                    ) {
                        composable(route = KexTab.SUPERVISION.baseRoute) {
                            SupervisionScreen(
                                onOpenIncident = { id -> navController.navigate("incidents?incidentId=$id") },
                                onOpenIncidents = { navigateToTab(KexTab.INCIDENTS.baseRoute) },
                                onOpenActions = { navigateToTab(KexTab.ACTIONS.baseRoute) },
                                onOpenTopics = { navController.navigate(TOPICS_ROUTE) { launchSingleTop = true } },
                                onOpenPerformance = { navController.navigate(PERFORMANCE_ROUTE) { launchSingleTop = true } }
                            )
                        }

                        composable(route = PERFORMANCE_ROUTE) {
                            PerformanceScreen(onBack = { navController.popBackStack() })
                        }

                        composable(route = TOPICS_ROUTE) {
                            TopicsScreen(onBack = { navController.popBackStack() })
                        }

                        composable(
                            route = KexTab.INCIDENTS.route,
                            arguments = listOf(navArgument("incidentId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                            deepLinks = listOf(navDeepLink { uriPattern = "kex://incident/{incidentId}?env={env}" })
                        ) { entry ->
                            IncidentsScreen(
                                isExpandedScreen = isExpandedScreen,
                                initialIncidentId = entry.arguments?.getString("incidentId"),
                                onOpenInvestigation = { id -> navController.navigate("investigations?taskId=$id") },
                                onOpenActions = { navigateToTab(KexTab.ACTIONS.baseRoute) },
                                onAskAgent = { id -> navController.navigate("agent?context=$id") }
                            )
                        }

                        composable(
                            route = KexTab.AGENT.route,
                            arguments = listOf(navArgument("context") { type = NavType.StringType; nullable = true; defaultValue = null }),
                            deepLinks = listOf(navDeepLink { uriPattern = "kex://agent?context={context}" })
                        ) { entry ->
                            AgentScreen(
                                initialContextEntityId = entry.arguments?.getString("context"),
                                onOpenAction = { id -> navController.navigate("actions?actionId=$id") }
                            )
                        }

                        composable(
                            route = KexTab.INVESTIGATIONS.route,
                            arguments = listOf(navArgument("taskId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                            deepLinks = listOf(navDeepLink { uriPattern = "kex://investigation/{taskId}?env={env}" })
                        ) { entry ->
                            InvestigationsScreen(
                                isExpandedScreen = isExpandedScreen,
                                initialInvestigationId = entry.arguments?.getString("taskId"),
                                onOpenAction = { id -> navController.navigate("actions?actionId=$id") }
                            )
                        }

                        composable(
                            route = KexTab.ACTIONS.route,
                            arguments = listOf(navArgument("actionId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                            deepLinks = listOf(navDeepLink { uriPattern = "kex://action/{actionId}?env={env}" })
                        ) {
                            ActionsScreen(biometricAuthenticator = biometricAuthenticator)
                        }
                    }
                }
            }
        }

        // Notification Center Dialog
        if (showNotificationsDialog) {
            AlertDialog(
                onDismissRequest = { showNotificationsDialog = false },
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Centre de notifications")
                        TextButton(onClick = viewModel::markAllNotificationsRead) {
                            Text("Tout lire", color = colors.cyan)
                        }
                    }
                },
                text = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(chrome.notifications, key = { it.id }) { notif ->
                            NotificationItem(
                                entry = notif,
                                onClick = {
                                    viewModel.markNotificationRead(notif.id)
                                    showNotificationsDialog = false
                                    when {
                                        notif.deepLink.startsWith("kex://incident/") -> {
                                            val id = notif.deepLink.substringAfter("kex://incident/").substringBefore("?")
                                            navController.navigate("incidents?incidentId=$id")
                                        }
                                        notif.deepLink.startsWith("kex://action/") -> {
                                            val id = notif.deepLink.substringAfter("kex://action/").substringBefore("?")
                                            navController.navigate("actions?actionId=$id")
                                        }
                                        notif.deepLink.startsWith("kex://investigation/") -> {
                                            val id = notif.deepLink.substringAfter("kex://investigation/").substringBefore("?")
                                            navController.navigate("investigations?taskId=$id")
                                        }
                                    }
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showNotificationsDialog = false }) { Text("Fermer") }
                }
            )
        }

        // Demo / Diagnostic Control Panel (tap on the freshness badge)
        if (showDemoControlsDialog) {
            AlertDialog(
                onDismissRequest = { showDemoControlsDialog = false },
                title = { Text("Réglages et démo") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Thème sombre", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = chrome.preferences.darkTheme,
                                onCheckedChange = viewModel::toggleTheme
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Simuler le mode hors ligne", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = chrome.preferences.simulatedOffline,
                                onCheckedChange = viewModel::toggleOfflineSimulation
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        // Clé d'API Kex-anHarness (ou jeton OIDC) : chiffrée dans le Keystore, jamais réaffichée.
                        Text("Clé d'API Kex-anHarness", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text("Bearer") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                            )
                            TextButton(
                                enabled = apiKeyDraft.isNotBlank(),
                                onClick = {
                                    viewModel.saveApiKey(apiKeyDraft)
                                    apiKeyDraft = ""
                                }
                            ) { Text("Enregistrer", color = colors.cyan) }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Rôle RBAC simulé", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(UserRole.SRE_ADMIN, UserRole.VIEWER).forEach { role ->
                                TextButton(onClick = { viewModel.selectRole(role) }) {
                                    Text(
                                        text = if (chrome.preferences.userRole == role) "● ${role.displayName}" else role.displayName,
                                        color = if (chrome.preferences.userRole == role) colors.cyan else colors.onSurfaceSecondary
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDemoControlsDialog = false }) { Text("Fermer") }
                }
            )
        }
    }
}

/**
 * L'en-tête et la navigation ont une hauteur fixe et répètent des icônes : agrandi, leur texte serait
 * coupé ou se chevaucherait à 360 dp. Le contenu des écrans, lui, suit le réglage du téléphone sans limite.
 */
@Composable
private fun CompactChrome(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_CHROME_FONT_SCALE)),
        content = content
    )
}

private const val MAX_CHROME_FONT_SCALE = 1f
private const val TOPICS_ROUTE = "supervision/topics"
private const val PERFORMANCE_ROUTE = "supervision/performance"
private val SUPERVISION_SUB_ROUTES = setOf(TOPICS_ROUTE, PERFORMANCE_ROUTE)

/** Une seule ligne : titre, environnement, fraîcheur et notifications, pour laisser l'écran aux données. */
@Composable
private fun CockpitTopBar(
    title: String,
    chrome: AppChromeState,
    onEnvironmentSelected: (KexEnvironment) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    val colors = LocalKexColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 12.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurfacePrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
        EnvironmentSelector(
            currentEnvironment = chrome.preferences.environment,
            onEnvironmentSelected = onEnvironmentSelected
        )
        DataFreshnessIndicator(
            connectionState = chrome.connectionState,
            label = chrome.freshnessLabel,
            isStale = chrome.isStale,
            onClick = onOpenSettings
        )
        IconButton(onClick = onOpenNotifications) {
            BadgedBox(
                badge = {
                    if (chrome.unreadNotificationsCount > 0) {
                        Badge(containerColor = colors.crimson, contentColor = colors.onAccent) {
                            Text("${chrome.unreadNotificationsCount}")
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "Notifications",
                    tint = colors.onSurfacePrimary
                )
            }
        }
    }
}
