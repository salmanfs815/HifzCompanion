package ca.salmanfs.hifzcompanion

import android.graphics.Color
import android.os.Bundle
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.hifzcompanion.core.domain.navigation.AppLinks
import kotlinx.coroutines.flow.MutableStateFlow
import android.app.Activity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.os.Build
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import ca.salmanfs.hifzcompanion.ui.dashboard.DashboardScreen
import ca.salmanfs.hifzcompanion.ui.guide.AppGuideScreen
import ca.salmanfs.hifzcompanion.ui.dashboard.DashboardViewModel
import ca.salmanfs.hifzcompanion.ui.navigation.Route
import ca.salmanfs.hifzcompanion.ui.onboarding.OnboardingScreen
import ca.salmanfs.hifzcompanion.ui.onboarding.OnboardingViewModel
import ca.salmanfs.hifzcompanion.ui.review.ReviewSessionScreen
import ca.salmanfs.hifzcompanion.ui.review.ReviewSessionViewModel
import ca.salmanfs.hifzcompanion.ui.review.ManualLogScreen
import ca.salmanfs.hifzcompanion.ui.review.ManualLogViewModel
import ca.salmanfs.hifzcompanion.ui.memorization.MemorizationStatusScreen
import ca.salmanfs.hifzcompanion.ui.memorization.MemorizationStatusViewModel
import ca.salmanfs.hifzcompanion.ui.activity.ActivityLogScreen
import ca.salmanfs.hifzcompanion.ui.activity.ActivityLogViewModel
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import ca.salmanfs.hifzcompanion.ui.statistics.StatisticsScreen
import ca.salmanfs.hifzcompanion.ui.statistics.StatisticsViewModel
import ca.salmanfs.hifzcompanion.ui.pages.PageDetailScreen
import ca.salmanfs.hifzcompanion.ui.pages.PageDetailViewModel
import ca.salmanfs.hifzcompanion.ui.pages.QueueListScreen
import ca.salmanfs.hifzcompanion.ui.pages.QueueListViewModel
import com.hifzcompanion.core.domain.models.AppTheme
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.settings.ui.SettingsScreen
import com.hifzcompanion.settings.ui.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

