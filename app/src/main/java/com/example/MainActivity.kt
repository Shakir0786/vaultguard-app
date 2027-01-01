package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.DataStoreVaultPreferences
import com.example.data.local.VaultDatabase
import com.example.data.repository.VaultRepository
import com.example.security.AuthCapability
import com.example.security.BiometricAuthHelper
import com.example.security.KeystoreCryptoManager
import com.example.ui.LocaleHelper
import com.example.ui.VaultViewModel
import com.example.ui.VaultViewModelFactory
import com.example.ui.screens.AccountEditorSheet
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.ExportBackupPassphraseDialog
import com.example.ui.screens.ImportBackupPassphraseDialog
import com.example.ui.screens.NoteEditorSheet
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.theme.VaultGuardTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

    private val repository: VaultRepository by lazy {
        val db = VaultDatabase.getInstance(applicationContext)
        VaultRepository(
            dao = db.vaultEntryDao(),
            cryptoManager = KeystoreCryptoManager(),
            noteDao = db.vaultNoteDao()
        )
    }

    private val vaultPreferences: DataStoreVaultPreferences by lazy {
        DataStoreVaultPreferences(applicationContext)
    }

    private var appliedLanguageTag: String = ""

    override fun attachBaseContext(newBase: Context) {
        val savedTag = LocaleHelper.getSavedLanguageTag(newBase)
        appliedLanguageTag = savedTag
        super.attachBaseContext(newBase)
        if (savedTag.isNotBlank()) {
            applyOverrideConfiguration(LocaleHelper.buildOverrideConfiguration(savedTag))
        } else {
            LocaleHelper.applyDefaultLocale("")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vaultViewModel: VaultViewModel = viewModel(
                factory = VaultViewModelFactory(repository, vaultPreferences)
            )
            val state by vaultViewModel.uiState.collectAsStateWithLifecycle()
            val layoutDirection = remember(appliedLanguageTag) {
                LocaleHelper.layoutDirectionFor(appliedLanguageTag)
            }

            // One-time migration if a language tag existed in DataStore before SharedPreferences sync
            LaunchedEffect(state.isPrefsLoaded) {
                if (state.isPrefsLoaded && !LocaleHelper.hasSavedLanguagePreference(this@MainActivity)) {
                    LocaleHelper.saveLanguageTagSync(this@MainActivity, state.languageTag)
                    if (state.languageTag != appliedLanguageTag && !isFinishing && !isDestroyed) {
                        vaultViewModel.suppressAutoLockForSystemPicker(true)
                        recreate()
                    }
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirection
            ) {
                VaultGuardTheme(darkTheme = state.isDarkTheme) {
                    VaultGuardApp(
                        activity = this,
                        viewModel = vaultViewModel,
                        onSelectLanguage = { tag ->
                            if (tag != appliedLanguageTag) {
                                lifecycleScope.launch {
                                    LocaleHelper.saveLanguageTagSync(this@MainActivity, tag)
                                    vaultViewModel.persistLanguageTag(tag)
                                    vaultViewModel.suppressAutoLockForSystemPicker(true)
                                    if (!isFinishing && !isDestroyed) {
                                        recreate()
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultGuardApp(
    activity: FragmentActivity,
    viewModel: VaultViewModel,
    onSelectLanguage: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val backupSavedMsg = stringResource(R.string.backup_saved_msg)
    val backupWriteErrorMsg = stringResource(R.string.backup_write_error)
    val backupEmptyFileMsg = stringResource(R.string.backup_empty_file)
    val backupOpenErrorMsg = stringResource(R.string.backup_open_error)
    val backupEncryptErrorMsg = stringResource(R.string.backup_encrypt_error)
    val backupWrongPassphraseMsg = stringResource(R.string.backup_wrong_passphrase)
    val enableLockPromptTitle = stringResource(R.string.enable_lock_prompt_title)
    val enableLockPromptSubtitle = stringResource(R.string.enable_lock_prompt_subtitle)
    val disableLockPromptTitle = stringResource(R.string.disable_lock_prompt_title)
    val disableLockPromptSubtitle = stringResource(R.string.disable_lock_prompt_subtitle)
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var showSetupLockDialog by remember { mutableStateOf(false) }
    var isInForeground by remember { mutableStateOf(true) }
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var pendingExportPayload by remember { mutableStateOf<String?>(null) }
    var pendingImportContent by remember { mutableStateOf<String?>(null) }
    var importErrorText by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.isPrefsLoaded, state.isScreenshotBlockEnabled) {
        if (state.isPrefsLoaded) {
            if (state.isScreenshotBlockEnabled) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        viewModel.suppressAutoLockForSystemPicker(false)
        val payload = pendingExportPayload
        pendingExportPayload = null
        if (uri != null && payload != null) {
            coroutineScope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open destination file")
                    }
                }
                statusMessage = if (writeResult.isSuccess) {
                    backupSavedMsg
                } else {
                    backupWriteErrorMsg
                }
            }
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.suppressAutoLockForSystemPicker(false)
        if (uri != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: error("Unable to read selected file")
                    }
                }
                readResult.onSuccess { content ->
                    if (content.isBlank()) {
                        statusMessage = backupEmptyFileMsg
                    } else {
                        importErrorText = null
                        pendingImportContent = content
                    }
                }.onFailure {
                    statusMessage = backupOpenErrorMsg
                }
            }
        }
    }

    SideEffect {
        val useDarkBar = (state.isPrefsLoaded && state.isAppLockEnabled && !state.isUnlocked) ||
            state.isDarkTheme
        activity.enableEdgeToEdge(
            statusBarStyle = if (useDarkBar) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            },
            navigationBarStyle = if (useDarkBar) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
        )
    }

    val promptTitle = stringResource(R.string.lock_prompt_title)
    val promptSubtitle = stringResource(R.string.lock_prompt_subtitle)

    val launchUnlock: (Boolean) -> Unit = { isAuto ->
        viewModel.refreshCapability(context)
        if (BiometricAuthHelper.checkCapability(context) == AuthCapability.Ready) {
            viewModel.onAuthenticationStarted(isAutoPrompt = isAuto)
            BiometricAuthHelper.promptUnlock(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                onSuccess = { viewModel.onAuthenticationSucceeded() },
                onError = { code, message ->
                    val isCanceled = code == BiometricPrompt.ERROR_USER_CANCELED ||
                        code == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        code == BiometricPrompt.ERROR_CANCELED
                    viewModel.onAuthenticationError(message, isUserCanceled = isCanceled)
                }
            )
        }
    }

    val openSecuritySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
        if (intent.resolveActivity(activity.packageManager) != null) {
            activity.startActivity(intent)
        } else {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    val handleToggleAppLock: (Boolean) -> Unit = { enable ->
        viewModel.refreshCapability(context)
        val capability = BiometricAuthHelper.checkCapability(context)
        if (enable) {
            if (capability == AuthCapability.Ready) {
                BiometricAuthHelper.promptUnlock(
                    activity = activity,
                    title = enableLockPromptTitle,
                    subtitle = enableLockPromptSubtitle,
                    onSuccess = { viewModel.setAppLockEnabled(true) },
                    onError = { _, _ -> }
                )
            } else {
                showSetupLockDialog = true
            }
        } else {
            if (capability == AuthCapability.Ready) {
                BiometricAuthHelper.promptUnlock(
                    activity = activity,
                    title = disableLockPromptTitle,
                    subtitle = disableLockPromptSubtitle,
                    onSuccess = { viewModel.setAppLockEnabled(false) },
                    onError = { _, _ -> }
                )
            } else {
                viewModel.setAppLockEnabled(false)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isInForeground = true
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_STOP -> {
                    isInForeground = false
                    if (!activity.isChangingConfigurations) {
                        viewModel.onAppBackgrounded()
                    }
                }
                Lifecycle.Event.ON_RESUME -> viewModel.refreshCapability(context)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Automatically prompt biometric / phone screen lock when App Lock is enabled and vault is locked
    LaunchedEffect(
        isInForeground,
        state.isPrefsLoaded,
        state.isAppLockEnabled,
        state.isUnlocked,
        state.isAuthenticating,
        state.hasAutoPromptedThisLock,
        state.authCapability
    ) {
        if (isInForeground &&
            state.isPrefsLoaded &&
            state.isAppLockEnabled &&
            !state.isUnlocked &&
            !state.isAuthenticating &&
            !state.hasAutoPromptedThisLock &&
            state.authCapability == AuthCapability.Ready
        ) {
            launchUnlock(true)
        }
    }

    if (!state.isPrefsLoaded) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize())
        }
    } else if (state.isAppLockEnabled && !state.isUnlocked) {
        AppLockScreen(
            authCapability = state.authCapability,
            authError = state.authError,
            isAuthenticating = state.isAuthenticating,
            onUnlockClick = { launchUnlock(false) },
            onOpenSecuritySettings = openSecuritySettings,
            onRetryCapability = {
                viewModel.refreshCapability(context)
                launchUnlock(false)
            }
        )
    } else {
        VaultHomeScreen(
            state = state,
            onSelectTab = viewModel::selectTab,
            onToggleTheme = viewModel::toggleTheme,
            onSelectLanguage = onSelectLanguage,
            onToggleAppLock = handleToggleAppLock,
            onSelectAutoLockSeconds = viewModel::setAutoLockSeconds,
            onToggleScreenshotBlock = viewModel::setScreenshotBlockEnabled,
            onExportBackupClick = { showExportPassphraseDialog = true },
            onImportBackupClick = {
                viewModel.suppressAutoLockForSystemPicker(true)
                importFileLauncher.launch(arrayOf("*/*"))
            },
            statusMessage = statusMessage,
            onStatusMessageConsumed = { statusMessage = null },
            onLockClick = {
                if (state.isAppLockEnabled &&
                    BiometricAuthHelper.checkCapability(context) == AuthCapability.Ready
                ) {
                    viewModel.lockVault()
                    launchUnlock(false)
                    true
                } else {
                    false
                }
            },
            onSearchQueryChange = viewModel::updateSearchQuery,
            onSelectCategory = viewModel::selectCategory,
            onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
            onCardClick = viewModel::openAccountActions,
            onDismissActions = viewModel::dismissAccountActions,
            onAddClick = viewModel::openAddEditor,
            onEditClick = viewModel::openEditEditor,
            onDeleteClick = viewModel::requestDelete,
            onDismissDelete = viewModel::dismissDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onNoteClick = viewModel::openNoteActions,
            onDismissNoteActions = viewModel::dismissNoteActions,
            onAddNoteClick = viewModel::openAddNoteEditor,
            onEditNoteClick = viewModel::openEditNoteEditor,
            onToggleNotePin = viewModel::toggleNotePin,
            onDeleteNoteClick = viewModel::requestDeleteNote,
            onDismissDeleteNote = viewModel::dismissDeleteNote,
            onConfirmDeleteNote = viewModel::confirmDeleteNote
        )

        val editor = state.editorState
        if (editor != null) {
            AccountEditorSheet(
                editorState = editor,
                onUpdate = viewModel::updateEditorField,
                onGeneratePassword = viewModel::generatePasswordInEditor,
                onSave = viewModel::saveEditorAccount,
                onDismiss = viewModel::closeEditor
            )
        }

        val noteEditor = state.noteEditorState
        if (noteEditor != null) {
            NoteEditorSheet(
                editorState = noteEditor,
                onUpdate = viewModel::updateNoteEditorField,
                onSave = viewModel::saveNote,
                onDismiss = viewModel::closeNoteEditor
            )
        }

        if (showExportPassphraseDialog) {
            ExportBackupPassphraseDialog(
                onConfirm = { passphrase ->
                    showExportPassphraseDialog = false
                    coroutineScope.launch {
                        val result = viewModel.createBackupPayload(passphrase)
                        result.onSuccess { payload ->
                            pendingExportPayload = payload
                            val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            viewModel.suppressAutoLockForSystemPicker(true)
                            exportFileLauncher.launch("VaultGuard_${timestamp}.vgbackup")
                        }.onFailure {
                            statusMessage = backupEncryptErrorMsg
                        }
                    }
                },
                onDismiss = { showExportPassphraseDialog = false }
            )
        }

        val importContent = pendingImportContent
        if (importContent != null) {
            ImportBackupPassphraseDialog(
                errorText = importErrorText,
                onConfirm = { passphrase ->
                    coroutineScope.launch {
                        val result = viewModel.restoreBackupPayload(importContent, passphrase)
                        result.onSuccess { summary ->
                            pendingImportContent = null
                            importErrorText = null
                            statusMessage = if (summary.skippedDuplicates > 0) {
                                resources.getString(
                                    R.string.backup_restored_with_skipped_msg,
                                    summary.accountsImported,
                                    summary.notesImported,
                                    summary.skippedDuplicates
                                )
                            } else {
                                resources.getString(
                                    R.string.backup_restored_msg,
                                    summary.accountsImported,
                                    summary.notesImported
                                )
                            }
                        }.onFailure {
                            importErrorText = backupWrongPassphraseMsg
                        }
                    }
                },
                onDismiss = {
                    pendingImportContent = null
                    importErrorText = null
                }
            )
        }

        if (showSetupLockDialog) {
            AlertDialog(
                onDismissRequest = { showSetupLockDialog = false },
                title = { Text(text = stringResource(R.string.setup_screen_lock_title)) },
                text = { Text(text = stringResource(R.string.setup_screen_lock_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showSetupLockDialog = false
                            openSecuritySettings()
                        }
                    ) {
                        Text(text = stringResource(R.string.open_security_settings))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSetupLockDialog = false }) {
                        Text(text = stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}
