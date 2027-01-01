package com.example.ui

import android.content.Context
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.VaultPreferenceSource
import com.example.data.local.VaultUserPrefs
import com.example.data.repository.BackupImportSummary
import com.example.data.repository.VaultRepository
import com.example.domain.model.VaultAccount
import com.example.domain.model.VaultCategory
import com.example.domain.model.VaultNote
import com.example.security.AuthCapability
import com.example.security.BiometricAuthHelper
import com.example.security.PasswordGenOptions
import com.example.security.PasswordGenerator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VaultTab(val label: String) {
    PASSWORDS("Passwords"),
    NOTEBOOK("Notebook")
}

data class AccountEditorState(
    val editingId: Long = 0L,
    val title: String = "",
    val username: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val website: String = "",
    val category: VaultCategory = VaultCategory.LOGIN,
    val notes: String = "",
    val titleError: String? = null,
    val usernameError: String? = null,
    val passwordError: String? = null,
    @StringRes val titleErrorRes: Int? = null,
    @StringRes val usernameErrorRes: Int? = null,
    @StringRes val passwordErrorRes: Int? = null,
    val showGenerator: Boolean = false,
    val genOptions: PasswordGenOptions = PasswordGenOptions(),
    val createdAt: Long = System.currentTimeMillis()
) {
    val isEditing: Boolean get() = editingId != 0L
}

data class NoteEditorState(
    val editingId: Long = 0L,
    val title: String = "",
    val content: String = "",
    val isPinned: Boolean = false,
    val titleError: String? = null,
    val contentError: String? = null,
    @StringRes val titleErrorRes: Int? = null,
    @StringRes val contentErrorRes: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isEditing: Boolean get() = editingId != 0L
}

data class VaultUiState(
    val isPrefsLoaded: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val autoLockSeconds: Int = 60,
    val isScreenshotBlockEnabled: Boolean = false,
    val languageTag: String = "",
    val isUnlocked: Boolean = false,
    val isAuthenticating: Boolean = false,
    val hasAutoPromptedThisLock: Boolean = false,
    val authCapability: AuthCapability = AuthCapability.Ready,
    val authError: String? = null,
    val isDarkTheme: Boolean = false,
    val activeTab: VaultTab = VaultTab.PASSWORDS,
    val searchQuery: String = "",
    val selectedCategory: VaultCategory? = null,
    val accounts: List<VaultAccount> = emptyList(),
    val totalCount: Int = 0,
    val notes: List<VaultNote> = emptyList(),
    val totalNotesCount: Int = 0,
    val revealedPasswordIds: Set<Long> = emptySet(),
    val selectedAccountForActions: VaultAccount? = null,
    val selectedNoteForActions: VaultNote? = null,
    val editorState: AccountEditorState? = null,
    val noteEditorState: NoteEditorState? = null,
    val pendingDelete: VaultAccount? = null,
    val pendingDeleteNote: VaultNote? = null
)