// The defaults enableEdgeToEdge() uses, which it doesn't expose.
private val LIGHT_NAVIGATION_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_NAVIGATION_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Where a notification tap asked to go (AppLinks); cleared once handled. */
    private val openRequest = MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeOpenRequest(intent)
    }

    private fun takeOpenRequest(intent: Intent?) {
        intent?.getStringExtra(AppLinks.EXTRA_OPEN)?.let { openRequest.value = it }
        intent?.removeExtra(AppLinks.EXTRA_OPEN)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on a fresh start: after a rotation the request was already handled.
        if (savedInstanceState == null) takeOpenRequest(intent)
        enableEdgeToEdge()
        setContent {
            val mainViewModel: MainViewModel = hiltViewModel()
            val onboardingCompleted by mainViewModel.isOnboardingCompleted.collectAsState()
            val userSettings by mainViewModel.userSettings.collectAsState()
            val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            LaunchedEffect(userSettings?.notificationsEnabled, userSettings?.onboardingCompleted) {
                if (Build.VERSION.SDK_INT >= 33 && userSettings?.notificationsEnabled == true && userSettings?.onboardingCompleted == true) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            val darkTheme = when (userSettings?.theme) {
                AppTheme.DARK -> true
                AppTheme.LIGHT -> false
                else -> isSystemInDarkTheme()
            }
            // The app's theme can differ from the phone's, so pick the bar icon colors from it.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_NAVIGATION_SCRIM, DARK_NAVIGATION_SCRIM) { darkTheme }
                )
                onDispose { }
            }

            HifzCompanionTheme(darkTheme = darkTheme) {
                val settings = userSettings
                if (onboardingCompleted != null && settings != null) CompositionLocalProvider(LocalPageLayout provides settings.pageLayout) {
                    val initialRoute = if (onboardingCompleted == true) Route.Dashboard else Route.Onboarding
                    // Saved so that rotating the phone, or Android closing the app in the background, keeps the open screen.
                    val backStack = rememberSerializable(serializer = NavBackStackSerializer(Route.serializer())) {
                        NavBackStack(initialRoute)
                    }
                    // A second tap during a transition must not open a screen twice or close the one underneath.
                    fun open(route: Route) {
                        if (backStack.last() != route) backStack.add(route)
                    }
                    fun close(route: Route) {
                        if (backStack.size > 1 && backStack.last() == route) backStack.removeLastOrNull()
                    }

                    // Settings can open over a review session or a page, from a notification. Those
                    // are about pages of the old layout once it changes, so they close.
                    val layoutName = settings.mushafType.name
                    var openLayout by rememberSaveable { mutableStateOf(layoutName) }
                    LaunchedEffect(layoutName) {
                        if (openLayout != layoutName) backStack.removeAll { it.holdsPages }
                        openLayout = layoutName
                    }

                    val request by openRequest.collectAsState()
                    var scrollSettingsToBackup by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(request, onboardingCompleted) {
                        if (request == null || onboardingCompleted != true) return@LaunchedEffect
                        when (request) {
                            AppLinks.OPEN_BACKUP_SETTINGS -> {
                                scrollSettingsToBackup = true
                                if (backStack.last() != Route.Settings) {
                                    backStack.removeAll { it == Route.Settings }
                                    backStack.add(Route.Settings)
                                }
                            }
                            AppLinks.OPEN_WEEKLY_SUMMARY -> {
                                // The summary card is at the top of the dashboard.
                                mainViewModel.showWeeklySummary()
                                while (backStack.size > 1) backStack.removeLastOrNull()
                            }
                        }
                        openRequest.value = null
                    }

                    NavDisplay(
                        backStack = backStack,
                        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator()
                        )
                    ) { key ->
                        when (key) {
                            Route.Onboarding -> NavEntry(key) {
                                val viewModel: OnboardingViewModel = hiltViewModel()
                                OnboardingScreen(
                                    viewModel = viewModel,
                                    onComplete = { 
                                        backStack.clear()
                                        backStack.add(Route.Dashboard)
                                    }
                                )
                            }
                            Route.Dashboard -> NavEntry(key) {
                                val viewModel: DashboardViewModel = hiltViewModel()
                                DashboardScreen(
                                    viewModel = viewModel,
                                    onNavigateToReview = { 
                                        open(Route.ReviewSession)
                                    },
                                    onNavigateToManualLog = { open(Route.ManualLog) },
                                    onNavigateToActivityLog = { open(Route.ActivityLog) },
                                    onNavigateToSettings = { open(Route.Settings) },
                                    onNavigateToStatistics = { open(Route.Statistics) },
                                    onNavigateToGuide = { open(Route.Guide) },
                                    onNavigateToQueue = { open(Route.QueueList(it)) }
                                )
                            }
                            Route.ReviewSession -> NavEntry(key) {
                                val viewModel: ReviewSessionViewModel = hiltViewModel()
                                ReviewSessionScreen(
                                    viewModel = viewModel,
                                    onFinished = {
                                        close(key)
                                    }
                                )
                            }
                            Route.ManualLog -> NavEntry(key) {
                                val viewModel: ManualLogViewModel = hiltViewModel()
                                ManualLogScreen(viewModel, onBack = { close(key) })
                            }
                            Route.ActivityLog -> NavEntry(key) {
                                val viewModel: ActivityLogViewModel = hiltViewModel()
                                ActivityLogScreen(viewModel, onBack = { close(key) })
                            }
                            Route.Settings -> NavEntry(key) {
                                val viewModel: SettingsViewModel = hiltViewModel()
                                val authorizationLauncher = rememberLauncherForActivityResult(
                                    ActivityResultContracts.StartIntentSenderForResult()
                                ) { result ->
                                    viewModel.completeAuthorization(
                                        this@MainActivity,
                                        result.data.takeIf { result.resultCode == Activity.RESULT_OK }
                                    )
                                }
                                SettingsScreen(
                                    onBackClick = { close(key) },
                                    onEditMemorization = { open(Route.MemorizationStatus) },
                                    launchAuthorization = { pendingIntent ->
                                        authorizationLauncher.launch(
                                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                        )
                                    },
                                    viewModel = viewModel,
                                    scrollToBackup = scrollSettingsToBackup
                                )
                                DisposableEffect(Unit) { onDispose { scrollSettingsToBackup = false } }
                            }
                            Route.MemorizationStatus -> NavEntry(key) {
                                val viewModel: MemorizationStatusViewModel = hiltViewModel()
                                MemorizationStatusScreen(viewModel, onBack = { close(key) })
                            }
                            Route.Statistics -> NavEntry(key) {
                                val viewModel: StatisticsViewModel = hiltViewModel()
                                StatisticsScreen(viewModel, onBack = { close(key) })
                            }
                            Route.Guide -> NavEntry(key) {
                                AppGuideScreen(
                                    onFinish = { close(key) },
                                    onBack = { close(key) }
                                )
                            }
                            is Route.PageDetail -> NavEntry(key) {
                                val viewModel: PageDetailViewModel = hiltViewModel()
                                PageDetailScreen(viewModel, key.pageId, onBack = { close(key) })
                            }
                            is Route.QueueList -> NavEntry(key) {
                                val viewModel: QueueListViewModel = hiltViewModel()
                                QueueListScreen(
                                    viewModel = viewModel,
                                    filter = key.filter,
                                    onBack = { close(key) },
                                    onPage = { open(Route.PageDetail(it)) },
                                    onStartSession = { open(Route.ReviewSession) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
