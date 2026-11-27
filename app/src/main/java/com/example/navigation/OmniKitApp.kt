package com.example.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.R
import com.example.core.catalog.ToolCatalog
import com.example.core.model.ToolCategoryId
import com.example.core.model.ToolDefinition
import com.example.feature.calculator.CalculatorToolsScreen
import com.example.feature.categories.CategoryToolsScreen
import com.example.feature.favorites.FavoritesScreen
import com.example.feature.favorites.FavoritesViewModel
import com.example.feature.files.FileManagerProcessor
import com.example.feature.files.FileViewerScreen
import com.example.feature.files.FilesScreen
import com.example.feature.files.FilesViewModel
import com.example.feature.history.HistoryScreen
import com.example.feature.history.HistoryViewModel
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.image.ImageProcessor
import com.example.feature.image.ImageToolScreen
import com.example.feature.image.ImageViewModel
import com.example.feature.organizer.NoteEditorScreen
import com.example.feature.organizer.OrganizerHubScreen
import com.example.feature.organizer.OrganizerViewModel
import com.example.feature.pdf.PdfProcessor
import com.example.feature.pdf.PdfToolScreen
import com.example.feature.pdf.PdfViewModel
import com.example.feature.qr.QrProcessor
import com.example.feature.qr.QrToolScreen
import com.example.feature.scanner.DocumentScanProcessor
import com.example.feature.scanner.DocumentScannerScreen
import com.example.feature.scanner.ScannerViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel
import com.example.feature.signature.SignatureMakerScreen
import com.example.feature.signature.SignatureViewModel
import com.example.feature.text.TextToolScreen
import com.example.feature.zip.ZipProcessor
import com.example.feature.zip.ZipToolScreen

object OmniRoutes {
    const val HOME = "home"
    const val FILES = "files"
    const val HISTORY = "history"
    const val FAVORITES = "favorites"
    const val SETTINGS = "settings"
    const val CATEGORY = "category/{categoryId}"
    const val TOOL = "tool/{toolId}"
    const val NOTE_EDITOR = "note_editor"
    const val VIEWER = "viewer?uri={uri}&name={name}&mime={mime}"

    fun categoryRoute(categoryId: ToolCategoryId): String = "category/${categoryId.name}"
    fun toolRoute(toolId: String): String = "tool/$toolId"
    fun viewerRoute(uri: Uri, name: String, mime: String): String =
        "viewer?uri=${Uri.encode(uri.toString())}&name=${Uri.encode(name)}&mime=${Uri.encode(mime)}"
}

