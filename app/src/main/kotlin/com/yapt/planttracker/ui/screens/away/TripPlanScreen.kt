package com.yapt.planttracker.ui.screens.away

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yapt.planttracker.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripPlanScreen(
    viewModel: TripPlanViewModel,
    onNavigateBack: () -> Unit,
    onOpenPlant: (plantId: Long) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BeforeYouLeaveEvent.Logged -> snackbarHostState.showSnackbar(context.beforeYouLeaveLoggedText(event))
            }
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.trip_plan_title)) },
                navigationIcon = { AwayBackNavigationIcon(onNavigateBack) }
            )
        }
    ) { padding ->
        when (val current = state) {
            TripPlanUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                CircularProgressIndicator()
            }
            TripPlanUiState.NotAvailable -> Text(
                text = stringResource(R.string.trip_plan_no_trip),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(padding).padding(16.dp)
            )
            is TripPlanUiState.Ready -> TripPlanContent(
                state = current,
                onToggle = viewModel::toggle,
                onLog = { viewModel.logTicked() },
                onOpenPlant = onOpenPlant,
                contentPadding = padding
            )
        }
    }
}
