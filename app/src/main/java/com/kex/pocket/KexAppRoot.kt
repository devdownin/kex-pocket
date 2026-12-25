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
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.automirrored.filled.Rule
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.kex.pocket.core.designsystem.components.CosmicGridBackground
import com.kex.pocket.core.designsystem.components.DataFreshnessIndicator
import com.kex.pocket.core.designsystem.components.EnvironmentSelector
import com.kex.pocket.core.designsystem.components.NotificationItem
import com.kex.pocket.core.designsystem.theme.KexTheme
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.core.security.BiometricAuthenticator
import com.kex.pocket.feature.actions.ActionsScreen
import com.kex.pocket.feature.agent.AgentScreen
import com.kex.pocket.feature.incidents.IncidentsScreen
import com.kex.pocket.feature.investigations.InvestigationsScreen
import com.kex.pocket.feature.supervision.SupervisionScreen

private enum class KexTab(
    val route: String,
    val baseRoute: String,
    val label: String,
    val topTitle: String,
    val icon: ImageVector
) {
    SUPERVISION("supervision", "supervision", "Supervision", "SUPERVISION", Icons.Default.Speed),
    INCIDENTS("incidents?incidentId={incidentId}", "incidents", "Incidents", "INCIDENTS", Icons.Default.Warning),
    AGENT("agent?context={context}", "agent", "Agent IA", "AGENT IA", Icons.Default.SmartToy),
    INVESTIGATIONS("investigations?taskId={taskId}", "investigations", "Invest.", "INVESTIGATIONS", Icons.Default.AccountTree),
    ACTIONS("actions?actionId={actionId}", "actions", "Actions", "ACTIONS", Icons.AutoMirrored.Filled.Rule)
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
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        CosmicGridBackground {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentTab.topTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onSurfacePrimary
                            )
                            IconButton(onClick = { showNotificationsDialog = true }) {
                                BadgedBox(
                                    badge = {
                                        if (chrome.unreadNotificationsCount > 0) {
                                            Badge(containerColor = colors.crimson) {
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EnvironmentSelector(
                                currentEnvironment = chrome.preferences.environment,
                                onEnvironmentSelected = viewModel::selectEnvironment
                            )
                            DataFreshnessIndicator(
                                connectionState = chrome.connectionState,
                                label = chrome.freshnessLabel,
                                isStale = chrome.isStale,
                                onClick = { showDemoControlsDialog = true }
                            )
                        }
                    }
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = colors.surface.copy(alpha = 0.96f),
                        modifier = Modifier.navigationBarsPadding()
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
                                                Badge(containerColor = badgeColor) {
                                                    Text("$badgeCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label, maxLines = 1) },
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
                                onOpenInvestigation = { id -> navController.navigate("investigations?taskId=$id") },
                                onOpenActions = { navigateToTab(KexTab.ACTIONS.baseRoute) }
                            )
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
                title = { Text("Contrôles Cockpit & Démo") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Thème Sombre Cosmic", style = MaterialTheme.typography.bodyMedium)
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
                            Text("Simuler mode Hors Ligne / Cache", style = MaterialTheme.typography.bodyMedium)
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