class VaultViewModel(
    private val repository: VaultRepository,
    private val preferencesSource: VaultPreferenceSource? = null,
    private val elapsedTimeProvider: () -> Long = { SystemClock.elapsedRealtime() }
) : ViewModel() {

    private val _isPrefsLoaded = MutableStateFlow(preferencesSource == null)
    private val _isUnlocked = MutableStateFlow(preferencesSource == null)
    private val _isAuthenticating = MutableStateFlow(false)
    private val _hasAutoPrompted = MutableStateFlow(false)
    private val _authCapability = MutableStateFlow<AuthCapability>(AuthCapability.Ready)
    private val _authError = MutableStateFlow<String?>(null)
    private val _fallbackPrefs = MutableStateFlow(VaultUserPrefs())
    private val _activeTab = MutableStateFlow(VaultTab.PASSWORDS)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow<VaultCategory?>(null)
    private val _revealedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _selectedAccountForActions = MutableStateFlow<VaultAccount?>(null)
    private val _selectedNoteForActions = MutableStateFlow<VaultNote?>(null)
    private val _editorState = MutableStateFlow<AccountEditorState?>(null)
    private val _noteEditorState = MutableStateFlow<NoteEditorState?>(null)
    private val _pendingDelete = MutableStateFlow<VaultAccount?>(null)
    private val _pendingDeleteNote = MutableStateFlow<VaultNote?>(null)

    private var currentAppLockEnabled: Boolean = false
    private var currentAutoLockSeconds: Int = 60
    private var backgroundedAtMs: Long? = null
    private var autoLockJob: Job? = null
    private var suppressNextBackgroundLock: Boolean = false

    private val prefsFlow: StateFlow<VaultUserPrefs> = (preferencesSource?.preferences ?: _fallbackPrefs)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = VaultUserPrefs()
        )

    init {
        if (preferencesSource != null) {
            viewModelScope.launch {
                val initial = preferencesSource.preferences.first()
                currentAppLockEnabled = initial.isAppLockEnabled
                currentAutoLockSeconds = initial.autoLockSeconds
                _isUnlocked.value = !initial.isAppLockEnabled
                _isPrefsLoaded.value = true
            }
        }
    }

    private val allAccountsFlow: StateFlow<List<VaultAccount>> = repository.observeAccounts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val allNotesFlow: StateFlow<List<VaultNote>> = repository.observeNotes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val lockStateFlow = combine(
        _isUnlocked,
        _isAuthenticating,
        _hasAutoPrompted,
        _authCapability,
        _authError
    ) { unlocked, authenticating, autoPrompted, capability, error ->
        LockMeta(unlocked, authenticating, autoPrompted, capability, error)
    }

    private val gateMetaFlow = combine(
        _isPrefsLoaded,
        prefsFlow,
        lockStateFlow
    ) { loaded, prefs, lockMeta ->
        GateMeta(loaded, prefs, lockMeta)
    }

    private val filterStateFlow = combine(
        _searchQuery,
        _selectedCategory,
        _revealedIds,
        _editorState,
        _pendingDelete
    ) { query, category, revealed, editor, pendingDelete ->
        FilterMeta(query, category, revealed, editor, pendingDelete)
    }

    private val notebookMetaFlow = combine(
        _activeTab,
        _selectedNoteForActions,
        _noteEditorState,
        _pendingDeleteNote
    ) { tab, selectedNote, noteEditor, pendingDeleteNote ->
        NotebookMeta(tab, selectedNote, noteEditor, pendingDeleteNote)
    }

    private val uiExtrasFlow = combine(
        _selectedAccountForActions,
        notebookMetaFlow
    ) { selectedAccount, notebookMeta ->
        selectedAccount to notebookMeta
    }

    val uiState: StateFlow<VaultUiState> = combine(
        gateMetaFlow,
        filterStateFlow,
        uiExtrasFlow,
        allAccountsFlow,
        allNotesFlow
    ) { gateMeta, filterMeta, (selectedAccount, notebookMeta), allAccounts, allNotes ->
        val lockMeta = gateMeta.lockMeta
        val prefs = gateMeta.prefs
        currentAppLockEnabled = prefs.isAppLockEnabled
        currentAutoLockSeconds = prefs.autoLockSeconds
        val effectiveUnlocked = gateMeta.loaded && lockMeta.unlocked

        val q = filterMeta.query.trim()
        val visibleAccounts = if (!effectiveUnlocked) {
            emptyList()
        } else {
            allAccounts.filter { account ->
                val matchesCategory = filterMeta.category == null || account.category == filterMeta.category
                val matchesQuery = q.isEmpty() ||
                    account.title.contains(q, ignoreCase = true) ||
                    account.username.contains(q, ignoreCase = true) ||
                    account.email.contains(q, ignoreCase = true) ||
                    account.phone.contains(q, ignoreCase = true) ||
                    account.website.contains(q, ignoreCase = true)
                matchesCategory && matchesQuery
            }
        }

        val visibleNotes = if (!effectiveUnlocked) {
            emptyList()
        } else {
            allNotes.filter { note ->
                q.isEmpty() ||
                    note.title.contains(q, ignoreCase = true) ||
                    note.content.contains(q, ignoreCase = true)
            }
        }

        val syncedSelectedAccount = selectedAccount?.let { sel ->
            allAccounts.firstOrNull { it.id == sel.id }
        }
        val syncedSelectedNote = notebookMeta.selectedNote?.let { sel ->
            allNotes.firstOrNull { it.id == sel.id }
        }

        VaultUiState(
            isPrefsLoaded = gateMeta.loaded,
            isAppLockEnabled = prefs.isAppLockEnabled,
            autoLockSeconds = prefs.autoLockSeconds,
            isScreenshotBlockEnabled = prefs.isScreenshotBlockEnabled,
            languageTag = prefs.languageTag,
            isUnlocked = effectiveUnlocked,
            isAuthenticating = lockMeta.authenticating,
            hasAutoPromptedThisLock = lockMeta.autoPrompted,
            authCapability = lockMeta.capability,
            authError = lockMeta.error,
            isDarkTheme = prefs.isDarkTheme,
            activeTab = notebookMeta.tab,
            searchQuery = filterMeta.query,
            selectedCategory = filterMeta.category,
            accounts = visibleAccounts,
            totalCount = if (effectiveUnlocked) allAccounts.size else 0,
            notes = visibleNotes,
            totalNotesCount = if (effectiveUnlocked) allNotes.size else 0,
            revealedPasswordIds = if (effectiveUnlocked) filterMeta.revealed else emptySet(),
            selectedAccountForActions = if (effectiveUnlocked) syncedSelectedAccount else null,
            selectedNoteForActions = if (effectiveUnlocked) syncedSelectedNote else null,
            editorState = if (effectiveUnlocked) filterMeta.editor else null,
            noteEditorState = if (effectiveUnlocked) notebookMeta.noteEditor else null,
            pendingDelete = if (effectiveUnlocked) filterMeta.pendingDelete else null,
            pendingDeleteNote = if (effectiveUnlocked) notebookMeta.pendingDeleteNote else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VaultUiState(
            isPrefsLoaded = preferencesSource == null,
            isUnlocked = preferencesSource == null
        )
    )

    fun selectTab(tab: VaultTab) {
        _activeTab.value = tab
        _searchQuery.value = ""
    }

    fun toggleTheme() {
        val nextValue = !prefsFlow.value.isDarkTheme
        if (preferencesSource != null) {
            viewModelScope.launch {
                preferencesSource.setDarkTheme(nextValue)
            }
        } else {
            _fallbackPrefs.update { it.copy(isDarkTheme = nextValue) }
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        currentAppLockEnabled = enabled
        autoLockJob?.cancel()
        autoLockJob = null
        backgroundedAtMs = null
        if (preferencesSource != null) {
            viewModelScope.launch {
                preferencesSource.setAppLockEnabled(enabled)
            }
        } else {
            _fallbackPrefs.update { it.copy(isAppLockEnabled = enabled) }
        }
        if (!enabled) {
            _isUnlocked.value = true
            _authError.value = null
            _hasAutoPrompted.value = false
        } else {
            _isUnlocked.value = true
            _hasAutoPrompted.value = true
        }
    }

    fun setAutoLockSeconds(seconds: Int) {
        val sanitized = seconds.coerceIn(0, 3600)
        currentAutoLockSeconds = sanitized
        if (preferencesSource != null) {
            viewModelScope.launch {
                preferencesSource.setAutoLockSeconds(sanitized)
            }
        } else {
            _fallbackPrefs.update { it.copy(autoLockSeconds = sanitized) }
        }
    }

    fun setScreenshotBlockEnabled(enabled: Boolean) {
        if (preferencesSource != null) {
            viewModelScope.launch {
                preferencesSource.setScreenshotBlockEnabled(enabled)
            }
        } else {
            _fallbackPrefs.update { it.copy(isScreenshotBlockEnabled = enabled) }
        }
    }

    fun setLanguageTag(tag: String) {
        if (preferencesSource != null) {
            viewModelScope.launch {
                preferencesSource.setLanguageTag(tag)
            }
        } else {
            _fallbackPrefs.update { it.copy(languageTag = tag) }
        }
    }

    suspend fun persistLanguageTag(tag: String) {
        if (preferencesSource != null) {
            preferencesSource.setLanguageTag(tag)
        } else {
            _fallbackPrefs.update { it.copy(languageTag = tag) }
        }
    }

    fun suppressAutoLockForSystemPicker(suppress: Boolean = true) {
        suppressNextBackgroundLock = suppress
    }

    suspend fun createBackupPayload(passphrase: String): Result<String> = runCatching {
        repository.exportEncryptedBackup(passphrase)
    }

    suspend fun restoreBackupPayload(
        backupContent: String,
        passphrase: String
    ): Result<BackupImportSummary> = runCatching {
        repository.importEncryptedBackup(backupContent, passphrase)
    }

    fun refreshCapability(context: Context) {
        _authCapability.value = BiometricAuthHelper.checkCapability(context)
    }

    fun onAuthenticationStarted(isAutoPrompt: Boolean = false) {
        _isAuthenticating.value = true
        _authError.value = null
        if (isAutoPrompt) {
            _hasAutoPrompted.value = true
        }
    }

    fun onAuthenticationSucceeded() {
        autoLockJob?.cancel()
        autoLockJob = null
        backgroundedAtMs = null
        _isAuthenticating.value = false
        _isUnlocked.value = true
        _authError.value = null
    }

    fun onAuthenticationError(message: String, isUserCanceled: Boolean) {
        _isAuthenticating.value = false
        _isUnlocked.value = false
        _authError.value = if (isUserCanceled) null else message
    }

    fun lockVault() {
        lockVaultInternal(autoPrompted = true)
    }

    private fun lockVaultInternal(autoPrompted: Boolean) {
        autoLockJob?.cancel()
        autoLockJob = null
        backgroundedAtMs = null
        _isUnlocked.value = false
        _isAuthenticating.value = false
        _hasAutoPrompted.value = autoPrompted
        _revealedIds.value = emptySet()
        _selectedAccountForActions.value = null
        _selectedNoteForActions.value = null
        _editorState.value = null
        _noteEditorState.value = null
        _pendingDelete.value = null
        _pendingDeleteNote.value = null
        _authError.value = null
    }

    fun onAppBackgrounded() {
        _revealedIds.value = emptySet()
        if (_isAuthenticating.value) return
        if (suppressNextBackgroundLock) return
        if (currentAppLockEnabled && _isUnlocked.value) {
            val timeoutSec = currentAutoLockSeconds
            if (timeoutSec <= 0) {
                lockVaultInternal(autoPrompted = false)
            } else {
                backgroundedAtMs = elapsedTimeProvider()
                autoLockJob?.cancel()
                autoLockJob = viewModelScope.launch {
                    delay(timeoutSec * 1_000L)
                    if (currentAppLockEnabled && _isUnlocked.value && backgroundedAtMs != null) {
                        lockVaultInternal(autoPrompted = false)
                    }
                }
            }
        }
    }

    fun onAppForegrounded() {
        autoLockJob?.cancel()
        autoLockJob = null
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        if (_isAuthenticating.value) return
        if (currentAppLockEnabled && _isUnlocked.value && bgAt != null) {
            val elapsedMs = (elapsedTimeProvider() - bgAt).coerceAtLeast(0L)
            if (elapsedMs >= currentAutoLockSeconds * 1_000L) {
                lockVaultInternal(autoPrompted = false)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: VaultCategory?) {
        _selectedCategory.value = category
    }

    fun togglePasswordVisibility(id: Long) {
        _revealedIds.update { current ->
            if (id in current) current - id else current + id
        }
    }

    fun openAccountActions(account: VaultAccount) {
        _selectedAccountForActions.value = account
    }

    fun dismissAccountActions() {
        _selectedAccountForActions.value = null
    }

    fun openAddEditor() {
        _selectedAccountForActions.value = null
        _editorState.value = AccountEditorState()
    }

    fun openEditEditor(account: VaultAccount) {
        _selectedAccountForActions.value = null
        _editorState.value = AccountEditorState(
            editingId = account.id,
            title = account.title,
            username = account.username,
            email = account.email,
            phone = account.phone,
            password = account.password,
            website = account.website,
            category = account.category,
            notes = account.notes,
            createdAt = account.createdAt
        )
    }

    fun closeEditor() {
        _editorState.value = null
    }

    fun updateEditorField(transform: (AccountEditorState) -> AccountEditorState) {
        _editorState.update { current -> current?.let(transform) }
    }

    fun generatePasswordInEditor() {
        _editorState.update { current ->
            current?.copy(
                password = PasswordGenerator.generate(current.genOptions),
                passwordError = null,
                passwordErrorRes = null
            )
        }
    }

    fun saveEditorAccount() {
        val current = _editorState.value ?: return
        val titleErrRes = if (current.title.isBlank()) R.string.err_service_required else null
        val userErrRes = if (current.username.isBlank()) R.string.err_username_required else null
        val passErrRes = if (current.password.isEmpty()) R.string.err_password_required else null

        if (titleErrRes != null || userErrRes != null || passErrRes != null) {
            _editorState.value = current.copy(
                titleErrorRes = titleErrRes,
                usernameErrorRes = userErrRes,
                passwordErrorRes = passErrRes
            )
            return
        }

        viewModelScope.launch {
            repository.saveAccount(
                VaultAccount(
                    id = current.editingId,
                    title = current.title,
                    username = current.username,
                    email = current.email,
                    phone = current.phone,
                    password = current.password,
                    website = current.website,
                    category = current.category,
                    notes = current.notes,
                    createdAt = current.createdAt
                )
            )
            _editorState.value = null
        }
    }

    fun requestDelete(account: VaultAccount) {
        _selectedAccountForActions.value = null
        _pendingDelete.value = account
    }

    fun dismissDelete() {
        _pendingDelete.value = null
    }

    fun confirmDelete() {
        val target = _pendingDelete.value ?: return
        _pendingDelete.value = null
        viewModelScope.launch {
            repository.deleteAccount(target.id)
        }
    }

    fun openNoteActions(note: VaultNote) {
        _selectedNoteForActions.value = note
    }

    fun dismissNoteActions() {
        _selectedNoteForActions.value = null
    }

    fun openAddNoteEditor() {
        _selectedNoteForActions.value = null
        _noteEditorState.value = NoteEditorState()
    }

    fun openEditNoteEditor(note: VaultNote) {
        _selectedNoteForActions.value = null
        _noteEditorState.value = NoteEditorState(
            editingId = note.id,
            title = note.title,
            content = note.content,
            isPinned = note.isPinned,
            createdAt = note.createdAt
        )
    }

    fun closeNoteEditor() {
        _noteEditorState.value = null
    }

    fun updateNoteEditorField(transform: (NoteEditorState) -> NoteEditorState) {
        _noteEditorState.update { current -> current?.let(transform) }
    }

    fun saveNote() {
        val current = _noteEditorState.value ?: return
        val titleErrRes = if (current.title.isBlank()) R.string.err_note_title_required else null
        val contentErrRes = if (current.content.isBlank()) R.string.err_note_content_required else null

        if (titleErrRes != null || contentErrRes != null) {
            _noteEditorState.value = current.copy(
                titleErrorRes = titleErrRes,
                contentErrorRes = contentErrRes
            )
            return
        }

        viewModelScope.launch {
            repository.saveNote(
                VaultNote(
                    id = current.editingId,
                    title = current.title,
                    content = current.content,
                    isPinned = current.isPinned,
                    createdAt = current.createdAt
                )
            )
            _noteEditorState.value = null
        }
    }

    fun toggleNotePin(note: VaultNote) {
        viewModelScope.launch {
            repository.saveNote(note.copy(isPinned = !note.isPinned))
        }
    }

    fun requestDeleteNote(note: VaultNote) {
        _selectedNoteForActions.value = null
        _pendingDeleteNote.value = note
    }

    fun dismissDeleteNote() {
        _pendingDeleteNote.value = null
    }

    fun confirmDeleteNote() {
        val target = _pendingDeleteNote.value ?: return
        _pendingDeleteNote.value = null
        viewModelScope.launch {
            repository.deleteNote(target.id)
        }
    }

    private data class LockMeta(
        val unlocked: Boolean,
        val authenticating: Boolean,
        val autoPrompted: Boolean,
        val capability: AuthCapability,
        val error: String?
    )

    private data class GateMeta(
        val loaded: Boolean,
        val prefs: VaultUserPrefs,
        val lockMeta: LockMeta
    )

    private data class FilterMeta(
        val query: String,
        val category: VaultCategory?,
        val revealed: Set<Long>,
        val editor: AccountEditorState?,
        val pendingDelete: VaultAccount?
    )

    private data class NotebookMeta(
        val tab: VaultTab,
        val selectedNote: VaultNote?,
        val noteEditor: NoteEditorState?,
        val pendingDeleteNote: VaultNote?
    )
}

class VaultViewModelFactory(
    private val repository: VaultRepository,
    private val preferencesSource: VaultPreferenceSource? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(VaultViewModel::class.java)) {
            return VaultViewModel(repository, preferencesSource) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
