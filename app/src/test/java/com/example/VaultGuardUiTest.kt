package com.example

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VaultDatabase
import com.example.data.repository.VaultRepository
import com.example.security.CryptoManager
import com.example.ui.LocaleHelper
import com.example.ui.VaultViewModel
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.theme.VaultGuardTheme
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class UiTestCryptoManager : CryptoManager {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8)), Base64.NO_WRAP)
    }

    override fun decrypt(encodedCiphertext: String): String {
        if (encodedCiphertext.isEmpty()) return ""
        val combined = Base64.decode(encodedCiphertext, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, combined.copyOfRange(0, 12)))
        return String(cipher.doFinal(combined.copyOfRange(12, combined.size)), StandardCharsets.UTF_8)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultGuardUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var database: VaultDatabase
    private lateinit var repository: VaultRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = VaultRepository(
            dao = database.vaultEntryDao(),
            cryptoManager = UiTestCryptoManager(),
            noteDao = database.vaultNoteDao(),
            cryptoDispatcher = Dispatchers.IO
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `switching language in UI works across LTR, RTL, and System Default without crashing`() {
        val viewModel = VaultViewModel(repository)
        composeTestRule.setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val baseContext = LocalContext.current
            val localizedContext = remember(baseContext, state.languageTag) {
                LocaleHelper.wrapContext(baseContext, state.languageTag)
            }
            val layoutDirection = remember(state.languageTag) {
                LocaleHelper.layoutDirectionFor(state.languageTag)
            }
            CompositionLocalProvider(
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalResources provides localizedContext.resources,
                LocalLayoutDirection provides layoutDirection
            ) {
                VaultGuardTheme(darkTheme = state.isDarkTheme) {
                    VaultHomeScreen(
                        state = state,
                        onSelectTab = viewModel::selectTab,
                        onToggleTheme = viewModel::toggleTheme,
                        onSelectLanguage = viewModel::setLanguageTag,
                        onToggleAppLock = {},
                        onSelectAutoLockSeconds = viewModel::setAutoLockSeconds,
                        onToggleScreenshotBlock = viewModel::setScreenshotBlockEnabled,
                        onExportBackupClick = {},
                        onImportBackupClick = {},
                        statusMessage = null,
                        onStatusMessageConsumed = {},
                        onLockClick = { false },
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
                }
            }
        }
        composeTestRule.waitForIdle()

        listOf("hi", "ar", "zh-CN", "tr", "ur", "system").forEach { tagKey ->
            composeTestRule.onNodeWithTag("menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_language_button").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("language_picker_list").performScrollToKey(tagKey)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("lang_option_$tagKey").performClick()
            composeTestRule.waitForIdle()
        }

        // Open How to Use info screen and navigate back
        composeTestRule.onNodeWithTag("menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_how_to_use").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("info_back_button").performClick()
        composeTestRule.waitForIdle()
    }
}
