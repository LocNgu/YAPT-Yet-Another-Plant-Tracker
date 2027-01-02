package com.yapt.planttracker.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yapt.planttracker.BuildConfig
import com.yapt.planttracker.R
import com.yapt.planttracker.YaptApplication
import com.yapt.planttracker.data.preferences.SettingsKeys
import com.yapt.planttracker.settingsDataStore
import com.yapt.planttracker.ui.screens.addcarelog.AddCareLogScreen
import com.yapt.planttracker.ui.screens.addcarelog.AddCareLogViewModel
import com.yapt.planttracker.ui.screens.addplant.AddEditPlantScreen
import com.yapt.planttracker.ui.screens.addplant.AddEditPlantViewModel
import com.yapt.planttracker.ui.screens.away.BeforeYouLeaveScreen
import com.yapt.planttracker.ui.screens.away.BeforeYouLeaveViewModel
import com.yapt.planttracker.ui.screens.away.PlanVisitScreen
import com.yapt.planttracker.ui.screens.away.PlanVisitViewModel
import com.yapt.planttracker.ui.screens.away.SitterRhythmScreen
import com.yapt.planttracker.ui.screens.away.SitterRhythmViewModel
import com.yapt.planttracker.ui.screens.away.TripPlanScreen
import com.yapt.planttracker.ui.screens.away.TripPlanViewModel
import com.yapt.planttracker.ui.screens.calendar.CalendarScreen
import com.yapt.planttracker.ui.screens.calendar.CalendarViewModel
import com.yapt.planttracker.ui.screens.graveyard.GraveyardScreen
import com.yapt.planttracker.ui.screens.graveyard.GraveyardViewModel
import com.yapt.planttracker.ui.screens.hidden.HiddenPlantsScreen
import com.yapt.planttracker.ui.screens.hidden.HiddenPlantsViewModel
import com.yapt.planttracker.ui.screens.insights.CollectionInsightsScreen
import com.yapt.planttracker.ui.screens.insights.CollectionInsightsViewModel
import com.yapt.planttracker.ui.screens.plantdetail.FamilyNavigation
import com.yapt.planttracker.ui.screens.plantdetail.PlantDetailScreen
import com.yapt.planttracker.ui.screens.plantdetail.PlantDetailTab
import com.yapt.planttracker.ui.screens.plantdetail.PlantDetailViewModel
import com.yapt.planttracker.ui.screens.plantlist.PlantListScreen
import com.yapt.planttracker.ui.screens.plantlist.PlantListViewModel
import com.yapt.planttracker.ui.screens.repotting.RepottingOverviewScreen
import com.yapt.planttracker.ui.screens.repotting.RepottingOverviewViewModel
import com.yapt.planttracker.ui.screens.settings.AutoBackupViewModel
import com.yapt.planttracker.ui.screens.settings.SettingsScreen
import com.yapt.planttracker.ui.screens.settings.SettingsViewModel
import com.yapt.planttracker.ui.screens.today.TodayScreen
import com.yapt.planttracker.ui.screens.today.TodayViewModel
import com.yapt.planttracker.ui.screens.watering.WateringOverviewScreen
import com.yapt.planttracker.ui.screens.watering.WateringOverviewViewModel
import com.yapt.planttracker.ui.screens.whatsnew.WhatsNewSheet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