enum class MainNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(OmniRoutes.HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    FILES(OmniRoutes.FILES, R.string.nav_files, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
    HISTORY(OmniRoutes.HISTORY, R.string.nav_history, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
    FAVORITES(OmniRoutes.FAVORITES, R.string.nav_favorites, Icons.Filled.Star, Icons.Outlined.StarOutline, "nav_favorites"),
    SETTINGS(OmniRoutes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
}

@Composable
fun OmniKitApp(
    appContainer: AppContainer,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val showTopLevelNav = MainNavTab.entries.any { it.route == currentRoute }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openToolDestination: (ToolDefinition) -> Unit = { tool ->
        if (tool.id == "file_browse") {
            navigateToTab(OmniRoutes.FILES)
        } else {
            navController.navigate(OmniRoutes.toolRoute(tool.id))
        }
    }

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(appContainer.toolboxRepository),
    )
    val filesViewModel: FilesViewModel = viewModel(
        factory = FilesViewModel.Factory(
            processor = remember { FileManagerProcessor(context) },
            storageHelper = appContainer.storageHelper,
            repository = appContainer.toolboxRepository,
        ),
    )
    val historyViewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.Factory(appContainer.toolboxRepository),
    )
    val favoritesViewModel: FavoritesViewModel = viewModel(
        factory = FavoritesViewModel.Factory(appContainer.toolboxRepository),
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            settingsRepository = appContainer.settingsRepository,
            toolboxRepository = appContainer.toolboxRepository,
        ),
    )
    val pdfViewModel: PdfViewModel = viewModel(
        factory = PdfViewModel.Factory(
            processor = remember { PdfProcessor(context, appContainer.storageHelper) },
            storageHelper = appContainer.storageHelper,
            settingsRepository = appContainer.settingsRepository,
            toolboxRepository = appContainer.toolboxRepository,
            signatureRepository = appContainer.signatureRepository,
        ),
    )
    val signatureViewModel: SignatureViewModel = viewModel(
        factory = SignatureViewModel.Factory(
            repository = appContainer.signatureRepository,
            storageHelper = appContainer.storageHelper,
            toolboxRepository = appContainer.toolboxRepository,
        ),
    )
    val organizerViewModel: OrganizerViewModel = viewModel(
        factory = OrganizerViewModel.Factory(
            context = context,
            repository = appContainer.organizerRepository,
            storageHelper = appContainer.storageHelper,
            toolboxRepository = appContainer.toolboxRepository,
        ),
    )
    val imageViewModel: ImageViewModel = viewModel(
        factory = ImageViewModel.Factory(
            processor = remember { ImageProcessor(context, appContainer.storageHelper) },
            storageHelper = appContainer.storageHelper,
            settingsRepository = appContainer.settingsRepository,
            toolboxRepository = appContainer.toolboxRepository,
        ),
    )
    val scannerViewModel: ScannerViewModel = viewModel(
        factory = ScannerViewModel.Factory(
            processor = remember { DocumentScanProcessor(context, appContainer.storageHelper) },
            storageHelper = appContainer.storageHelper,
            settingsRepository = appContainer.settingsRepository,
            toolboxRepository = appContainer.toolboxRepository,
        ),
    )
    val zipProcessor = remember { ZipProcessor(context, appContainer.storageHelper) }
    val qrProcessor = remember { QrProcessor(context) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        MainNavTab.entries.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        MainNavTab.entries.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = OmniRoutes.HOME,
                        enterTransition = { fadeIn(animationSpec = tween(220)) },
                        exitTransition = { fadeOut(animationSpec = tween(180)) },
                    ) {
                        composable(OmniRoutes.HOME) {
                            HomeScreen(
                                viewModel = homeViewModel,
                                onOpenTool = openToolDestination,
                                onOpenCategory = { categoryId ->
                                    if (categoryId == ToolCategoryId.FILES) {
                                        navigateToTab(OmniRoutes.FILES)
                                    } else {
                                        navController.navigate(OmniRoutes.categoryRoute(categoryId))
                                    }
                                },
                                onOpenFilesTab = { navigateToTab(OmniRoutes.FILES) },
                                onOpenHistoryTab = { navigateToTab(OmniRoutes.HISTORY) },
                                onOpenFavoritesTab = { navigateToTab(OmniRoutes.FAVORITES) },
                            )
                        }

                        composable(OmniRoutes.FILES) {
                            FilesScreen(
                                viewModel = filesViewModel,
                                storageHelper = appContainer.storageHelper,
                                snackbarHostState = snackbarHostState,
                                onOpenViewer = { uri, name, mime ->
                                    navController.navigate(OmniRoutes.viewerRoute(uri, name, mime))
                                },
                            )
                        }

                        composable(OmniRoutes.HISTORY) {
                            HistoryScreen(viewModel = historyViewModel)
                        }

                        composable(OmniRoutes.FAVORITES) {
                            FavoritesScreen(
                                viewModel = favoritesViewModel,
                                onOpenTool = openToolDestination,
                            )
                        }

                        composable(OmniRoutes.SETTINGS) {
                            SettingsScreen(
                                viewModel = settingsViewModel,
                                snackbarHostState = snackbarHostState,
                            )
                        }

                        composable(
                            route = OmniRoutes.CATEGORY,
                            arguments = listOf(navArgument("categoryId") { type = NavType.StringType }),
                            enterTransition = {
                                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(240))
                            },
                            exitTransition = {
                                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(220))
                            },
                        ) { entry ->
                            val rawId = entry.arguments?.getString("categoryId")
                            val categoryId = ToolCategoryId.entries.firstOrNull { it.name == rawId }
                                ?: ToolCategoryId.PDF
                            val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                            CategoryToolsScreen(
                                categoryId = categoryId,
                                favoriteIds = homeState.favoriteToolIds,
                                onBack = { navController.popBackStack() },
                                onOpenTool = { tool ->
                                    homeViewModel.recordToolOpened(tool.id)
                                    openToolDestination(tool)
                                },
                                onToggleFavorite = { toolId ->
                                    homeViewModel.toggleFavorite(toolId)
                                },
                            )
                        }

                        composable(
                            route = OmniRoutes.TOOL,
                            arguments = listOf(navArgument("toolId") { type = NavType.StringType }),
                            enterTransition = {
                                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(240))
                            },
                            exitTransition = {
                                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(220))
                            },
                        ) { entry ->
                            val toolId = entry.arguments?.getString("toolId").orEmpty()
                            val tool = ToolCatalog.toolById(toolId)
                            val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                            val isFav = toolId in homeState.favoriteToolIds
                            val onFav = { homeViewModel.toggleFavorite(toolId) }
                            val onBack: () -> Unit = { navController.popBackStack() }

                            when (tool?.categoryId) {
                                ToolCategoryId.PDF -> {
                                    if (toolId == "signature_maker") {
                                        SignatureMakerScreen(
                                            viewModel = signatureViewModel,
                                            isFavorite = isFav,
                                            onToggleFavorite = onFav,
                                            onBack = onBack,
                                        )
                                    } else {
                                        PdfToolScreen(
                                            toolId = toolId,
                                            viewModel = pdfViewModel,
                                            storageHelper = appContainer.storageHelper,
                                            isFavorite = isFav,
                                            onToggleFavorite = onFav,
                                            onBack = onBack,
                                        )
                                    }
                                }

                                ToolCategoryId.IMAGE -> ImageToolScreen(
                                    toolId = toolId,
                                    viewModel = imageViewModel,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onBack = onBack,
                                )

                                ToolCategoryId.SCANNER -> DocumentScannerScreen(
                                    viewModel = scannerViewModel,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onBack = onBack,
                                )

                                ToolCategoryId.ZIP -> ZipToolScreen(
                                    toolId = toolId,
                                    processor = zipProcessor,
                                    storageHelper = appContainer.storageHelper,
                                    settingsRepository = appContainer.settingsRepository,
                                    toolboxRepository = appContainer.toolboxRepository,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onBack = onBack,
                                )

                                ToolCategoryId.QR -> QrToolScreen(
                                    toolId = toolId,
                                    processor = qrProcessor,
                                    storageHelper = appContainer.storageHelper,
                                    settingsRepository = appContainer.settingsRepository,
                                    toolboxRepository = appContainer.toolboxRepository,
                                    snackbarHostState = snackbarHostState,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onBack = onBack,
                                )

                                ToolCategoryId.TEXT -> TextToolScreen(
                                    storageHelper = appContainer.storageHelper,
                                    toolboxRepository = appContainer.toolboxRepository,
                                    snackbarHostState = snackbarHostState,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onBack = onBack,
                                )

                                ToolCategoryId.CALCULATOR -> CalculatorToolsScreen(
                                    toolId = toolId,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onBack = onBack,
                                )

                                ToolCategoryId.NOTES -> OrganizerHubScreen(
                                    toolId = toolId,
                                    viewModel = organizerViewModel,
                                    isFavorite = isFav,
                                    onToggleFavorite = onFav,
                                    onOpenNoteEditor = { navController.navigate(OmniRoutes.NOTE_EDITOR) },
                                    onBack = onBack,
                                )

                                ToolCategoryId.FILES, null -> FilesScreen(
                                    viewModel = filesViewModel,
                                    storageHelper = appContainer.storageHelper,
                                    snackbarHostState = snackbarHostState,
                                    onOpenViewer = { uri, name, mime ->
                                        navController.navigate(OmniRoutes.viewerRoute(uri, name, mime))
                                    },
                                )
                            }
                        }

                        composable(
                            route = OmniRoutes.NOTE_EDITOR,
                            enterTransition = {
                                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(240))
                            },
                            exitTransition = {
                                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(220))
                            },
                        ) {
                            NoteEditorScreen(
                                viewModel = organizerViewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(
                            route = OmniRoutes.VIEWER,
                            arguments = listOf(
                                navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                                navArgument("name") { type = NavType.StringType; defaultValue = "File" },
                                navArgument("mime") { type = NavType.StringType; defaultValue = "*/*" },
                            ),
                        ) { entry ->
                            val rawUri = entry.arguments?.getString("uri").orEmpty()
                            val name = entry.arguments?.getString("name").orEmpty().ifBlank { "File" }
                            val mime = entry.arguments?.getString("mime").orEmpty().ifBlank { "*/*" }
                            FileViewerScreen(
                                uri = Uri.parse(rawUri),
                                displayName = name,
                                mimeType = mime,
                                storageHelper = appContainer.storageHelper,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
