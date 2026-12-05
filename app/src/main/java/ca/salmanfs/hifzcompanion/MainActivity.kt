package ca.salmanfs.hifzcompanion

import android.graphics.Color
import android.os.Bundle
import android.app.Activity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.os.Build
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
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
import com.hifzcompanion.settings.ui.SettingsScreen
import com.hifzcompanion.settings.ui.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

// The defaults enableEdgeToEdge() uses, which it doesn't expose.
private val LIGHT_NAVIGATION_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_NAVIGATION_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                if (onboardingCompleted != null) {
                    val initialRoute = if (onboardingCompleted == true) Route.Dashboard else Route.Onboarding
                    val backStack = remember { mutableStateListOf<Route>(initialRoute) }
                    
                    NavDisplay(
                        backStack = backStack,
                        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                        entryDecorators = listOf(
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
                                        backStack.add(Route.ReviewSession)
                                    },
                                    onNavigateToManualLog = { backStack.add(Route.ManualLog) },
                                    onNavigateToActivityLog = { backStack.add(Route.ActivityLog) },
                                    onNavigateToSettings = { backStack.add(Route.Settings) },
                                    onNavigateToStatistics = { backStack.add(Route.Statistics) },
                                    onNavigateToGuide = { backStack.add(Route.Guide) },
                                    onNavigateToQueue = { backStack.add(Route.QueueList(it)) }
                                )
                            }
                            Route.ReviewSession -> NavEntry(key) {
                                val viewModel: ReviewSessionViewModel = hiltViewModel()
                                ReviewSessionScreen(
                                    viewModel = viewModel,
                                    onFinished = {
                                        backStack.removeLastOrNull()
                                    }
                                )
                            }
                            Route.ManualLog -> NavEntry(key) {
                                val viewModel: ManualLogViewModel = hiltViewModel()
                                ManualLogScreen(viewModel, onBack = { backStack.removeLastOrNull() })
                            }
                            Route.ActivityLog -> NavEntry(key) {
                                val viewModel: ActivityLogViewModel = hiltViewModel()
                                ActivityLogScreen(viewModel, onBack = { backStack.removeLastOrNull() })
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
                                    onBackClick = { backStack.removeLastOrNull() },
                                    onEditMemorization = { backStack.add(Route.MemorizationStatus) },
                                    launchAuthorization = { pendingIntent ->
                                        authorizationLauncher.launch(
                                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                        )
                                    },
                                    viewModel = viewModel
                                )
                            }
                            Route.MemorizationStatus -> NavEntry(key) {
                                val viewModel: MemorizationStatusViewModel = hiltViewModel()
                                MemorizationStatusScreen(viewModel, onBack = { backStack.removeLastOrNull() })
                            }
                            Route.Statistics -> NavEntry(key) {
                                val viewModel: StatisticsViewModel = hiltViewModel()
                                StatisticsScreen(viewModel, onBack = { backStack.removeLastOrNull() })
                            }
                            Route.Guide -> NavEntry(key) {
                                AppGuideScreen(
                                    onFinish = { backStack.removeLastOrNull() },
                                    onBack = { backStack.removeLastOrNull() }
                                )
                            }
                            is Route.PageDetail -> NavEntry(key) {
                                val viewModel: PageDetailViewModel = hiltViewModel()
                                PageDetailScreen(viewModel, key.pageId, onBack = { backStack.removeLastOrNull() })
                            }
                            is Route.QueueList -> NavEntry(key) {
                                val viewModel: QueueListViewModel = hiltViewModel()
                                QueueListScreen(
                                    viewModel = viewModel,
                                    filter = key.filter,
                                    onBack = { backStack.removeLastOrNull() },
                                    onPage = { backStack.add(Route.PageDetail(it)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
