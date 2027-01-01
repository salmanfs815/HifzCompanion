package ca.salmanfs.hifzcompanion.ui.onboarding

import com.hifzcompanion.core.ui.FitText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.salmanfs.hifzcompanion.ui.components.HifzLogo
import ca.salmanfs.hifzcompanion.ui.guide.AppGuideScreen
import androidx.compose.runtime.saveable.rememberSaveable
import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.ui.ChoiceSetting
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.core.ui.MemorizationSelector
import com.hifzcompanion.core.ui.PageLayoutPicker
import com.hifzcompanion.core.ui.PageNumbering
import com.hifzcompanion.core.ui.SamplePagesScreen
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.app.PendingIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onComplete: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val authorizationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.completeDriveAuthorization(result.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }
    val launchConsent: (PendingIntent) -> Unit = { pendingIntent ->
        authorizationLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
    }

    LaunchedEffect(uiState.isOnboardingComplete) {
        if (uiState.isOnboardingComplete) {
            onComplete()
        }
    }

    var showGuide by rememberSaveable { mutableStateOf(true) }
    if (showGuide) {
        AppGuideScreen(onFinish = { showGuide = false }, finishLabel = "Set up")
        return
    }

    // The layout whose sample page is open, over the mushaf step.
    var openSample by rememberSaveable { mutableStateOf<MushafType?>(null) }
    val layoutScroll = rememberScrollState()
    openSample?.let { first ->
        SamplePagesScreen(
            first = first,
            selected = uiState.mushafType,
            firstPageNumber = uiState.layout.firstPageNumber,
            onChoose = { type, firstPageNumber ->
                viewModel.setLayout(type)
                viewModel.setFirstPageNumber(firstPageNumber)
                openSample = null
            },
            onClose = { openSample = null }
        )
        return
    }

    // Back goes one step back, as the arrow does, instead of closing the app halfway through setup.
    BackHandler { if (uiState.currentStep == 1) showGuide = true else viewModel.previousStep() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { FitText("Setup: step ${uiState.currentStep} of ${OnboardingViewModel.STEPS}", maxLines = 2) },
                navigationIcon = {
                    if (uiState.currentStep == 1) {
                        IconButton(onClick = { showGuide = true }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to introduction")
                        }
                    } else {
                        IconButton(onClick = { viewModel.previousStep() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StepIndicator(currentStep = uiState.currentStep, totalSteps = OnboardingViewModel.STEPS)

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (uiState.currentStep) {
                    1 -> GoogleSignInStep(
                            onSignIn = { viewModel.connectGoogleDrive(context, restore = false, launchConsent = launchConsent) },
                            onRestore = { viewModel.connectGoogleDrive(context, restore = true, launchConsent = launchConsent) },
                            onSkip = { viewModel.nextStep() },
                            isBusy = uiState.isBusy,
                            message = uiState.message
                        )
                        2 -> LayoutStep(
                            selected = uiState.mushafType,
                            layout = uiState.layout,
                            onLayout = viewModel::setLayout,
                            onFirstPageNumber = viewModel::setFirstPageNumber,
                            onOpenSample = { openSample = it },
                            scroll = layoutScroll
                        )
                        3 -> CompositionLocalProvider(LocalPageLayout provides uiState.layout) {
                            ProgressInputStep(
                                selectedPages = uiState.memorizedPages,
                                onSetPages = { viewModel.setMemorizedPages(it) }
                            )
                        }
                        4 -> PlanStep(
                            state = uiState,
                            onDirection = viewModel::setDirection,
                            onMemorizeBy = viewModel::setMemorizeBy,
                            onPagesPerDay = viewModel::setPagesPerDay
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (uiState.currentStep == 1) {
                        // This step has its own buttons: connect, restore, or skip.
                    } else if (uiState.currentStep < OnboardingViewModel.STEPS) {
                        Button(onClick = { viewModel.nextStep() }) {
                            Text("Next")
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    } else {
                        Button(onClick = { viewModel.completeOnboarding() }, enabled = !uiState.isBusy) {
                            Text(if (uiState.isBusy) "Saving…" else "Finish")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StepIndicator(currentStep: Int, totalSteps: Int) {
    LinearProgressIndicator(
        progress = { currentStep.toFloat() / totalSteps },
        // The title already says which step this is.
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }
    )
}

@Composable
fun GoogleSignInStep(
    onSignIn: () -> Unit,
    onRestore: () -> Unit,
    onSkip: () -> Unit,
    isBusy: Boolean = false,
    message: String? = null
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HifzLogo(modifier = Modifier.size(120.dp))
        Spacer(modifier = Modifier.height(24.dp))
        Text("Back up your progress", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Optional. A copy in your Google Drive lets you carry on if you change or lose your phone. Everything else works without it.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isBusy
        ) {
            Text("Connect Google Drive")
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onRestore,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isBusy
        ) {
            Text("Restore from Google Drive")
        }
        if (isBusy) CircularProgressIndicator(modifier = Modifier.padding(8.dp))
        message?.let {
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        TextButton(onClick = onSkip, enabled = !isBusy) {
            Text("Skip for now")
        }
    }
}

private const val QURAN_FOR_ANDROID_URL = "https://play.google.com/store/apps/details?id=com.quran.labs.androidquran"
private const val QURAN_NASKH_URL = "https://play.google.com/store/apps/details?id=com.quran.labs.androidquran.naskh"

/**
 * Which printed copy the user recites from. This is where setup explains the word "mushaf"; the
 * rest of the app just uses it.
 */
@Composable
fun LayoutStep(
    selected: MushafType,
    layout: PageLayout,
    onLayout: (MushafType) -> Unit,
    onFirstPageNumber: (Int) -> Unit,
    onOpenSample: (MushafType) -> Unit,
    scroll: ScrollState = rememberScrollState()
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Which mushaf (printed Quran) do you use?", style = MaterialTheme.typography.headlineSmall)
        Text("Pages and page numbers in the app will match it. Tap a sample page to see it large.", style = MaterialTheme.typography.bodyMedium)
        PageLayoutPicker(selected, onLayout, onOpenSample)
        PageNumbering(selected, layout, onFirstPageNumber)
        MushafCompanionNote(selected, layout.firstPageNumber)
    }
}

/** The app shows a page only while someone peeks at it, so point people to a mushaf app with the same pages, where there is one. */
@Composable
internal fun MushafCompanionNote(type: MushafType, firstPageNumber: Int, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val note: String
    val app: Pair<String, String>?
    when (type.supportedType) {
        MushafType.INDOPAK_15 -> {
            // It numbers its pages from 2, as most copies do.
            val sameNumbers = firstPageNumber == type.usualFirstPageNumber
            note = "You can peek at a page before you recite it, but to read from, use a printed mushaf or Quran - Naskh, a free app " +
                if (sameNumbers) "with the same page numbers." else "with the same pages. Its page numbers are one higher than yours."
            app = "Quran - Naskh" to QURAN_NASKH_URL
        }
        MushafType.INDOPAK_13 -> {
            note = "You can peek at a page before you recite it, but to read from, use a printed mushaf."
            app = null
        }
        else -> {
            note = "You can peek at a page before you recite it, but to read from, use a printed mushaf or " +
                "Quran for Android, a free app with the same page numbers."
            app = "Quran for Android" to QURAN_FOR_ANDROID_URL
        }
    }
    Column(modifier = modifier) {
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        app?.let { (name, url) ->
            TextButton(onClick = { runCatching { uriHandler.openUri(url) } }) {
                Text("Get $name")
            }
        }
    }
}

@Composable
fun ProgressInputStep(
    selectedPages: List<Int>,
    onSetPages: (List<Int>) -> Unit
) {
    // In landscape or with large text there isn't room for the list below the text, so the whole
    // step scrolls and the list keeps a usable height.
    BoxWithConstraints {
        val roomy = maxHeight >= 480.dp
        Column(
            modifier = if (roomy) Modifier else Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("How much have you memorized?", style = MaterialTheme.typography.headlineSmall)
            Text("Choose by page, surah or juz. Leave it empty if you're just starting.", style = MaterialTheme.typography.bodyMedium)
            MemorizationSelector(
                selectedPages = selectedPages,
                onSelectionChange = onSetPages,
                modifier = Modifier.fillMaxWidth().then(if (roomy) Modifier.weight(1f) else Modifier.height(320.dp))
            )
        }
    }
}

/** What the app inferred from the memorized pages. Nothing here has to be answered. */
@Composable
fun PlanStep(
    state: OnboardingUiState,
    onDirection: (MemorizationDirection) -> Unit,
    onMemorizeBy: (MemorizeBy) -> Unit,
    onPagesPerDay: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Your plan", style = MaterialTheme.typography.headlineSmall)
        if (state.memorizedPages.isNotEmpty()) {
            Text(
                "Review: ${state.reviewPlan}, based on the pages you've memorized.",
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Text(
            if (state.memorizedPages.isEmpty()) {
                "New memorization: you haven't selected any pages, so you'll start with the short surahs at the end of the Qur'an."
            } else {
                "New memorization, based on what you've memorized:"
            },
            style = MaterialTheme.typography.bodyLarge
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                ChoiceSetting(
                    label = "Direction",
                    selected = state.direction,
                    options = MemorizationDirection.entries,
                    optionLabel = { it.label },
                    onSelect = onDirection
                )
                ChoiceSetting(
                    label = "Memorize",
                    selected = state.memorizeBy,
                    options = MemorizeBy.entries,
                    optionLabel = { it.label },
                    onSelect = onMemorizeBy
                )
                ChoiceSetting(
                    label = "New pages a day",
                    selected = state.pagesPerDay,
                    options = (1..OnboardingViewModel.MAX_PAGES_PER_DAY).toList(),
                    optionLabel = { if (it == 1) "1 page" else "$it pages" },
                    onSelect = onPagesPerDay
                )
            }
        }
        Text(
            state.firstSuggestion?.let { "First page to memorize: ${it.label}" }
                ?: "You've memorized the whole Qur'an, so there's no new page to suggest.",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            (if (Build.VERSION.SDK_INT >= 33) "Next, Android asks if the app may remind you to review each morning and evening. " else "") +
                "You can change any of this later in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
