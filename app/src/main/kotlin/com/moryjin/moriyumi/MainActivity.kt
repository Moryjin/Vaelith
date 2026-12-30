package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moryjin.moriyumi.MoriyumiNavTransitions.enterTransition
import com.moryjin.moriyumi.MoriyumiNavTransitions.exitTransition
import com.moryjin.moriyumi.MoriyumiNavTransitions.popEnterTransition
import com.moryjin.moriyumi.MoriyumiNavTransitions.popExitTransition
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.ui.components.AtelierFloatingBottomBar
import com.moryjin.moriyumi.core.ui.components.AtelierTabletNavigationRail
import com.moryjin.moriyumi.core.ui.components.MoriyumiMotion
import com.moryjin.moriyumi.core.ui.components.MoriyumiTab
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiAppTheme
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.ui.screens.BookCompilerDialog
import com.moryjin.moriyumi.ui.screens.CalendarAndJournalScreen
import com.moryjin.moriyumi.ui.screens.DiagramStudioScreen
import com.moryjin.moriyumi.ui.screens.FlashcardsStudyScreen
import com.moryjin.moriyumi.ui.screens.FoldersAndTagsScreen
import com.moryjin.moriyumi.ui.screens.GamificationScreen
import com.moryjin.moriyumi.ui.screens.IdeaForestScreen
import com.moryjin.moriyumi.ui.screens.InkNotebooksHubScreen
import com.moryjin.moriyumi.ui.screens.KnowledgeGraphScreen
import com.moryjin.moriyumi.ui.screens.LockScreenOverlay
import com.moryjin.moriyumi.ui.screens.NewNoteTitleFirstDialog
import com.moryjin.moriyumi.ui.screens.NoteEditorScreen
import com.moryjin.moriyumi.ui.screens.NotesStudioScreen
import com.moryjin.moriyumi.ui.screens.ObsidianVaultDrawerContent
import com.moryjin.moriyumi.ui.screens.OnboardingTourAssistantOverlay
import com.moryjin.moriyumi.ui.screens.QuickSwitcherDialog
import com.moryjin.moriyumi.ui.screens.SettingsScreen
import com.moryjin.moriyumi.ui.screens.TemplatesPickerDialog
import com.moryjin.moriyumi.ui.screens.TrashScreen
import com.moryjin.moriyumi.ui.screens.WritingFocusAndGoalSheet
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : FragmentActivity() {
    private lateinit var vm: MoriyumiViewModel
    private var openNewNoteTrigger by mutableIntStateOf(0)
    private var openNewChecklistTrigger by mutableIntStateOf(0)
    private var deepLinkTabTrigger by mutableStateOf<Pair<Int, String>?>(null)
    private var directNoteOpenTrigger by mutableStateOf<Pair<Int, String>?>(null)
    private var pendingSharedTextTrigger by mutableStateOf<Pair<Int, Pair<String, String?>>?>(null)
    private var pendingSharedImageTrigger by mutableStateOf<Pair<Int, android.net.Uri>?>(null)
    private var pendingExternalPdfTrigger by mutableStateOf<Pair<Int, Pair<android.net.Uri, String>>?>(null)
    private var screenOffReceiverRegistered = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && ::vm.isInitialized) {
                vm.lockNow()
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            applicationContext,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(applicationContext),
        )
        vm = ViewModelProvider(this)[MoriyumiViewModel::class.java]
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            MoriyumiNoteTools.cleanupStaleExportCache(cacheDir)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenOffReceiverRegistered = true
        }
        if (savedInstanceState == null && intent != null) {
            pendingColdStartIntent = Intent(intent)
        }
        enableEdgeToEdge()
        setContent {
            val settings by vm.settings.collectAsState()
            val isLocked by vm.isLocked.collectAsState()
            val isDecoySessionActive by vm.isDecoySessionActive.collectAsState()
            val isSettingsLoaded by vm.isSettingsLoaded.collectAsState()
            val isSecurityEnabledRaw by vm.isSecurityEnabledRaw.collectAsState()
            val isSensitiveScreenActive by vm.isSensitiveScreenActive.collectAsState()

            // Cold-start cross-lock & Decoy Vault security: hold incoming intents until settings & lock state are loaded
            LaunchedEffect(isSettingsLoaded, isLocked, isDecoySessionActive) {
                if (!isSettingsLoaded) return@LaunchedEffect
                if (isLocked || isDecoySessionActive) {
                    // Fail closed: drop any queued cold-start or in-flight mutating triggers while locked or in Decoy Vault
                    pendingColdStartIntent = null
                    openNewNoteTrigger = 0
                    openNewChecklistTrigger = 0
                    directNoteOpenTrigger = null
                    pendingSharedTextTrigger = null
                    pendingSharedImageTrigger = null
                    pendingExternalPdfTrigger = null
                    vm.cancelPendingExternalDocumentImports()
                } else {
                    pendingColdStartIntent?.let { deferred ->
                        pendingColdStartIntent = null
                        handleWidgetIntent(deferred)
                    }
                }
            }

            // Recents snapshot privacy (API 33+) without blocking user screenshots (Stage 3P contract):
            // Hide Recents preview whenever App Lock is enabled, the vault is locked,
            // or a sensitive view (24-char Recovery Key dialog / unlocked Secret Note) is active.
            LaunchedEffect(isSecurityEnabledRaw, isLocked, isSensitiveScreenActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setRecentsScreenshotEnabled(!(isSecurityEnabledRaw || isLocked || isSensitiveScreenActive))
                }
            }

            LaunchedEffect(settings.themeMode) {
                val isDark = settings.themeMode != MoriyumiThemeMode.LIGHT &&
                    settings.themeMode != MoriyumiThemeMode.OFFICE_WORD
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                )
            }

            val effectiveLanguage = remember(isSettingsLoaded, settings.appLanguage) {
                val activeTag = if (isSettingsLoaded) {
                    settings.appLanguage
                } else {
                    com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(applicationContext)
                }
                com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(applicationContext, activeTag)
            }

            MoriyumiAppTheme(
                mode = settings.themeMode,
                reduceMotion = settings.reduceMotion || settings.resolvedMotionPreset != com.moryjin.moriyumi.core.model.VaelithMotionPreset.FULL,
                hapticsPreset = settings.resolvedHapticsPreset,
                languageTag = effectiveLanguage.tag,
            ) {
                val rootStage = when {
                    !isSettingsLoaded -> 0
                    isLocked -> 1
                    else -> 2
                }
                AnimatedContent(
                    targetState = rootStage,
                    transitionSpec = {
                        if (settings.reduceMotion) {
                            fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                        } else {
                            (fadeIn(tween(240, easing = MoriyumiMotion.EaseOut)) + scaleIn(initialScale = 0.985f, animationSpec = tween(240, easing = MoriyumiMotion.EaseOut)))
                                .togetherWith(fadeOut(tween(160, easing = MoriyumiMotion.EaseOut)))
                        }
                    },
                    label = "rootStageReveal",
                ) { stageCode ->
                if (stageCode == 0) {
                    // VÆLITH Architectural Splash (also enforces SEC-07 cold-start lock hold)
                    val c = MoriyumiTheme.colors
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(c.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Image(
                                painter = painterResource(id = com.moryjin.moriyumi.core.ui.R.drawable.ic_vaelith_emblem),
                                contentDescription = "VÆLITH",
                                modifier = Modifier.size(84.dp),
                            )
                            Text(
                                text = com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 5.sp,
                                ),
                                color = c.foreground,
                            )
                            Text(
                                text = com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.TAGLINE_EN,
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                                color = c.muted,
                            )
                        }
                    }
                } else if (stageCode == 1) {
                    LockScreenOverlay(
                        biometricEnabled = settings.biometricEnabled,
                        recoveryKeyEnabled = settings.recoveryKeyEnabled,
                        onVerifyPin = { pin -> vm.verifyPinAndUnlock(pin) },
                        onTriggerBiometric = { promptBiometricUnlock() },
                        onRecoverWithKey = { recoveryKey, newPin ->
                            vm.recoverVaultWithRecoveryKey(recoveryKey, newPin)
                        },
                    )
                } else {
                    MoriyumiShell(
                        vm = vm,
                        quickNewNoteTrigger = openNewNoteTrigger,
                        quickNewChecklistTrigger = openNewChecklistTrigger,
                        deepLinkTabTrigger = deepLinkTabTrigger,
                        directNoteOpenTrigger = directNoteOpenTrigger,
                        pendingSharedTextTrigger = pendingSharedTextTrigger,
                        pendingSharedImageTrigger = pendingSharedImageTrigger,
                        pendingExternalPdfTrigger = pendingExternalPdfTrigger,
                        onConsumeQuickNewNote = { openNewNoteTrigger = 0 },
                        onConsumeQuickNewChecklist = { openNewChecklistTrigger = 0 },
                        onConsumeDeepLinkTab = { deepLinkTabTrigger = null },
                        onConsumeDirectNoteOpen = { directNoteOpenTrigger = null },
                        onConsumeSharedText = { pendingSharedTextTrigger = null },
                        onConsumeSharedImage = { pendingSharedImageTrigger = null },
                        onConsumeExternalPdf = { pendingExternalPdfTrigger = null },
                    )
                }
                }
            }
        }
    }

    private var pendingColdStartIntent: Intent? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(incoming: Intent?) {
        if (incoming == null) return
        val action = runCatching { incoming.action }.getOrNull() ?: return
        // Cross-lock & Decoy Vault security: fail closed before settings load, while vault is locked, or during Decoy session
        val vaultUnavailable = !::vm.isInitialized ||
            !vm.isSettingsLoaded.value ||
            vm.isLocked.value ||
            vm.isDecoySessionActive.value
        val isMutatingOrDirectAction = action == Intent.ACTION_SEND ||
            action == Intent.ACTION_VIEW ||
            action == MoriyumiQuickNoteWidget.ACTION_QUICK_NEW_NOTE ||
            action == ACTION_NEW_CHECKLIST ||
            action == ACTION_OPEN_NOTE
        if (vaultUnavailable && isMutatingOrDirectAction) {
            incoming.action = null
            return
        }
        when (action) {
            MoriyumiQuickNoteWidget.ACTION_QUICK_NEW_NOTE -> openNewNoteTrigger += 1
            ACTION_NEW_CHECKLIST -> openNewChecklistTrigger += 1
            ACTION_OPEN_FOREST -> deepLinkTabTrigger = ((deepLinkTabTrigger?.first ?: 0) + 1) to MoriyumiTab.FOREST.route
            ACTION_OPEN_GRAPH -> deepLinkTabTrigger = ((deepLinkTabTrigger?.first ?: 0) + 1) to MoriyumiTab.GRAPH.route
            ACTION_OPEN_CALENDAR -> deepLinkTabTrigger = ((deepLinkTabTrigger?.first ?: 0) + 1) to "calendar"
            ACTION_OPEN_INK -> deepLinkTabTrigger = ((deepLinkTabTrigger?.first ?: 0) + 1) to "ink_notebooks"
            ACTION_OPEN_NOTE -> {
                val rawNoteId = runCatching { incoming.getStringExtra(EXTRA_OPEN_NOTE_ID) }.getOrNull()
                val targetId = IntentInputValidator.validateNoteId(rawNoteId)
                if (targetId != null) {
                    directNoteOpenTrigger = ((directNoteOpenTrigger?.first ?: 0) + 1) to targetId
                }
            }
            Intent.ACTION_SEND -> {
                val mime = runCatching { incoming.type }.getOrNull().orEmpty()
                if (mime.startsWith("text/", ignoreCase = true)) {
                    val rawText = runCatching {
                        incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                            ?: incoming.getStringExtra(Intent.EXTRA_TEXT)
                    }.getOrNull()
                    val rawSubject = runCatching {
                        incoming.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()
                            ?: incoming.getStringExtra(Intent.EXTRA_SUBJECT)
                    }.getOrNull()
                    IntentInputValidator.validateSharedText(
                        mimeType = mime,
                        rawText = rawText,
                        rawSubject = rawSubject,
                    ).onSuccess { (safeText, safeSubject) ->
                        pendingSharedTextTrigger = ((pendingSharedTextTrigger?.first ?: 0) + 1) to (safeText to safeSubject)
                    }.onFailure { err ->
                        Toast.makeText(this, err.message ?: tr("تعذر قبول النص المشارك"), Toast.LENGTH_SHORT).show()
                    }
                } else if (mime.startsWith("image/", ignoreCase = true)) {
                    val imgUri = runCatching {
                        androidx.core.content.IntentCompat.getParcelableExtra(
                            incoming,
                            Intent.EXTRA_STREAM,
                            android.net.Uri::class.java,
                        )
                    }.getOrNull()
                    if (imgUri != null) {
                        val resolvedMime = runCatching { contentResolver.getType(imgUri) }.getOrNull()
                        IntentInputValidator.validateSharedImageUri(
                            declaredMime = mime,
                            scheme = imgUri.scheme,
                            authority = imgUri.authority,
                            appPackageName = packageName,
                            resolvedMime = resolvedMime,
                        ).onSuccess {
                            pendingSharedImageTrigger = ((pendingSharedImageTrigger?.first ?: 0) + 1) to imgUri
                        }.onFailure { err ->
                            Toast.makeText(this, err.message ?: tr("تعذر قبول الصورة المشاركة"), Toast.LENGTH_SHORT).show()
                        }
                    }
                } else if (mime.equals("application/pdf", ignoreCase = true)) {
                    val pdfUri = runCatching {
                        androidx.core.content.IntentCompat.getParcelableExtra(
                            incoming,
                            Intent.EXTRA_STREAM,
                            android.net.Uri::class.java,
                        )
                    }.getOrNull()
                    if (pdfUri != null) {
                        val resolvedMime = runCatching { contentResolver.getType(pdfUri) }.getOrNull()
                        IntentInputValidator.validateExternalDocumentUri(
                            declaredMime = mime,
                            scheme = pdfUri.scheme,
                            authority = pdfUri.authority,
                            appPackageName = packageName,
                            resolvedMime = resolvedMime,
                        ).onSuccess { kind ->
                            if (kind == IntentInputValidator.ExternalDocumentKind.PDF) {
                                runCatching {
                                    contentResolver.takePersistableUriPermission(
                                        pdfUri,
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                    )
                                }
                                val displayName = resolveExternalDisplayName(pdfUri, fallback = tr("مستند PDF"))
                                pendingExternalPdfTrigger = ((pendingExternalPdfTrigger?.first ?: 0) + 1) to (pdfUri to displayName)
                            }
                        }.onFailure { err ->
                            Toast.makeText(this, err.message ?: tr("تعذر فتح ملف PDF"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val docUri = runCatching { incoming.data }.getOrNull()
                if (docUri != null) {
                    val declaredMime = runCatching { incoming.type }.getOrNull()
                    val resolvedMime = runCatching { contentResolver.getType(docUri) }.getOrNull()
                    IntentInputValidator.validateExternalDocumentUri(
                        declaredMime = declaredMime,
                        scheme = docUri.scheme,
                        authority = docUri.authority,
                        appPackageName = packageName,
                        resolvedMime = resolvedMime,
                    ).onSuccess { kind ->
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                docUri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        when (kind) {
                            IntentInputValidator.ExternalDocumentKind.PDF -> {
                                val displayName = resolveExternalDisplayName(docUri, fallback = tr("مستند PDF"))
                                pendingExternalPdfTrigger = ((pendingExternalPdfTrigger?.first ?: 0) + 1) to (docUri to displayName)
                            }
                            IntentInputValidator.ExternalDocumentKind.DOCX,
                            IntentInputValidator.ExternalDocumentKind.TEXT_OR_MARKDOWN,
                            -> {
                                // Hand off directly to ViewModel's sequential viewModelScope queue so
                                // Compose recomposition or rotation can never cancel an in-flight import.
                                vm.enqueueExternalDocumentImport(docUri)
                            }
                        }
                    }.onFailure { err ->
                        Toast.makeText(this, err.message ?: tr("تعذر فتح الملف"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        // Clear consumed action so configuration changes / activity recreation never replay mutating intents
        incoming.action = null
    }

    private fun resolveExternalDisplayName(uri: android.net.Uri, fallback: String): String {
        val raw = runCatching {
            contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        return raw
            ?.replace("\u0000", "")
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            ?.take(180)
            ?.ifBlank { null }
            ?: fallback
    }

    companion object {
        const val ACTION_OPEN_FOREST = "com.moryjin.moriyumi.ACTION_OPEN_FOREST"
        const val ACTION_OPEN_GRAPH = "com.moryjin.moriyumi.ACTION_OPEN_GRAPH"
        const val ACTION_OPEN_NOTE = "com.moryjin.moriyumi.ACTION_OPEN_NOTE"
        const val EXTRA_OPEN_NOTE_ID = "extra_open_note_id"
        const val ACTION_NEW_CHECKLIST = "com.moryjin.moriyumi.ACTION_NEW_CHECKLIST"
        const val ACTION_OPEN_INK = "com.moryjin.moriyumi.ACTION_OPEN_INK"
        const val ACTION_OPEN_CALENDAR = "com.moryjin.moriyumi.ACTION_OPEN_CALENDAR"
    }

    override fun onStart() {
        super.onStart()
        if (::vm.isInitialized) vm.onAppReturnedToForeground()
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        if (::vm.isInitialized) vm.onAppMovedToBackground()
    }

    override fun onResume() {
        super.onResume()
        if (::vm.isInitialized) {
            vm.checkAutoLockOnResume()
        }
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (::vm.isInitialized) vm.recordUserActivity()
    }

    private fun promptBiometricUnlock() {
        lifecycleScope.launch {
            val remLockMs = vm.remainingLockoutMsNow()
            if (remLockMs > 0L) {
                val remSec = ((remLockMs + 999L) / 1000L).coerceAtLeast(1L)
                Toast.makeText(
                    this@MainActivity,
                    trf("تم تقييد المحاولات مؤقتاً — انتظر %1\$s ثانية", remSec),
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }
            val decryptCipher = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                vm.storage.secretKeyManager.prepareBiometricDecryptCipher()
            }
            if (decryptCipher == null) {
                Toast.makeText(this@MainActivity, tr("يرجى استخدام الرمز السري لإعادة مزامنة البصمة"), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val executor = ContextCompat.getMainExecutor(this@MainActivity)
            val prompt = BiometricPrompt(
                this@MainActivity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        vm.unlockWithBiometricSuccess(result.cryptoObject?.cipher) { ok ->
                            if (!ok) {
                                Toast.makeText(
                                    this@MainActivity,
                                    tr("يرجى استخدام الرمز السري لإعادة مزامنة البصمة"),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(tr("فتح خزنة VÆLITH"))
                .setSubtitle(tr("استخدم بصمة الإصبع أو الوجه للوصول إلى ملاحظاتك"))
                .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .setNegativeButtonText(tr("استخدام الرمز السري"))
                .build()
            runCatching {
                prompt.authenticate(info, BiometricPrompt.CryptoObject(decryptCipher))
            }.onFailure {
                Toast.makeText(this@MainActivity, tr("يرجى استخدام الرمز السري لإعادة مزامنة البصمة"), Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MoriyumiShell(
    vm: MoriyumiViewModel,
    quickNewNoteTrigger: Int = 0,
    quickNewChecklistTrigger: Int = 0,
    deepLinkTabTrigger: Pair<Int, String>? = null,
    directNoteOpenTrigger: Pair<Int, String>? = null,
    pendingSharedTextTrigger: Pair<Int, Pair<String, String?>>? = null,
    pendingSharedImageTrigger: Pair<Int, android.net.Uri>? = null,
    pendingExternalPdfTrigger: Pair<Int, Pair<android.net.Uri, String>>? = null,
    onConsumeQuickNewNote: () -> Unit = {},
    onConsumeQuickNewChecklist: () -> Unit = {},
    onConsumeDeepLinkTab: () -> Unit = {},
    onConsumeDirectNoteOpen: () -> Unit = {},
    onConsumeSharedText: () -> Unit = {},
    onConsumeSharedImage: () -> Unit = {},
    onConsumeExternalPdf: () -> Unit = {},
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MoriyumiTab.NOTES.route
    val topRoutes = MoriyumiTab.entries.map { it.route }.toSet()
    val phoneBottomRoutes = com.moryjin.moriyumi.core.ui.components.PHONE_PRIMARY_TABS.map { it.route }.toSet()
    val isRtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
    val unlockedSticker by vm.recentUnlockedSticker.collectAsState()
    val dailyGoalBanner by vm.dailyGoalBannerMessage.collectAsState()
    val settings by vm.settings.collectAsState()
    val isSettingsLoaded by vm.isSettingsLoaded.collectAsState()
    val activeAmbientPreset by vm.ambientSounds.activePreset.collectAsState()
    val activeAmbientLayers by vm.ambientSounds.activeMixLayers.collectAsState()
    val sleepRemSec by vm.ambientSounds.sleepRemainingSec.collectAsState()
    val focusSession by vm.focusSession.collectAsState()
    val selectedFolderFilter by vm.selectedFolderFilter.collectAsState()
    val capsuleVisibleNow = settings.interactiveNotchEnabled &&
        !drawerState.isOpen &&
        drawerState.targetValue != DrawerValue.Open &&
        (activeAmbientPreset != com.moryjin.moriyumi.media.AmbientSoundPreset.OFF || focusSession.isActive)
    val capsuleTopReserve by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (capsuleVisibleNow) 52.dp else 0.dp,
        animationSpec = tween(if (settings.reduceMotion) 80 else 220),
        label = "capsuleTopReserve",
    )

    var showQuickSwitcher by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showFocusGoalSheet by remember { mutableStateOf(false) }
    var showSoundscapeHubSheet by remember { mutableStateOf(false) }
    var showNeonStudiosHubSheet by remember { mutableStateOf(false) }
    var showTitleFirstNewNoteDialog by remember { mutableStateOf(false) }
    var showBookCompilerDialog by remember { mutableStateOf(false) }
    var activeExternalPdf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var tabletSelectedNoteId by remember { mutableStateOf<String?>(null) }
    val allSummaries by vm.activeSummaries.collectAsState()
    val shellContext = LocalContext.current

    fun openNoteRoute(id: String) {
        if (id.isBlank() || id == "decoy-note") return
        tabletSelectedNoteId = id
        navController.navigate("editor/$id") {
            launchSingleTop = true
        }
    }

    val documentImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            shellContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        scope.launch {
            Toast.makeText(shellContext, tr("جارٍ استيراد المستند..."), Toast.LENGTH_SHORT).show()
            vm.importDocumentFromUri(uri, vm.selectedFolderFilter.value)
                .onSuccess { (noteId, importedTitle) ->
                    Toast.makeText(shellContext, trf("تم استيراد «%1\$s» بنجاح!", importedTitle), Toast.LENGTH_SHORT).show()
                    openNoteRoute(noteId)
                }
                .onFailure { err ->
                    Toast.makeText(shellContext, err.message ?: tr("تعذر استيراد الملف"), Toast.LENGTH_LONG).show()
                }
        }
    }

    fun launchDocumentImporter() {
        vm.markExternalPickerOrShareInFlight()
        documentImportLauncher.launch(
            arrayOf(
                "text/markdown",
                "text/plain",
                "application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "*/*",
            ),
        )
    }

    fun navigateTopTab(tab: MoriyumiTab) {
        navController.navigate(tab.route) {
            popUpTo(MoriyumiTab.NOTES.route) { saveState = false }
            launchSingleTop = true
            restoreState = false
        }
    }

    LaunchedEffect(quickNewNoteTrigger) {
        if (quickNewNoteTrigger <= 0) return@LaunchedEffect
        onConsumeQuickNewNote()
        if (vm.isDecoySessionActive.value) return@LaunchedEffect
        scope.launch {
            val id = vm.createNewNote()
            openNoteRoute(id)
        }
    }

    LaunchedEffect(quickNewChecklistTrigger) {
        if (quickNewChecklistTrigger <= 0) return@LaunchedEffect
        onConsumeQuickNewChecklist()
        if (vm.isDecoySessionActive.value) return@LaunchedEffect
        scope.launch {
            val id = vm.createChecklistNote()
            openNoteRoute(id)
        }
    }

    LaunchedEffect(directNoteOpenTrigger) {
        val targetId = directNoteOpenTrigger?.second ?: return@LaunchedEffect
        onConsumeDirectNoteOpen()
        if (vm.isDecoySessionActive.value) return@LaunchedEffect
        openNoteRoute(targetId)
    }

    LaunchedEffect(pendingSharedTextTrigger) {
        val payload = pendingSharedTextTrigger?.second ?: return@LaunchedEffect
        onConsumeSharedText()
        if (vm.isDecoySessionActive.value) return@LaunchedEffect
        scope.launch {
            val id = vm.createNoteFromSharedText(payload.first, payload.second)
            Toast.makeText(shellContext, tr("تم التقاط النص المشترك داخل فاليث"), Toast.LENGTH_SHORT).show()
            openNoteRoute(id)
        }
    }

    LaunchedEffect(pendingSharedImageTrigger) {
        val imgUri = pendingSharedImageTrigger?.second ?: return@LaunchedEffect
        onConsumeSharedImage()
        if (vm.isDecoySessionActive.value) return@LaunchedEffect
        scope.launch {
            val id = vm.createOrAttachSharedImage(imgUri)
            if (id != null) {
                Toast.makeText(shellContext, tr("تم حفظ الصورة محلياً داخل ملاحظة جديدة"), Toast.LENGTH_SHORT).show()
                openNoteRoute(id)
            }
        }
    }

    LaunchedEffect(pendingExternalPdfTrigger) {
        val payload = pendingExternalPdfTrigger?.second ?: return@LaunchedEffect
        onConsumeExternalPdf()
        if (vm.isDecoySessionActive.value) return@LaunchedEffect
        activeExternalPdf = payload.first.toString() to payload.second
    }

    LaunchedEffect(vm) {
        vm.externalDocImportEvents.collect { event ->
            if (vm.isLocked.value || vm.isDecoySessionActive.value) return@collect
            when (event) {
                MoriyumiViewModel.ExternalDocumentImportEvent.Started -> {
                    Toast.makeText(shellContext, tr("جارٍ استيراد المستند..."), Toast.LENGTH_SHORT).show()
                }
                is MoriyumiViewModel.ExternalDocumentImportEvent.Succeeded -> {
                    Toast.makeText(shellContext, trf("تم استيراد «%1\$s» بنجاح!", event.title), Toast.LENGTH_SHORT).show()
                    openNoteRoute(event.noteId)
                }
                is MoriyumiViewModel.ExternalDocumentImportEvent.Failed -> {
                    Toast.makeText(shellContext, event.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LaunchedEffect(deepLinkTabTrigger) {
        val targetRoute = deepLinkTabTrigger?.second ?: return@LaunchedEffect
        onConsumeDeepLinkTab()
        val tab = MoriyumiTab.entries.firstOrNull { it.route == targetRoute }
        if (tab != null) {
            navigateTopTab(tab)
        } else {
            navController.navigate(targetRoute) { launchSingleTop = true }
        }
    }

    // Parallax scale & rounded corners coupled live to the Obsidian Drawer glide
    val drawerWidthPx = with(LocalDensity.current) { 312.dp.toPx() }
    val drawerOffset = drawerState.currentOffset
    val drawerFraction = if (reduceMotion) {
        0f
    } else if (drawerOffset.isNaN()) {
        if (drawerState.isOpen) 1f else 0f
    } else {
        (1f - (abs(drawerOffset) / drawerWidthPx).coerceIn(0f, 1f))
    }

    val shouldComposeDrawerContent = drawerState.isOpen ||
        drawerState.targetValue == DrawerValue.Open ||
        drawerState.isAnimationRunning

    val activeLocaleKey = com.moryjin.moriyumi.core.ui.i18n.LocalVaelithLanguage.current

    key(activeLocaleKey) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentRoute in topRoutes,
        drawerContent = {
            if (shouldComposeDrawerContent) {
                ObsidianVaultDrawerContent(
                    vm = vm,
                    onCloseDrawer = { scope.launch { drawerState.close() } },
                    onSelectWorkspaceFilter = { navigateTopTab(MoriyumiTab.NOTES) },
                    onOpenNote = { id -> openNoteRoute(id) },
                    onOpenDailyNote = {
                        scope.launch {
                            val id = vm.openOrCreateDailyNote()
                            openNoteRoute(id)
                        }
                    },
                    onOpenGraph = { navigateTopTab(MoriyumiTab.GRAPH) },
                    onOpenForest = { navigateTopTab(MoriyumiTab.FOREST) },
                    onOpenDiagrams = { navigateTopTab(MoriyumiTab.DIAGRAMS) },
                    onOpenCalendar = { navController.navigate("calendar") { launchSingleTop = true } },
                    onOpenInkNotebooks = { navController.navigate("ink_notebooks") { launchSingleTop = true } },
                    onOpenFlashcards = { navController.navigate("flashcards") { launchSingleTop = true } },
                    onOpenRewards = { navigateTopTab(MoriyumiTab.REWARDS) },
                    onOpenQuickSwitcher = { showQuickSwitcher = true },
                    onOpenTemplates = { showTemplatesDialog = true },
                    onOpenBookCompiler = { showBookCompilerDialog = true },
                    onImportDocument = { launchDocumentImporter() },
                    onOpenFolders = { navController.navigate("folders") },
                    onOpenTrash = { navController.navigate("trash") },
                    onOpenSettings = { navigateTopTab(MoriyumiTab.SETTINGS) },
                    onOpenFocusTimer = { showFocusGoalSheet = true },
                    onCreateNote = {
                        if (settings.askTitleBeforeNewNote) {
                            showTitleFirstNewNoteDialog = true
                        } else {
                            scope.launch {
                                val id = vm.createNewNote()
                                openNoteRoute(id)
                            }
                        }
                    },
                )
            } else {
                androidx.compose.material3.ModalDrawerSheet(
                    modifier = Modifier
                        .width(316.dp)
                        .fillMaxHeight(),
                ) {}
            }
        },
    ) {
        SharedTransitionLayout {
            val sharedScope = this
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.background)
                    .graphicsLayer {
                        val s = 1f - drawerFraction * 0.055f
                        scaleX = s
                        scaleY = s
                    }
                    .clip(RoundedCornerShape((drawerFraction * 26f).dp))
                    .statusBarsPadding(),
            ) {
                val isTablet = maxWidth >= 600.dp
                val isExpandedTablet = maxWidth >= 840.dp

                Row(modifier = Modifier.fillMaxSize().padding(top = capsuleTopReserve)) {
                    if (isTablet) {
                        AtelierTabletNavigationRail(
                            currentRoute = currentRoute,
                            onSelect = { tab -> navigateTopTab(tab) },
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = MoriyumiTab.NOTES.route,
                        enterTransition = { enterTransition(topRoutes, isRtlLayout) },
                        exitTransition = { exitTransition(topRoutes, isRtlLayout) },
                        popEnterTransition = { popEnterTransition(topRoutes, isRtlLayout) },
                        popExitTransition = { popExitTransition(topRoutes, isRtlLayout) },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(MoriyumiTab.NOTES.route) {
                            if (isExpandedTablet) {
                                // True Two-Pane Master-Detail Tablet Studio (sharedBounds disabled to prevent cross-pane teleportation!)
                                val activeSplitId = tabletSelectedNoteId
                                    ?.takeIf { id -> allSummaries.any { it.id == id } }
                                    ?: allSummaries.firstOrNull()?.id
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(modifier = Modifier.width(360.dp).fillMaxHeight().clipToBounds()) {
                                        NotesStudioScreen(
                                            vm = vm,
                                            sharedTransitionScope = sharedScope,
                                            animatedVisibilityScope = this@composable,
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            onOpenQuickSwitcher = { showQuickSwitcher = true },
                                            onOpenTemplates = { showTemplatesDialog = true },
                                            onImportDocument = { launchDocumentImporter() },
                                            onOpenNote = { id -> tabletSelectedNoteId = id },
                                            onOpenFolders = { navController.navigate("folders") },
                                            onOpenTrash = { navController.navigate("trash") },
                                            onOpenFocusTimer = { showFocusGoalSheet = true },
                                            onOpenSoundscapes = { showSoundscapeHubSheet = true },
                                            onOpenNeonStudios = { showNeonStudiosHubSheet = true },
                                            onOpenInkNotebooks = { navController.navigate("ink_notebooks") { launchSingleTop = true } },
                                            enableSharedTransitions = false,
                                        )
                                    }
                                    VerticalDivider(color = c.border)
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                                        if (activeSplitId != null) {
                                            androidx.compose.runtime.key(activeSplitId) {
                                                NoteEditorScreen(
                                                    noteId = activeSplitId,
                                                    vm = vm,
                                                    sharedTransitionScope = sharedScope,
                                                    animatedVisibilityScope = this@composable,
                                                    onBack = { tabletSelectedNoteId = null },
                                                    onOpenNote = { targetId -> tabletSelectedNoteId = targetId },
                                                    onOpenFocusTimer = { showFocusGoalSheet = true },
                                                    onOpenSoundscapes = { showSoundscapeHubSheet = true },
                                                    enableSharedTransitions = false,
                                                )
                                            }
                                        } else {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text(tr("اختر ملاحظة من القائمة أو أنشئ ملاحظة جديدة"), style = MaterialTheme.typography.titleMedium, color = c.muted)
                                            }
                                        }
                                    }
                                }
                            } else {
                                NotesStudioScreen(
                                    vm = vm,
                                    sharedTransitionScope = sharedScope,
                                    animatedVisibilityScope = this,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onOpenQuickSwitcher = { showQuickSwitcher = true },
                                    onOpenTemplates = { showTemplatesDialog = true },
                                    onImportDocument = { launchDocumentImporter() },
                                    onOpenNote = { id -> openNoteRoute(id) },
                                    onOpenFolders = { navController.navigate("folders") },
                                    onOpenTrash = { navController.navigate("trash") },
                                    onOpenFocusTimer = { showFocusGoalSheet = true },
                                    onOpenSoundscapes = { showSoundscapeHubSheet = true },
                                    onOpenNeonStudios = { showNeonStudiosHubSheet = true },
                                    onOpenInkNotebooks = { navController.navigate("ink_notebooks") { launchSingleTop = true } },
                                )
                            }
                        }

                        composable(MoriyumiTab.FOREST.route) {
                            IdeaForestScreen(
                                vm = vm,
                                onOpenNote = { id -> openNoteRoute(id) },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                            )
                        }

                        composable(MoriyumiTab.DIAGRAMS.route) {
                            DiagramStudioScreen(
                                vm = vm,
                                onOpenNote = { id -> openNoteRoute(id) },
                                onBack = { navigateTopTab(MoriyumiTab.NOTES) },
                            )
                        }

                        composable(MoriyumiTab.GRAPH.route) {
                            KnowledgeGraphScreen(
                                vm = vm,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenQuickSwitcher = { showQuickSwitcher = true },
                                onOpenNote = { id -> openNoteRoute(id) },
                            )
                        }

                        composable(MoriyumiTab.REWARDS.route) {
                            GamificationScreen(
                                vm = vm,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenNote = { id -> openNoteRoute(id) },
                            )
                        }

                        composable(MoriyumiTab.SETTINGS.route) {
                            SettingsScreen(
                                vm = vm,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenFolders = { navController.navigate("folders") },
                                onOpenTrash = { navController.navigate("trash") },
                                onOpenFocusTimer = { showFocusGoalSheet = true },
                                onOpenSoundscapes = { showSoundscapeHubSheet = true },
                            )
                        }

                        composable(
                            route = "editor/{noteId}",
                            arguments = listOf(navArgument("noteId") { type = NavType.StringType }),
                        ) { entry ->
                            val noteId = entry.arguments?.getString("noteId").orEmpty()
                            NoteEditorScreen(
                                noteId = noteId,
                                vm = vm,
                                sharedTransitionScope = sharedScope,
                                animatedVisibilityScope = this,
                                onBack = { navController.popBackStack() },
                                onOpenNote = { targetId -> openNoteRoute(targetId) },
                                onOpenFocusTimer = { showFocusGoalSheet = true },
                                onOpenSoundscapes = { showSoundscapeHubSheet = true },
                            )
                        }

                        composable("folders") {
                            FoldersAndTagsScreen(vm = vm, onBack = { navController.popBackStack() })
                        }

                        composable("trash") {
                            TrashScreen(vm = vm, onBack = { navController.popBackStack() })
                        }

                        composable("calendar") {
                            CalendarAndJournalScreen(
                                vm = vm,
                                onBack = { navController.popBackStack() },
                                onOpenNote = { id -> openNoteRoute(id) },
                            )
                        }

                        composable("ink_notebooks") {
                            InkNotebooksHubScreen(
                                vm = vm,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable("flashcards") {
                            FlashcardsStudyScreen(
                                vm = vm,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    val sticker = unlockedSticker
                    if (sticker != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(16.dp)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = c.surfaceTint,
                            border = BorderStroke(1.dp, c.primary),
                            shadowElevation = 8.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = trf("فتحت شارة جديدة: %1\$s (+%2\$s XP)", tr(sticker.nameAr), sticker.rarity.xpBonus),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { vm.dismissStickerBanner() }) {
                                    Text(tr("رائع"), color = c.foreground)
                                }
                            }
                        }
                    }

                    val goalMsg = dailyGoalBanner
                    if (goalMsg != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 16.dp, vertical = if (unlockedSticker != null) 78.dp else 16.dp)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = c.surface,
                            border = BorderStroke(1.2.dp, c.success),
                            shadowElevation = 8.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = goalMsg,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.success,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { vm.dismissDailyGoalBanner() }) {
                                    Text(tr("ممتاز"), color = c.foreground)
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isTablet && !settings.simpleModeEnabled && currentRoute in phoneBottomRoutes,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(tween(220, easing = MoriyumiMotion.EaseOut)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(tween(160, easing = MoriyumiMotion.EaseOut)) { it / 2 } + fadeOut(tween(140)),
                    ) {
                        AtelierFloatingBottomBar(
                            currentRoute = currentRoute,
                            onSelect = { tab -> navigateTopTab(tab) },
                        )
                    }
                    }
                }
            }
        }
    }

    // Isolate each conditional overlay and the Notch Capsule in its own explicit Compose key group
    // so Kotlin 2.1 + R8 ControlFlowGroupOptimization can never collide sibling remembered-lambda
    // slot groups (fixes live R8 ClassCastException when toggling BookCompilerDialog / sheets).
    key("overlay_quick_switcher") {
        if (showQuickSwitcher) {
            QuickSwitcherDialog(
                vm = vm,
                onDismiss = { showQuickSwitcher = false },
                onOpenNote = { id -> openNoteRoute(id) },
                onCreateNoteWithTitle = { newTitle ->
                    scope.launch {
                        val id = vm.openOrCreateNoteByTitle(newTitle)
                        openNoteRoute(id)
                    }
                },
                onRunDailyNote = {
                    scope.launch {
                        val id = vm.openOrCreateDailyNote()
                        openNoteRoute(id)
                    }
                },
                onOpenGraph = { navigateTopTab(MoriyumiTab.GRAPH) },
                onOpenTemplates = { showTemplatesDialog = true },
                onOpenBookCompiler = { showBookCompilerDialog = true },
                onImportDocument = { launchDocumentImporter() },
            )
        }
    }

    key("overlay_title_first_new_note") {
        if (showTitleFirstNewNoteDialog) {
            NewNoteTitleFirstDialog(
                onConfirmCreate = { explicitTitle, tpl ->
                    showTitleFirstNewNoteDialog = false
                    scope.launch {
                        val id = vm.createNoteWithTitleAndTemplate(
                            explicitTitle = explicitTitle,
                            template = tpl,
                            folderId = vm.selectedFolderFilter.value,
                        )
                        openNoteRoute(id)
                    }
                },
                onOpenAllTemplates = {
                    showTitleFirstNewNoteDialog = false
                    showTemplatesDialog = true
                },
                onDismiss = { showTitleFirstNewNoteDialog = false },
            )
        }
    }

    key("overlay_book_compiler") {
        if (showBookCompilerDialog) {
            BookCompilerDialog(
                vm = vm,
                initialFolderId = selectedFolderFilter,
                onDismiss = { showBookCompilerDialog = false },
            )
        }
    }

    key("overlay_templates_picker") {
        if (showTemplatesDialog) {
            TemplatesPickerDialog(
                onDismiss = { showTemplatesDialog = false },
                onSelectTemplate = { tpl ->
                    scope.launch {
                        val id = vm.createNoteFromTemplate(tpl, folderId = vm.selectedFolderFilter.value)
                        openNoteRoute(id)
                    }
                },
            )
        }
    }

    key("overlay_dynamic_capsule") {
        val capsuleState = remember(activeAmbientPreset, activeAmbientLayers, sleepRemSec, focusSession) {
            if (activeAmbientPreset != com.moryjin.moriyumi.media.AmbientSoundPreset.OFF) {
                val layerSuffix = if (activeAmbientLayers.size > 1) " +${activeAmbientLayers.size - 1}" else ""
                val sleepText = sleepRemSec?.let { sec ->
                    String.format(java.util.Locale.US, "%02d:%02d", sec / 60, sec % 60)
                }
                val focusText = if (focusSession.isActive) {
                    String.format(java.util.Locale.US, "%02d:%02d", focusSession.elapsedSeconds / 60, focusSession.elapsedSeconds % 60)
                } else null
                val timerSuffix = when {
                    sleepText != null && focusText != null -> "$focusText · 🌙 $sleepText"
                    sleepText != null -> sleepText
                    focusText != null -> focusText
                    else -> tr("شغّال")
                }
                com.moryjin.moriyumi.ui.components.VaelithCapsuleState(
                    title = "${tr(activeAmbientPreset.labelAr)}$layerSuffix",
                    subtitle = timerSuffix,
                    isSoundscapeActive = true,
                    isTimerActive = focusSession.isActive,
                    canStop = true,
                )
            } else if (focusSession.isActive) {
                val m = focusSession.elapsedSeconds / 60
                val s = focusSession.elapsedSeconds % 60
                com.moryjin.moriyumi.ui.components.VaelithCapsuleState(
                    title = tr("جلسة تركيز"),
                    subtitle = String.format(java.util.Locale.US, "%02d:%02d", m, s),
                    isSoundscapeActive = false,
                    isTimerActive = true,
                    canStop = true,
                )
            } else {
                null
            }
        }
        com.moryjin.moriyumi.ui.components.VaelithDynamicCapsule(
            state = capsuleState,
            enabled = settings.interactiveNotchEnabled && !drawerState.isOpen && drawerState.targetValue != DrawerValue.Open,
            reduceMotion = settings.reduceMotion,
            onStopAction = {
                if (activeAmbientPreset != com.moryjin.moriyumi.media.AmbientSoundPreset.OFF) {
                    vm.ambientSounds.stop()
                } else if (focusSession.isActive) {
                    vm.stopFocusWritingSession()
                }
            },
            onStopTimerAction = {
                vm.stopFocusWritingSession()
            },
            onOpenHub = {
                if (activeAmbientPreset != com.moryjin.moriyumi.media.AmbientSoundPreset.OFF) {
                    showSoundscapeHubSheet = true
                } else {
                    showFocusGoalSheet = true
                }
            },
            onOpenFocusHub = {
                showFocusGoalSheet = true
            },
        )
    }

    key("overlay_soundscape_hub") {
        if (showSoundscapeHubSheet) {
            com.moryjin.moriyumi.ui.screens.SoundscapeHubSheet(
                vm = vm,
                onDismiss = { showSoundscapeHubSheet = false },
            )
        }
    }

    key("overlay_neon_studios_hub") {
        if (showNeonStudiosHubSheet) {
            com.moryjin.moriyumi.ui.screens.VaelithNeonStudiosHubSheet(
                vm = vm,
                onOpenNote = { id -> openNoteRoute(id) },
                onDismiss = { showNeonStudiosHubSheet = false },
            )
        }
    }

    key("overlay_focus_goal_sheet") {
        if (showFocusGoalSheet) {
            WritingFocusAndGoalSheet(
                vm = vm,
                onDismiss = { showFocusGoalSheet = false },
            )
        }
    }

    key("overlay_external_pdf_viewer") {
        val extPdf = activeExternalPdf
        if (extPdf != null) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { activeExternalPdf = null },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            ) {
                com.moryjin.moriyumi.ui.screens.PdfViewerDialogScreen(
                    uriString = extPdf.first,
                    title = extPdf.second,
                    vm = vm,
                    onClose = { activeExternalPdf = null },
                    onOpenExtractedNote = { newId ->
                        activeExternalPdf = null
                        openNoteRoute(newId)
                    },
                )
            }
        }
    }

    key("overlay_onboarding_tour") {
        if (isSettingsLoaded && !settings.hasCompletedOnboardingTour) {
            OnboardingTourAssistantOverlay(
                vm = vm,
                onFinishTour = {},
            )
        }
    }
    }
}