// Rapid double-taps on a back button can fire two clicks in the same frame,
// causing popBackStack() to run twice before Navigation processes the first
// pop — that pops both the current entry and its parent, leaving NavHost with
// no destination (a blank white screen). Guarding on RESUMED short-circuits
// the second call: the entry's lifecycle transitions to STARTED as soon as
// the first pop begins.
@androidx.annotation.VisibleForTesting
internal fun NavController.popBackStackOnce(
    entry: NavBackStackEntry,
    route: String? = null,
    inclusive: Boolean = false
): Boolean {
    if (!entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
    return if (route != null) popBackStack(route, inclusive) else popBackStack()
}

internal fun NavController.navigateToRootTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavController.navigateInitialDestination(
    initialPlantId: Long?,
    initialPlantDetailTab: PlantDetailTab?,
    onShowCaredToday: () -> Unit,
    onConsumed: () -> Unit
) {
    if (initialPlantId == null) return
    when (initialPlantId) {
        Screen.PlantList.CARED_TODAY_DEEP_LINK_ID -> {
            onShowCaredToday()
            navigateToRootTab(Screen.PlantList.createRoute())
        }
        Screen.Today.CARE_DEEP_LINK_ID -> navigateToRootTab(Screen.Today.route)
        else -> navigate(Screen.PlantDetail.createRoute(initialPlantId, initialPlantDetailTab))
    }
    onConsumed()
}

@androidx.annotation.VisibleForTesting
internal fun shouldShowBottomNavigation(
    currentRoute: String?,
    plantListSelectionActive: Boolean
): Boolean = currentRoute in setOf(
    Screen.Today.route,
    Screen.PlantList.route,
    Screen.Calendar.route,
    Screen.Settings.route
) && !(currentRoute == Screen.PlantList.route && plantListSelectionActive)

// A restore replaces every table, so nothing already on the back stack is trustworthy: reset to
// Care, then stack Plants above it carrying the result message.
@androidx.annotation.VisibleForTesting
internal fun NavController.showRestoredPlantList(plantCount: Int, logCount: Int) {
    val encodedMsg = Uri.encode("Restored $plantCount plants and $logCount logs")
    navigate(Screen.Today.route) {
        popUpTo(0) { inclusive = true }
    }
    navigate(Screen.PlantList.createRoute(encodedMsg))
}

private data class BottomTab(
    val screenRoute: String,
    val navigateRoute: String,
    val icon: ImageVector,
    @StringRes val labelRes: Int,
    val unselectedIcon: ImageVector = icon
)

private val bottomTabs = listOf(
    BottomTab(Screen.Today.route, Screen.Today.route, Icons.Filled.Home, R.string.nav_tab_today, Icons.Outlined.Home),
    BottomTab(
        Screen.PlantList.route,
        Screen.PlantList.createRoute(),
        Icons.Filled.LocalFlorist,
        R.string.nav_tab_plants
    ),
    BottomTab(Screen.Calendar.route, Screen.Calendar.route, Icons.Filled.CalendarMonth, R.string.nav_tab_calendar),
    BottomTab(Screen.Settings.route, Screen.Settings.route, Icons.Filled.Settings, R.string.nav_tab_settings)
)

// Items are disabled, not hidden, while a backup/restore runs so its progress dialog can't be
// abandoned by switching tabs (product ADR-0058).
@Composable
@androidx.annotation.VisibleForTesting
internal fun YaptBottomNavigationBar(
    currentRoute: String?,
    enabled: Boolean,
    onNavigate: (String) -> Unit
) {
    NavigationBar {
        bottomTabs.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.screenRoute,
                enabled = enabled,
                onClick = { onNavigate(tab.navigateRoute) },
                icon = {
                    Icon(
                        if (currentRoute == tab.screenRoute) tab.icon else tab.unselectedIcon,
                        contentDescription = null
                    )
                },
                label = { Text(stringResource(tab.labelRes)) }
            )
        }
    }
}

@Composable
private fun ApplyCaredTodayDeepLink(
    pending: Boolean,
    viewModel: PlantListViewModel,
    onApplied: () -> Unit
) {
    LaunchedEffect(pending) {
        if (pending) {
            viewModel.showCaredForTodayTransiently()
            onApplied()
        }
    }
}

