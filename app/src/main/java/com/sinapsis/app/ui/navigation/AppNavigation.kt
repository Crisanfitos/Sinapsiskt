package com.sinapsis.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sinapsis.app.ui.screens.HomeScreen
import com.sinapsis.app.ui.screens.RecordScreen
import com.sinapsis.app.ui.screens.RecordingDetailScreen
import com.sinapsis.app.ui.screens.SettingsScreen
import com.sinapsis.app.ui.screens.TaskQueueScreen
import com.sinapsis.app.ui.theme.SinapsisColors

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Record : Screen("record")
    data object TaskQueue : Screen("task_queue")
    data object Settings : Screen("settings")
    data object RecordingDetail : Screen("recording/{id}") {
        fun createRoute(id: Long) = "recording/$id"
    }
}

data class BottomNavItem(
    val screen: Screen,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(Screen.Home, "Inicio", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavItem(Screen.Record, "Grabar", Icons.Filled.Mic, Icons.Outlined.Mic),
    BottomNavItem(Screen.TaskQueue, "Tareas", Icons.Filled.List, Icons.Outlined.List),
    BottomNavItem(Screen.Settings, "Ajustes", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val showBottomBar = bottomNavItems.any { item ->
        currentDestination?.hierarchy?.any { it.route == item.screen.route } == true
    }

    Scaffold(
        containerColor = SinapsisColors.Background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = SinapsisColors.Surface,
                    contentColor = SinapsisColors.TextPrimary
                ) {
                    bottomNavItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == item.screen.route
                        } == true

                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SinapsisColors.Primary,
                                selectedTextColor = SinapsisColors.Primary,
                                unselectedIconColor = SinapsisColors.TextTertiary,
                                unselectedTextColor = SinapsisColors.TextTertiary,
                                indicatorColor = SinapsisColors.Primary.copy(alpha = 0.12f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onNavigateToRecord = {
                        navController.navigate(Screen.Record.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToDetail = { id ->
                        navController.navigate(Screen.RecordingDetail.createRoute(id))
                    }
                )
            }

            composable(Screen.Record.route) {
                RecordScreen(
                    onRecordingSaved = { id ->
                        navController.navigate(Screen.RecordingDetail.createRoute(id)) {
                            popUpTo(Screen.Home.route)
                        }
                    }
                )
            }

            composable(Screen.TaskQueue.route) {
                TaskQueueScreen()
            }

            composable(Screen.Settings.route) {
                SettingsScreen()
            }

            composable(
                route = Screen.RecordingDetail.route,
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { backStackEntry ->
                val id = backStackEntry.arguments?.getLong("id") ?: return@composable
                RecordingDetailScreen(
                    recordingId = id,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
