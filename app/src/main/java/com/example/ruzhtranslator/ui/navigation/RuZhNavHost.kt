package com.example.ruzhtranslator.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ruzhtranslator.AppContainer
import com.example.ruzhtranslator.feature.diagnostics.DiagnosticsScreen
import com.example.ruzhtranslator.feature.diagnostics.DiagnosticsViewModel
import com.example.ruzhtranslator.feature.history.HistoryScreen
import com.example.ruzhtranslator.feature.history.HistoryViewModel
import com.example.ruzhtranslator.feature.modelmanager.ModelManagerScreen
import com.example.ruzhtranslator.feature.modelmanager.ModelManagerViewModel
import com.example.ruzhtranslator.feature.screen.ScreenTranslationScreen
import com.example.ruzhtranslator.feature.screen.ScreenTranslationViewModel
import com.example.ruzhtranslator.feature.settings.SettingsScreen
import com.example.ruzhtranslator.feature.settings.SettingsViewModel
import com.example.ruzhtranslator.feature.text.TextTranslationScreen
import com.example.ruzhtranslator.feature.text.TextTranslationViewModel
import com.example.ruzhtranslator.feature.voice.DialogueTranslationScreen
import com.example.ruzhtranslator.feature.voice.DialogueTranslationViewModel

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Text : Screen("text", "Текст", Icons.Default.Translate)
    object Voice : Screen("voice", "Диалог", Icons.Default.RecordVoiceOver)
    object ScreenCapture : Screen("screen", "Экран", Icons.Default.Screenshot)
    object Models : Screen("models", "Модели", Icons.Default.Download)
    object Settings : Screen("settings", "Настройки", Icons.Default.Settings)
    object History : Screen("history", "История", Icons.Default.History)
    object Diagnostics : Screen("diagnostics", "Диагностика", Icons.Default.Build)
}

val bottomNavItems = listOf(
    Screen.Text,
    Screen.Voice,
    Screen.ScreenCapture,
    Screen.Models,
    Screen.Settings
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuZhNavHost(
    appContainer: AppContainer,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = bottomNavItems.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon, contentDescription = screen.title) },
                            label = {
                                Text(
                                    text = screen.title,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 11.sp
                                )
                            },
                            selected = currentRoute == screen.route,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Text.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Text.route) {
                val vm: TextTranslationViewModel = viewModel(
                    factory = TextTranslationViewModel.Factory(
                        appContainer.translationRouter,
                        appContainer.settingsRepository,
                        appContainer.translationHistoryRepository,
                        appContainer.ttsRouter
                    )
                )
                TextTranslationScreen(
                    viewModel = vm,
                    onNavigateToHistory = { navController.navigate(Screen.History.route) }
                )
            }

            composable(Screen.Voice.route) {
                val vm: DialogueTranslationViewModel = viewModel(
                    factory = DialogueTranslationViewModel.Factory(
                        appContainer.voiceTranslationCoordinator
                    )
                )
                DialogueTranslationScreen(viewModel = vm)
            }

            composable(Screen.ScreenCapture.route) {
                val vm: ScreenTranslationViewModel = viewModel(
                    factory = ScreenTranslationViewModel.Factory(
                        appContainer.screenTranslationCoordinator
                    )
                )
                ScreenTranslationScreen(viewModel = vm)
            }

            composable(Screen.Models.route) {
                val vm: ModelManagerViewModel = viewModel(
                    factory = ModelManagerViewModel.Factory(
                        appContainer.modelManager
                    )
                )
                ModelManagerScreen(viewModel = vm)
            }

            composable(Screen.Settings.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        appContainer.settingsRepository,
                        appContainer.onlineTranslationEngine
                    )
                )
                SettingsScreen(
                    viewModel = vm,
                    onNavigateToDiagnostics = { navController.navigate(Screen.Diagnostics.route) }
                )
            }

            composable(Screen.History.route) {
                val vm: HistoryViewModel = viewModel(
                    factory = HistoryViewModel.Factory(
                        appContainer.translationHistoryRepository
                    )
                )
                HistoryScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Diagnostics.route) {
                val vm: DiagnosticsViewModel = viewModel(
                    factory = DiagnosticsViewModel.Factory(
                        appContainer.localTranslationEngine,
                        appContainer.onlineTranslationEngine
                    )
                )
                DiagnosticsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