// navController is a test seam only (#472): instrumented tests inject a TestNavHostController.
@Composable
fun YaptNavGraph(
    app: YaptApplication,
    initialPlantId: Long? = null,
    initialPlantDetailTab: PlantDetailTab? = null,
    onDeepLinkConsumed: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    val scope = rememberCoroutineScope()
    var showWhatsNew by remember { mutableStateOf(false) }
    var updateStoreOnWhatsNewDismiss by remember { mutableStateOf(false) }
    var whatsNewLastSeenVersionCode by remember { mutableStateOf<Int?>(null) }
    var pendingCaredTodayDeepLink by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val lastSeen = app.settingsDataStore.data.first()[SettingsKeys.LAST_SEEN_VERSION_CODE] ?: 0
        if (BuildConfig.VERSION_CODE > lastSeen) {
            showWhatsNew = true
            updateStoreOnWhatsNewDismiss = true
            whatsNewLastSeenVersionCode = lastSeen
        }
    }

    LaunchedEffect(initialPlantId, initialPlantDetailTab) {
        navController.navigateInitialDestination(
            initialPlantId = initialPlantId,
            initialPlantDetailTab = initialPlantDetailTab,
            onShowCaredToday = { pendingCaredTodayDeepLink = true },
            onConsumed = onDeepLinkConsumed
        )
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    var plantListSelectionActive by remember { mutableStateOf(false) }
    var backupInProgress by remember { mutableStateOf(false) }
    val showBottomBar = shouldShowBottomNavigation(currentRoute, plantListSelectionActive)

    Scaffold(
        // No topBar on this outer Scaffold: without zeroing contentWindowInsets, Scaffold would
        // still reserve the status-bar inset at the top of every screen's content (since there's
        // no top bar to consume it), breaking PlantDetailScreen's edge-to-edge hero photo (#29)
        // and other screens' own inset handling. Each nested screen manages its own insets;
        // this outer Scaffold's only job is to reserve room for the bottom nav bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                YaptBottomNavigationBar(
                    currentRoute = currentRoute,
                    enabled = !backupInProgress,
                    onNavigate = navController::navigateToRootTab
                )
            }
        }
    ) { scaffoldPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Today.route,
            modifier = Modifier.padding(scaffoldPadding)
        ) {
            composable(
                route = Screen.PlantList.route,
                arguments = listOf(
                    navArgument("restoreMessage") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val restoreMessage = backStackEntry.arguments?.getString("restoreMessage")
                val vm: PlantListViewModel = viewModel(
                    factory = PlantListViewModel.Factory(
                        app,
                        app.plantRepository,
                        app.careLogRepository,
                        app.settingsDataStore,
                        app.quickLogUseCase,
                        app.plantIssueRepository,
                        app.awayPeriodRepository
                    )
                )
                ApplyCaredTodayDeepLink(
                    pending = pendingCaredTodayDeepLink,
                    viewModel = vm,
                    onApplied = { pendingCaredTodayDeepLink = false }
                )
                LaunchedEffect(vm) {
                    backStackEntry.savedStateHandle.getStateFlow<Long?>(ARCHIVED_PLANT_ID_KEY, null)
                        .collect { plantId ->
                            if (plantId != null) {
                                val plantName =
                                    backStackEntry.savedStateHandle.remove<String>(ARCHIVED_PLANT_NAME_KEY) ?: ""
                                backStackEntry.savedStateHandle.remove<Long>(ARCHIVED_PLANT_ID_KEY)
                                vm.onPlantArchived(plantId, plantName)
                            }
                        }
                }
                LaunchedEffect(vm) {
                    backStackEntry.savedStateHandle.getStateFlow<Long?>(HIDDEN_PLANT_ID_KEY, null)
                        .collect { plantId ->
                            if (plantId != null) {
                                val plantName =
                                    backStackEntry.savedStateHandle.remove<String>(HIDDEN_PLANT_NAME_KEY) ?: ""
                                backStackEntry.savedStateHandle.remove<Long>(HIDDEN_PLANT_ID_KEY)
                                vm.onPlantHidden(plantId, plantName)
                            }
                        }
                }
                PlantListScreen(
                    viewModel = vm,
                    restoreMessage = restoreMessage,
                    onNavigateToPlant = { plantId ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId))
                    },
                    onNavigateToAdd = {
                        navController.navigate(Screen.AddPlant.route)
                    },
                    onSelectionModeChanged = { plantListSelectionActive = it }
                )
            }

            composable(Screen.AddPlant.route) { backStackEntry ->
                val vm: AddEditPlantViewModel = viewModel(
                    factory = AddEditPlantViewModel.Factory(
                        app.plantRepository,
                        app.plantPhotoRepository,
                        null,
                        app.settingsDataStore,
                        app.wateringAdjustmentRepository
                    )
                )
                AddEditPlantScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) }
                )
            }

            composable(
                route = Screen.AddPropagatedPlant.route,
                arguments = listOf(navArgument(Screen.AddPropagatedPlant.PARENT_ARG) { type = NavType.LongType })
            ) { backStackEntry ->
                val parentId = backStackEntry.arguments!!.getLong(Screen.AddPropagatedPlant.PARENT_ARG)
                val vm: AddEditPlantViewModel = viewModel(
                    factory = AddEditPlantViewModel.Factory(
                        app.plantRepository,
                        app.plantPhotoRepository,
                        null,
                        app.settingsDataStore,
                        app.wateringAdjustmentRepository,
                        propagatedFromId = parentId,
                        childNameFor = { parentName -> app.getString(R.string.propagate_child_name, parentName) }
                    )
                )
                AddEditPlantScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) }
                )
            }

            composable(
                route = Screen.EditPlant.route,
                arguments = listOf(navArgument("plantId") { type = NavType.LongType })
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments!!.getLong("plantId")
                val vm: AddEditPlantViewModel = viewModel(
                    factory = AddEditPlantViewModel.Factory(
                        app.plantRepository,
                        app.plantPhotoRepository,
                        plantId,
                        app.settingsDataStore,
                        app.wateringAdjustmentRepository
                    )
                )
                AddEditPlantScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onPlantArchived = { archivedId, archivedName ->
                        navController.showArchivedPlantOnPlantList(backStackEntry, archivedId, archivedName)
                    },
                    onPlantHidden = { hiddenId, hiddenName ->
                        navController.showHiddenPlantOnPlantList(backStackEntry, hiddenId, hiddenName)
                    }
                )
            }

            composable(
                route = Screen.PlantDetail.route,
                arguments = listOf(
                    navArgument("plantId") { type = NavType.LongType },
                    navArgument(Screen.PlantDetail.TAB_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments!!.getLong("plantId")
                val initialTab = PlantDetailTab.fromRouteArg(
                    backStackEntry.arguments?.getString(Screen.PlantDetail.TAB_ARG)
                )
                val vm: PlantDetailViewModel = viewModel(
                    factory = PlantDetailViewModel.Factory(
                        app.plantRepository,
                        app.careLogRepository,
                        app.plantPhotoRepository,
                        plantId,
                        app.settingsDataStore,
                        app.quickLogUseCase,
                        app.customReminderRepository,
                        app.plantIssueRepository,
                        app.database,
                        app.wateringAdjustmentRepository,
                        app.applicationScope,
                        app.awayPeriodRepository
                    )
                )

                PlantDetailScreen(
                    viewModel = vm,
                    initialTab = initialTab,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onNavigateToEdit = {
                        navController.navigate(Screen.EditPlant.createRoute(plantId))
                    },
                    onNavigateToEditLog = { careLogId ->
                        navController.navigate(Screen.AddCareLog.createRoute(plantId, careLogId))
                    },
                    familyNavigation = FamilyNavigation(
                        onOpenPlant = { relativeId ->
                            navController.navigate(Screen.PlantDetail.createRoute(relativeId, PlantDetailTab.PROPAGATE))
                        },
                        onAddChild = { parentId ->
                            navController.navigate(Screen.AddPropagatedPlant.createRoute(parentId))
                        }
                    )
                )
            }

            composable(
                route = Screen.AddCareLog.route,
                arguments = listOf(
                    navArgument("plantId") { type = NavType.LongType },
                    navArgument("careLogId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val plantId = backStackEntry.arguments!!.getLong("plantId")
                val careLogId = backStackEntry.arguments!!.getLong("careLogId")
                val vm: AddCareLogViewModel = viewModel(
                    factory = AddCareLogViewModel.Factory(
                        app.careLogRepository,
                        app.plantRepository,
                        plantId,
                        careLogId,
                        app.awayPeriodRepository,
                        app.settingsDataStore
                    )
                )
                AddCareLogScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) }
                )
            }

            composable(Screen.Settings.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        app.settingsDataStore,
                        app,
                        app.database,
                        app.plantRepository,
                        app.featureFlags
                    )
                )
                SettingsScreen(
                    viewModel = vm,
                    onRestoreSuccess = navController::showRestoredPlantList,
                    onShowWhatsNew = {
                        whatsNewLastSeenVersionCode = null
                        showWhatsNew = true
                    },
                    onNavigateToGraveyard = { navController.navigate(Screen.Graveyard.route) },
                    onNavigateToHiddenPlants = { navController.navigate(Screen.HiddenPlants.route) },
                    onNavigateToRepottingOverview = { navController.navigate(Screen.RepottingOverview.route) },
                    onNavigateToWateringOverview = { navController.navigate(Screen.WateringOverview.route) },
                    onNavigateToCollectionInsights = { navController.navigate(Screen.CollectionInsights.route) },
                    onBackupInProgressChanged = { backupInProgress = it },
                    awayModeViewModel = awayModeViewModel(app),
                    autoBackupViewModel = viewModel(
                        factory = AutoBackupViewModel.Factory(app.settingsDataStore, app)
                    ),
                    awayModeNavigation = navController.awayModeNavigation(),
                    confirmVisitViewModel = confirmVisitViewModel(app)
                )
            }

            composable(Screen.Graveyard.route) { backStackEntry ->
                val vm: GraveyardViewModel = viewModel(
                    factory = GraveyardViewModel.Factory(app.plantRepository)
                )
                GraveyardScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) }
                )
            }

            composable(Screen.HiddenPlants.route) { backStackEntry ->
                val vm: HiddenPlantsViewModel = viewModel(
                    factory = HiddenPlantsViewModel.Factory(app.plantRepository)
                )
                HiddenPlantsScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onNavigateToPlant = { plantId ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId))
                    }
                )
            }

            composable(Screen.RepottingOverview.route) { backStackEntry ->
                val vm: RepottingOverviewViewModel = viewModel(
                    factory = RepottingOverviewViewModel.Factory(
                        app.plantRepository,
                        app.careLogRepository,
                        app.repottingOverviewPreferences,
                        app.quickLogUseCase
                    )
                )
                RepottingOverviewScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onNavigateToPlant = { plantId, tab ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId, tab))
                    }
                )
            }

            composable(Screen.WateringOverview.route) { backStackEntry ->
                val vm: WateringOverviewViewModel = viewModel(
                    factory = WateringOverviewViewModel.Factory(
                        app.plantRepository,
                        app.careLogRepository,
                        app.settingsDataStore
                    )
                )
                WateringOverviewScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onNavigateToPlant = { plantId, tab ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId, tab))
                    }
                )
            }

            composable(Screen.CollectionInsights.route) { backStackEntry ->
                val vm: CollectionInsightsViewModel = viewModel(
                    factory = CollectionInsightsViewModel.Factory(
                        app.plantRepository,
                        app.careLogRepository,
                        app.plantIssueRepository,
                        app.awayPeriodRepository,
                        app.settingsDataStore
                    )
                )
                CollectionInsightsScreen(
                    viewModel = vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onNavigateToPlant = { plantId, tab ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId, tab))
                    }
                )
            }

            composable(Screen.SitterRhythm.route) { backStackEntry ->
                val vm: SitterRhythmViewModel = viewModel(
                    factory = SitterRhythmViewModel.Factory(
                        app.awayPeriodRepository,
                        app.plantRepository,
                        app.settingsDataStore
                    )
                )
                SitterRhythmScreen(vm, onNavigateBack = { navController.popBackStackOnce(backStackEntry) })
            }

            composable(Screen.BeforeYouLeave.route) { backStackEntry ->
                val vm: BeforeYouLeaveViewModel = viewModel(
                    factory = BeforeYouLeaveViewModel.Factory(
                        app.awayPeriodRepository,
                        app.plantRepository,
                        app.careLogRepository,
                        app.quickLogUseCase,
                        app.settingsDataStore
                    )
                )
                BeforeYouLeaveScreen(
                    vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onOpenPlant = { plantId -> navController.navigate(Screen.PlantDetail.createRoute(plantId)) }
                )
            }

            composable(Screen.TripPlan.route) { backStackEntry ->
                val vm: TripPlanViewModel = viewModel(
                    factory = TripPlanViewModel.Factory(
                        app.awayPeriodRepository,
                        app.plantRepository,
                        app.careLogRepository,
                        app.quickLogUseCase,
                        app.settingsDataStore
                    )
                )
                TripPlanScreen(
                    vm,
                    onNavigateBack = { navController.popBackStackOnce(backStackEntry) },
                    onOpenPlant = { plantId -> navController.navigate(Screen.PlantDetail.createRoute(plantId)) }
                )
            }

            composable(
                route = Screen.PlanSitterVisit.route,
                arguments = listOf(
                    navArgument(Screen.PlanSitterVisit.DAY_ARG) {
                        type = NavType.LongType
                        defaultValue = Screen.PlanSitterVisit.NO_DAY
                    }
                )
            ) { backStackEntry ->
                val epochDay = backStackEntry.arguments?.getLong(Screen.PlanSitterVisit.DAY_ARG)
                    ?: Screen.PlanSitterVisit.NO_DAY
                val vm: PlanVisitViewModel = viewModel(
                    factory = PlanVisitViewModel.Factory(
                        app,
                        app.awayPeriodRepository,
                        app.plantRepository,
                        app.careLogRepository,
                        app.quickLogUseCase,
                        app.settingsDataStore
                    )
                )
                // Saveable, so a rotation never re-applies the day over the owner's own pick. An unselectable day
                // (past, beyond the trip) is ignored by the ViewModel, which falls back to the default day.
                var dayApplied by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(vm) {
                    if (!dayApplied) {
                        dayApplied = true
                        if (epochDay != Screen.PlanSitterVisit.NO_DAY) vm.pickDay(LocalDate.ofEpochDay(epochDay))
                    }
                }
                PlanVisitScreen(vm, onNavigateBack = { navController.popBackStackOnce(backStackEntry) })
            }

            composable(Screen.Today.route) {
                val vm: TodayViewModel = viewModel(
                    factory = TodayViewModel.Factory(
                        app,
                        app.todayCareRepository,
                        app.quickLogUseCase,
                        app.plantRepository
                    )
                )
                TodayScreen(
                    viewModel = vm,
                    onNavigateToPlant = { plantId, tab ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId, tab))
                    },
                    onNavigateToAdd = { navController.navigate(Screen.AddPlant.route) },
                    awayModeViewModel = awayModeViewModel(app),
                    awayModeNavigation = navController.awayModeNavigation(),
                    confirmVisitViewModel = confirmVisitViewModel(app)
                )
            }

            composable(Screen.Calendar.route) {
                val vm: CalendarViewModel = viewModel(
                    factory = CalendarViewModel.Factory(
                        app,
                        app.plantRepository,
                        app.careLogRepository,
                        app.settingsDataStore,
                        app.quickLogUseCase,
                        app.awayPeriodRepository
                    )
                )
                CalendarScreen(
                    viewModel = vm,
                    onNavigateToPlant = { plantId ->
                        navController.navigate(Screen.PlantDetail.createRoute(plantId))
                    }
                )
            }
        }
    }

    if (showWhatsNew) {
        WhatsNewSheet(
            onDismiss = {
                showWhatsNew = false
                if (updateStoreOnWhatsNewDismiss) {
                    updateStoreOnWhatsNewDismiss = false
                    scope.launch {
                        app.settingsDataStore.edit {
                            it[SettingsKeys.LAST_SEEN_VERSION_CODE] = BuildConfig.VERSION_CODE
                        }
                    }
                }
            },
            lastSeenVersionCode = whatsNewLastSeenVersionCode
        )
    }
}
