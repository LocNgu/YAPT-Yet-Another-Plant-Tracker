---
description: Root tabs, start destination, Settings tab, bottom-bar disabling during backup
paths:
  - "app/src/main/kotlin/com/yapt/planttracker/ui/navigation/**/*"
  - "app/src/main/kotlin/com/yapt/planttracker/MainActivity.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/ui/screens/settings/SettingsScreen.kt"
  - "app/src/androidTest/**/navigation/**/*"
---

# Navigation and root tabs (product ADR-0054, product ADR-0058)

- **Root tabs:** Home · Plants · Calendar · Settings, with Home (internally "Today", renamed from Care by product ADR-0089; icon `Icons.Filled.Home` selected / `Icons.Outlined.Home` unselected) as the start destination (product ADR-0054, amending product ADR-0019).
  - Settings was added by #855 (product ADR-0058) as a *named exception* to product ADR-0019 Q2, whose criteria still gate future tabs: Home has no route to Settings, and the bar would otherwise have only 2 items.
- **Settings is a real root tab:** no back arrow, and the same `navigateToRootTab()` save/restore block as the others. The old Plants top-bar gear and its `onNavigateToSettings` plumbing are gone. Graveyard, Hidden plants (`Screen.HiddenPlants`, #915, row shown only while a plant is hidden), Repotting overview and Watering overview (`Screen.WateringOverview`, #901, product ADR-0064; rows under the Settings "Overviews" section, Watering overview directly after Repotting overview; Graveyard stays under Backup & restore) stay nested, and Back returns to the Settings tab.
- **Away mode sitter screens (#899):** `Screen.SitterRhythm`, `Screen.BeforeYouLeave`, `Screen.PlanSitterVisit` and `Screen.TripPlan` (#1079) are nested destinations (no bottom bar, back arrow pops once). They are reached through `AwayModeNavigation` (`navController.awayModeNavigation()` in `AwayNavigation.kt`) from the Settings Away mode section and the Care banner; `SettingsScreen` and `TodayScreen` take it as an optional parameter. Details: `rules/away-mode.md`.
- **Add Plant from Propagate (#960):** `Screen.AddPropagatedPlant` (`add_propagated_plant/{parentId}`) is a nested destination reached from Plant Detail's post-log offer and Family card; saving pops back to the parent's Plant Detail. Plain `Screen.AddPlant` (`add_plant`) is unchanged. Details: `rules/plant-detail.md`.
- **Back stack:** because Home is the start destination, Plants may not be on it. Never call `getBackStackEntry(Screen.PlantList.route)` unguarded (#836).
- **During backup/restore:** `SettingsScreen.onBackupInProgressChanged` (`LaunchedEffect` + reset on dispose, the `onSelectionModeChanged` precedent) feeds a flag in `YaptNavGraph`. That flag **disables — not hides —** every `YaptBottomNavigationBar` item while the operation runs, so the progress dialog can't be abandoned. The screen keeps its own `BackHandler` too.
- **Restore success** is `NavController.showRestoredPlantList()`: reset to Home, then open Plants with the message.
- **Bottom bar visibility:** `shouldShowBottomNavigation()` takes only Plant List's selection flag; Home never hides the bar.
- **Test seam (#472):** `YaptNavGraph(navController = rememberNavController())` is a defaulted parameter for tests only; `NavGraphIntegrationTest` (androidTest) injects a `TestNavHostController` to cover plant taps from Care/Plants, both deep links and Back from a deep-linked Plant Detail.
- **Launch deep links (#923):** `MainActivity` reads every launch intent through `Intent.appDeepLink()` (`AppDeepLink.kt`) and passes `initialPlantId` (+ optional `initialPlantDetailTab`) to `YaptNavGraph`. Sentinels: `Screen.PlantList.CARED_TODAY_DEEP_LINK_ID` (post-watering reminder) and `Screen.Today.CARE_DEEP_LINK_ID` (Care widget header → `navigateToRootTab(Screen.Today.route)`); a real plant id opens Plant Detail on the given tab. Details: `rules/widget.md`.
