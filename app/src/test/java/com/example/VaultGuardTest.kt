package com.example

import android.content.Context
import android.util.Base64
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VaultDatabase
import com.example.data.repository.VaultRepository
import com.example.domain.model.VaultAccount
import com.example.domain.model.VaultCategory
import com.example.domain.model.VaultNote
import com.example.security.CryptoManager
import com.example.security.PasswordGenOptions
import com.example.security.PasswordGenerator
import com.example.security.PasswordStrength
import com.example.ui.LocaleHelper
import com.example.ui.VaultTab
import com.example.ui.VaultViewModel
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class TestAesGcmCryptoManager : CryptoManager {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
        init(256)
    }.generateKey()

    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = iv + cipherBytes
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(encodedCiphertext: String): String {
        if (encodedCiphertext.isEmpty()) return ""
        val combined = Base64.decode(encodedCiphertext, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, 12)
        val cipherBytes = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultGuardTest {

    private lateinit var database: VaultDatabase
    private lateinit var repository: VaultRepository
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = VaultRepository(
            dao = database.vaultEntryDao(),
            cryptoManager = TestAesGcmCryptoManager(),
            noteDao = database.vaultNoteDao(),
            cryptoDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `password generator honors length and character sets`() {
        val pwd = PasswordGenerator.generate(
            PasswordGenOptions(
                length = 20,
                includeUppercase = true,
                includeLowercase = true,
                includeDigits = true,
                includeSymbols = true
            )
        )
        assertEquals(20, pwd.length)
        assertTrue(pwd.any { it.isUpperCase() })
        assertTrue(pwd.any { it.isLowerCase() })
        assertTrue(pwd.any { it.isDigit() })
        assertTrue(pwd.any { !it.isLetterOrDigit() })
        assertEquals(PasswordStrength.EXCELLENT, PasswordGenerator.evaluateStrength(pwd))
    }

    @Test
    fun `repository stores encrypted password in Room and decrypts on read`() = runTest {
        val id = repository.saveAccount(
            VaultAccount(
                title = "Proton Mail",
                username = "@alex_proton",
                email = "alex@proton.me",
                phone = "+1-555-0192",
                password = "MySuperSecretPassword#99",
                website = "https://mail.proton.me",
                category = VaultCategory.LOGIN,
                notes = "Recovery code 4412"
            )
        )

        val storedRow = database.vaultEntryDao().getById(id)!!
        assertNotEquals("MySuperSecretPassword#99", storedRow.encryptedPassword)
        assertFalse(storedRow.encryptedPassword.contains("MySuperSecretPassword"))
        assertNotEquals("Recovery code 4412", storedRow.encryptedNotes)

        val decryptedList = repository.observeAccounts().first()
        assertEquals(1, decryptedList.size)
        assertEquals("alex@proton.me", decryptedList.first().email)
        assertEquals("+1-555-0192", decryptedList.first().phone)
        assertEquals("MySuperSecretPassword#99", decryptedList.first().password)
        assertEquals("Recovery code 4412", decryptedList.first().notes)
    }

    @Test
    fun `viewModel opens unlocked, masks passwords on background, and hides entries when manually locked`() = runTest {
        val id = repository.saveAccount(
            VaultAccount(
                title = "GitHub",
                username = "octocat",
                password = "SecretToken!1234",
                category = VaultCategory.WORK
            )
        )

        val viewModel = VaultViewModel(repository)
        val collectJob = launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        // Starts unlocked and loads saved accounts
        val initialState = viewModel.uiState.first { it.isUnlocked && it.accounts.size == 1 }
        assertTrue(initialState.isUnlocked)
        assertEquals(1, initialState.accounts.size)

        // Toggle password visibility
        viewModel.togglePasswordVisibility(id)
        val revealedState = viewModel.uiState.first { id in it.revealedPasswordIds }
        assertTrue(id in revealedState.revealedPasswordIds)

        // Backgrounding masks revealed passwords without blocking access
        viewModel.onAppBackgrounded()
        val maskedState = viewModel.uiState.first { it.revealedPasswordIds.isEmpty() }
        assertTrue(maskedState.isUnlocked)
        assertTrue(maskedState.revealedPasswordIds.isEmpty())

        // Manual lock hides accounts until re-authenticated
        viewModel.lockVault()
        val lockedState = viewModel.uiState.first { !it.isUnlocked }
        assertFalse(lockedState.isUnlocked)
        assertTrue(lockedState.accounts.isEmpty())

        // Re-authentication restores access
        viewModel.onAuthenticationSucceeded()
        val unlockedAgain = viewModel.uiState.first { it.isUnlocked && it.accounts.size == 1 }
        assertTrue(unlockedAgain.isUnlocked)
        assertEquals(1, unlockedAgain.accounts.size)

        // Toggle Dark/Light theme
        assertFalse(viewModel.uiState.value.isDarkTheme)
        viewModel.toggleTheme()
        val darkState = viewModel.uiState.first { it.isDarkTheme }
        assertTrue(darkState.isDarkTheme)

        // Opening account actions on card click
        viewModel.openAccountActions(unlockedAgain.accounts.first())
        val actionState = viewModel.uiState.first { it.selectedAccountForActions != null }
        assertEquals(id, actionState.selectedAccountForActions?.id)

        collectJob.cancel()
    }

    @Test
    fun `notebook encrypts notes at rest and supports create edit pin and delete`() = runTest {
        val noteId = repository.saveNote(
            VaultNote(
                title = "Bank Recovery Codes",
                content = "Code 1: 8821\nCode 2: 9914",
                isPinned = true
            )
        )

        val storedNote = database.vaultNoteDao().getNoteById(noteId)!!
        assertNotEquals("Bank Recovery Codes", storedNote.encryptedTitle)
        assertFalse(storedNote.encryptedContent.contains("8821"))

        val viewModel = VaultViewModel(repository)
        val collectJob = launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        viewModel.selectTab(VaultTab.NOTEBOOK)
        val noteState = viewModel.uiState.first {
            it.activeTab == VaultTab.NOTEBOOK && it.notes.size == 1
        }
        assertEquals("Bank Recovery Codes", noteState.notes.first().title)
        assertTrue(noteState.notes.first().isPinned)

        viewModel.requestDeleteNote(noteState.notes.first())
        viewModel.confirmDeleteNote()
        val afterDelete = viewModel.uiState.first { it.totalNotesCount == 0 }
        assertTrue(afterDelete.notes.isEmpty())

        // Backgrounding while App Lock is disabled keeps vault unlocked and masks passwords
        viewModel.onAppBackgrounded()
        val unlockedBackground = viewModel.uiState.first { it.revealedPasswordIds.isEmpty() }
        assertTrue(unlockedBackground.isUnlocked)
        assertFalse(unlockedBackground.isAppLockEnabled)

        // Enabling App Lock with Immediate (0s) auto-lock locks right on background
        viewModel.setAppLockEnabled(true)
        viewModel.setAutoLockSeconds(0)
        viewModel.onAppBackgrounded()
        val lockedOnBg = viewModel.uiState.first { !it.isUnlocked }
        assertFalse(lockedOnBg.isUnlocked)
        assertTrue(lockedOnBg.accounts.isEmpty())

        // Re-authentication restores access
        viewModel.onAuthenticationSucceeded()
        val restored = viewModel.uiState.first { it.isUnlocked }
        assertTrue(restored.isUnlocked)

        // Disabling App Lock opens without lock
        viewModel.setAppLockEnabled(false)
        assertFalse(viewModel.uiState.first { !it.isAppLockEnabled }.isAppLockEnabled)

        collectJob.cancel()
    }

    @Test
    fun `encrypted backup export and import restores accounts and notes offline and skips duplicates`() = runTest {
        repository.saveAccount(
            VaultAccount(
                title = "Bank Portal",
                username = "alex99",
                email = "alex@example.com",
                phone = "+91-9876543210",
                password = "UltraSecretBankPass!42",
                website = "https://bank.example.com",
                category = VaultCategory.FINANCE,
                notes = "PIN hint"
            )
        )
        repository.saveNote(
            VaultNote(
                title = "Emergency Codes",
                content = "Recovery 1122-3344",
                isPinned = true
            )
        )

        val backupPayload = repository.exportEncryptedBackup("BackupPass#2027")
        assertTrue(backupPayload.contains("VAULTGUARD_BACKUP_V1"))
        assertFalse(backupPayload.contains("UltraSecretBankPass!42"))
        assertFalse(backupPayload.contains("Recovery 1122-3344"))

        // Fresh target database simulates a new phone or factory reset
        val context = ApplicationProvider.getApplicationContext<Context>()
        val targetDb = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val targetRepo = VaultRepository(
                dao = targetDb.vaultEntryDao(),
                cryptoManager = TestAesGcmCryptoManager(),
                noteDao = targetDb.vaultNoteDao(),
                cryptoDispatcher = testDispatcher
            )

            // Wrong passphrase fails
            val wrongPassResult = runCatching {
                targetRepo.importEncryptedBackup(backupPayload, "WrongPass")
            }
            assertTrue(wrongPassResult.isFailure)

            // Correct passphrase restores everything
            val summary = targetRepo.importEncryptedBackup(backupPayload, "BackupPass#2027")
            assertEquals(1, summary.accountsImported)
            assertEquals(1, summary.notesImported)
            assertEquals(0, summary.skippedDuplicates)

            val restoredAccounts = targetRepo.observeAccounts().first()
            val restoredNotes = targetRepo.observeNotes().first()
            assertEquals("UltraSecretBankPass!42", restoredAccounts.first().password)
            assertEquals("alex@example.com", restoredAccounts.first().email)
            assertEquals("Recovery 1122-3344", restoredNotes.first().content)
            assertTrue(restoredNotes.first().isPinned)

            // Re-importing the same backup skips duplicates cleanly
            val secondSummary = targetRepo.importEncryptedBackup(backupPayload, "BackupPass#2027")
            assertEquals(0, secondSummary.accountsImported)
            assertEquals(0, secondSummary.notesImported)
            assertEquals(2, secondSummary.skippedDuplicates)
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `autoLock timer locks after configured background duration and toggles screenshot block`() = runTest {
        var fakeElapsedMs = 10_000L
        val viewModel = VaultViewModel(
            repository = repository,
            elapsedTimeProvider = { fakeElapsedMs }
        )
        val collectJob = launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        viewModel.uiState.first { it.isUnlocked }
        viewModel.setAppLockEnabled(true)
        assertEquals(60, viewModel.uiState.first { it.isAppLockEnabled }.autoLockSeconds)

        // Foreground return before 60s keeps vault unlocked
        viewModel.onAppBackgrounded()
        fakeElapsedMs = 45_000L
        viewModel.onAppForegrounded()
        assertTrue(viewModel.uiState.value.isUnlocked)

        // Foreground return after >= 60s locks the vault
        viewModel.onAppBackgrounded()
        fakeElapsedMs = 105_000L
        viewModel.onAppForegrounded()
        assertFalse(viewModel.uiState.first { !it.isUnlocked }.isUnlocked)

        // Screenshot block toggle updates state
        assertFalse(viewModel.uiState.value.isScreenshotBlockEnabled)
        viewModel.setScreenshotBlockEnabled(true)
        assertTrue(viewModel.uiState.first { it.isScreenshotBlockEnabled }.isScreenshotBlockEnabled)

        collectJob.cancel()
    }

    @Test
    fun `localeHelper covers 16 worldwide languages with RTL support and viewModel switches language`() = runTest {
        val tags = LocaleHelper.supportedLanguages.map { it.tag }
        assertTrue(tags.contains(""))
        assertEquals(17, tags.size)
        listOf("en", "hi", "ar", "bn", "zh-CN", "fr", "de", "id", "it", "ja", "ko", "pt", "ru", "es", "tr", "ur").forEach { tag ->
            assertTrue("Missing language tag $tag", tag in tags)
        }

        assertEquals(LayoutDirection.Rtl, LocaleHelper.layoutDirectionFor("ar"))
        assertEquals(LayoutDirection.Rtl, LocaleHelper.layoutDirectionFor("ur"))
        assertEquals(LayoutDirection.Ltr, LocaleHelper.layoutDirectionFor("en"))
        assertEquals(LayoutDirection.Ltr, LocaleHelper.layoutDirectionFor("hi"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val hiContext = LocaleHelper.wrapContext(context, "hi")
        assertEquals("पासवर्ड", hiContext.getString(R.string.tab_passwords))
        val arContext = LocaleHelper.wrapContext(context, "ar")
        assertEquals("كلمات المرور", arContext.getString(R.string.tab_passwords))

        val viewModel = VaultViewModel(repository)
        val collectJob = launch(testDispatcher) {
            viewModel.uiState.collect {}
        }

        viewModel.setLanguageTag("hi")
        assertEquals("hi", viewModel.uiState.first { it.languageTag == "hi" }.languageTag)

        viewModel.setLanguageTag("")
        assertEquals("", viewModel.uiState.first { it.languageTag == "" }.languageTag)

        // Sync prefs & override config + auto-lock suppression across recreate
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(LocaleHelper.hasSavedLanguagePreference(appContext))
        LocaleHelper.saveLanguageTagSync(appContext, "ar")
        assertTrue(LocaleHelper.hasSavedLanguagePreference(appContext))
        assertEquals("ar", LocaleHelper.getSavedLanguageTag(appContext))

        val overrideConfig = LocaleHelper.buildOverrideConfiguration("ar")
        assertEquals(android.view.View.LAYOUT_DIRECTION_RTL, overrideConfig.layoutDirection)
        assertEquals(0f, overrideConfig.fontScale, 0.0001f)

        viewModel.setAppLockEnabled(true)
        viewModel.setAutoLockSeconds(0)
        viewModel.suppressAutoLockForSystemPicker(true)
        viewModel.onAppBackgrounded()
        viewModel.onAppForegrounded()
        assertTrue(viewModel.uiState.first().isUnlocked)

        LocaleHelper.saveLanguageTagSync(appContext, "")
        LocaleHelper.applyDefaultLocale("")

        collectJob.cancel()
    }

    @Test
    fun `all 16 locales resolve all plain and formatted string resources cleanly`() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val formattedIds = setOf(
            R.string.security_banner_enabled,
            R.string.delete_confirm_message,
            R.string.delete_note_confirm_message,
            R.string.generator_length,
            R.string.filter_all_count,
            R.string.saved_date,
            R.string.updated_date,
            R.string.menu_vault_summary,
            R.string.timer_min_format,
            R.string.timer_sec_format,
            R.string.backup_restored_msg,
            R.string.backup_restored_with_skipped_msg
        )
        val allStringFields = R.string::class.java.fields.filter { it.type == Int::class.javaPrimitiveType }
        assertTrue(allStringFields.size > 100)

        LocaleHelper.supportedLanguages.forEach { option ->
            val ctx = LocaleHelper.wrapContext(baseContext, option.tag)
            allStringFields.forEach { field ->
                val resId = field.getInt(null)
                if (resId !in formattedIds) {
                    assertTrue(
                        "Blank string for ${field.name} in ${option.tag}",
                        ctx.getString(resId).isNotBlank()
                    )
                }
            }
            assertTrue(ctx.getString(R.string.security_banner_enabled, "1 min").isNotBlank())
            assertTrue(ctx.getString(R.string.delete_confirm_message, "GitHub").isNotBlank())
            assertTrue(ctx.getString(R.string.delete_note_confirm_message, "My Note").isNotBlank())
            assertTrue(ctx.getString(R.string.generator_length, 16).isNotBlank())
            assertTrue(ctx.getString(R.string.filter_all_count, 5).isNotBlank())
            assertTrue(ctx.getString(R.string.saved_date, "Jan 1, 2027").isNotBlank())
            assertTrue(ctx.getString(R.string.updated_date, "Jan 1, 2027").isNotBlank())
            assertTrue(ctx.getString(R.string.menu_vault_summary, 3, 2).isNotBlank())
            assertTrue(ctx.getString(R.string.timer_min_format, 5).isNotBlank())
            assertTrue(ctx.getString(R.string.timer_sec_format, 30).isNotBlank())
            assertTrue(ctx.getString(R.string.backup_restored_msg, 2, 1).isNotBlank())
            assertTrue(ctx.getString(R.string.backup_restored_with_skipped_msg, 2, 1, 1).isNotBlank())
        }
    }
}
