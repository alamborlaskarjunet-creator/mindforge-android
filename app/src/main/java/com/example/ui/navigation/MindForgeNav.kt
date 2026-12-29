package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.MindForgeContainer
import com.example.data.ai.firebaseConfigDiagnostic
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.library.LibraryScreen
import com.example.ui.screens.library.MaterialDetailScreen
import com.example.ui.screens.map.KnowledgeMapScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.screens.progress.ProgressScreen
import com.example.ui.screens.quiz.ForgeQuizScreen
import com.example.ui.screens.search.GlobalSearchScreen
import com.example.ui.screens.tutor.AiTutorScreen
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.KnowledgeMapViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ProgressViewModel
import com.example.ui.viewmodel.QuizPhase
import com.example.ui.viewmodel.QuizViewModel
import com.example.ui.viewmodel.SearchViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.TutorViewModel

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val TUTOR = "tutor"
    const val PROGRESS = "progress"
    const val PROFILE = "profile"
    const val SEARCH = "search"
    const val MATERIAL_DETAIL = "material/{materialId}"
    const val QUIZ = "quiz?materialId={materialId}&showHistory={showHistory}"
    const val KNOWLEDGE_MAP = "knowledgemap?mapId={mapId}"

    fun materialDetail(id: Long) = "material/$id"
    fun quiz(materialId: Long = -1L, showHistory: Boolean = false) =
        "quiz?materialId=$materialId&showHistory=$showHistory"
    fun knowledgeMap(mapId: Long = -1L) = "knowledgemap?mapId=$mapId"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab(Routes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    BottomTab(Routes.LIBRARY, "Library", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook),
    BottomTab(Routes.TUTOR, "AI Tutor", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    BottomTab(Routes.PROGRESS, "Progress", Icons.Rounded.Insights, Icons.Outlined.Insights),
    BottomTab(Routes.PROFILE, "Profile", Icons.Rounded.Person, Icons.Outlined.Person),
)

@Composable
fun MindForgeApp(
    container: MindForgeContainer,
    settingsViewModel: SettingsViewModel,
    hapticsEnabled: Boolean = true,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val isOnline by container.connectivityObserver.isOnline.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val firebaseDiag = remember(context) { firebaseConfigDiagnostic(context) }

    val showChrome = currentRoute in bottomTabs.map { it.route }

    val homeVm: HomeViewModel = viewModel(factory = simpleFactory {
        HomeViewModel(container.repository, container.preferencesStore)
    })
    val libraryVm: LibraryViewModel = viewModel(factory = simpleFactory {
        LibraryViewModel(container.repository)
    })
    val tutorVm: TutorViewModel = viewModel(factory = simpleFactory {
        TutorViewModel(container.repository, container.preferencesStore)
    })
    val quizVm: QuizViewModel = viewModel(factory = simpleFactory {
        QuizViewModel(container.repository)
    })
    val mapVm: KnowledgeMapViewModel = viewModel(factory = simpleFactory {
        KnowledgeMapViewModel(container.repository)
    })
    val progressVm: ProgressViewModel = viewModel(factory = simpleFactory {
        ProgressViewModel(container.repository)
    })
    val searchVm: SearchViewModel = viewModel(factory = simpleFactory {
        SearchViewModel(container.repository)
    })

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.systemBars,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 0.dp,
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                viewModel = homeVm,
                                isOnline = isOnline,
                                onOpenSearch = { navController.navigate(Routes.SEARCH) },
                                onOpenLibrary = { navigateToTab(Routes.LIBRARY) },
                                onOpenMaterial = { id -> navController.navigate(Routes.materialDetail(id)) },
                                onOpenTutor = { navigateToTab(Routes.TUTOR) },
                                onOpenQuiz = { navController.navigate(Routes.quiz()) },
                                onOpenKnowledgeMap = { navController.navigate(Routes.knowledgeMap()) },
                                onOpenProgress = { navigateToTab(Routes.PROGRESS) },
                            )
                        }
                        composable(Routes.SEARCH) {
                            GlobalSearchScreen(
                                viewModel = searchVm,
                                onBack = { navController.popBackStack() },
                                onOpenMaterial = { id -> navController.navigate(Routes.materialDetail(id)) },
                                onOpenTutor = { navigateToTab(Routes.TUTOR) },
                                onOpenQuizHistory = { navController.navigate(Routes.quiz(showHistory = true)) },
                            )
                        }
                        composable(Routes.LIBRARY) {
                            LibraryScreen(
                                viewModel = libraryVm,
                                onOpenMaterial = { id -> navController.navigate(Routes.materialDetail(id)) },
                            )
                        }
                        composable(
                            route = Routes.MATERIAL_DETAIL,
                            arguments = listOf(navArgument("materialId") { type = NavType.LongType }),
                        ) { entry ->
                            val id = entry.arguments?.getLong("materialId") ?: -1L
                            MaterialDetailScreen(
                                materialId = id,
                                viewModel = libraryVm,
                                onBack = { navController.popBackStack() },
                                onStartQuizFromMaterial = { matId -> navController.navigate(Routes.quiz(matId)) },
                                onOpenGeneratedMap = { mapId -> navController.navigate(Routes.knowledgeMap(mapId)) },
                            )
                        }
                        composable(Routes.TUTOR) {
                            AiTutorScreen(
                                viewModel = tutorVm,
                                isOnline = isOnline,
                                hapticsEnabled = hapticsEnabled,
                                firebaseDiagnostic = firebaseDiag,
                            )
                        }
                        composable(
                            route = Routes.QUIZ,
                            arguments = listOf(
                                navArgument("materialId") {
                                    type = NavType.LongType
                                    defaultValue = -1L
                                },
                                navArgument("showHistory") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                },
                            ),
                        ) { entry ->
                            val matId = entry.arguments?.getLong("materialId")?.takeIf { it > 0L }
                            val showHistory = entry.arguments?.getBoolean("showHistory") ?: false
                            ForgeQuizScreen(
                                viewModel = quizVm,
                                initialMaterialId = matId,
                                initialPhase = if (showHistory) QuizPhase.HISTORY else QuizPhase.SETUP,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            route = Routes.KNOWLEDGE_MAP,
                            arguments = listOf(
                                navArgument("mapId") {
                                    type = NavType.LongType
                                    defaultValue = -1L
                                }
                            ),
                        ) { entry ->
                            val mapId = entry.arguments?.getLong("mapId")?.takeIf { it > 0L }
                            KnowledgeMapScreen(
                                viewModel = mapVm,
                                initialMapId = mapId,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(Routes.PROGRESS) {
                            ProgressScreen(viewModel = progressVm)
                        }
                        composable(Routes.PROFILE) {
                            ProfileScreen(viewModel = settingsViewModel)
                        }
                    }
                }
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
@Composable
private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory {
    return remember {
        object : ViewModelProvider.Factory {
            override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
        }
    }
}
