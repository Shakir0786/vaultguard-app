package com.example.data.repository

import com.example.data.local.VaultEntryDao
import com.example.data.local.VaultEntryEntity
import com.example.data.local.VaultNoteDao
import com.example.data.local.VaultNoteEntity
import com.example.domain.model.VaultAccount
import com.example.domain.model.VaultCategory
import com.example.domain.model.VaultNote
import com.example.security.BackupBundle
import com.example.security.BackupCryptoManager
import com.example.security.CryptoManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class BackupImportSummary(
    val accountsImported: Int,
    val notesImported: Int,
    val skippedDuplicates: Int
)

class VaultRepository(
    private val dao: VaultEntryDao,
    private val cryptoManager: CryptoManager,
    private val noteDao: VaultNoteDao? = null,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default
) {

    fun observeAccounts(): Flow<List<VaultAccount>> {
        return dao.observeAll()
            .map { entities ->
                entities.map { entity -> entity.toDomain() }
            }
            .flowOn(cryptoDispatcher)
    }

    suspend fun saveAccount(account: VaultAccount): Long = withContext(cryptoDispatcher) {
        val now = System.currentTimeMillis()
        val encryptedPassword = cryptoManager.encrypt(account.password)
        val encryptedNotes = if (account.notes.isBlank()) {
            ""
        } else {
            cryptoManager.encrypt(account.notes.trim())
        }

        if (account.id == 0L) {
            val entity = VaultEntryEntity(
                title = account.title.trim(),
                username = account.username.trim(),
                email = account.email.trim(),
                phone = account.phone.trim(),
                encryptedPassword = encryptedPassword,
                website = account.website.trim(),
                category = account.category.name,
                encryptedNotes = encryptedNotes,
                createdAt = now,
                updatedAt = now
            )
            dao.insert(entity)
        } else {
            val existing = dao.getById(account.id)
            val entity = VaultEntryEntity(
                id = account.id,
                title = account.title.trim(),
                username = account.username.trim(),
                email = account.email.trim(),
                phone = account.phone.trim(),
                encryptedPassword = encryptedPassword,
                website = account.website.trim(),
                category = account.category.name,
                encryptedNotes = encryptedNotes,
                createdAt = existing?.createdAt ?: account.createdAt,
                updatedAt = now
            )
            dao.update(entity)
            account.id
        }
    }

    suspend fun deleteAccount(id: Long) = withContext(cryptoDispatcher) {
        dao.deleteById(id)
    }

    fun observeNotes(): Flow<List<VaultNote>> {
        val activeNoteDao = noteDao ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return activeNoteDao.observeAllNotes()
            .map { entities ->
                entities.map { entity -> entity.toDomain() }
            }
            .flowOn(cryptoDispatcher)
    }

    suspend fun saveNote(note: VaultNote): Long = withContext(cryptoDispatcher) {
        val activeNoteDao = noteDao ?: return@withContext 0L
        val now = System.currentTimeMillis()
        val encryptedTitle = cryptoManager.encrypt(note.title.trim())
        val encryptedContent = cryptoManager.encrypt(note.content.trimEnd())

        if (note.id == 0L) {
            val entity = VaultNoteEntity(
                encryptedTitle = encryptedTitle,
                encryptedContent = encryptedContent,
                isPinned = note.isPinned,
                createdAt = now,
                updatedAt = now
            )
            activeNoteDao.insertNote(entity)
        } else {
            val existing = activeNoteDao.getNoteById(note.id)
            val entity = VaultNoteEntity(
                id = note.id,
                encryptedTitle = encryptedTitle,
                encryptedContent = encryptedContent,
                isPinned = note.isPinned,
                createdAt = existing?.createdAt ?: note.createdAt,
                updatedAt = now
            )
            activeNoteDao.updateNote(entity)
            note.id
        }
    }

    suspend fun deleteNote(id: Long) = withContext(cryptoDispatcher) {
        noteDao?.deleteNoteById(id)
    }

    suspend fun exportEncryptedBackup(passphrase: String): String = withContext(cryptoDispatcher) {
        val accounts = dao.observeAll().first().map { it.toDomain() }
        val notes = noteDao?.observeAllNotes()?.first()?.map { it.toDomain() } ?: emptyList()
        BackupCryptoManager.encryptBackup(
            bundle = BackupBundle(accounts = accounts, notes = notes),
            passphrase = passphrase
        )
    }

    suspend fun importEncryptedBackup(
        backupText: String,
        passphrase: String
    ): BackupImportSummary = withContext(cryptoDispatcher) {
        val bundle = BackupCryptoManager.decryptBackup(backupText, passphrase)

        val existingAccounts = dao.observeAll().first().map { it.toDomain() }
        val existingAccountKeys = existingAccounts.map {
            Triple(it.title.trim().lowercase(), it.username.trim().lowercase(), it.password)
        }.toMutableSet()

        var accountsImported = 0
        var skipped = 0

        for (account in bundle.accounts) {
            val key = Triple(
                account.title.trim().lowercase(),
                account.username.trim().lowercase(),
                account.password
            )
            if (key in existingAccountKeys) {
                skipped++
            } else {
                saveAccount(account.copy(id = 0L))
                existingAccountKeys.add(key)
                accountsImported++
            }
        }

        val activeNoteDao = noteDao
        var notesImported = 0
        if (activeNoteDao != null) {
            val existingNotes = activeNoteDao.observeAllNotes().first().map { it.toDomain() }
            val existingNoteKeys = existingNotes.map {
                it.title.trim().lowercase() to it.content.trim()
            }.toMutableSet()

            for (note in bundle.notes) {
                val key = note.title.trim().lowercase() to note.content.trim()
                if (key in existingNoteKeys) {
                    skipped++
                } else {
                    saveNote(note.copy(id = 0L))
                    existingNoteKeys.add(key)
                    notesImported++
                }
            }
        }

        BackupImportSummary(
            accountsImported = accountsImported,
            notesImported = notesImported,
            skippedDuplicates = skipped
        )
    }

    private fun VaultEntryEntity.toDomain(): VaultAccount {
        val decryptedPassword = runCatching {
            cryptoManager.decrypt(encryptedPassword)
        }.getOrDefault("")
        val decryptedNotes = if (encryptedNotes.isBlank()) {
            ""
        } else {
            runCatching { cryptoManager.decrypt(encryptedNotes) }.getOrDefault("")
        }
        return VaultAccount(
            id = id,
            title = title,
            username = username,
            email = email,
            phone = phone,
            password = decryptedPassword,
            website = website,
            category = VaultCategory.fromStored(category),
            notes = decryptedNotes,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun VaultNoteEntity.toDomain(): VaultNote {
        val decryptedTitle = runCatching {
            cryptoManager.decrypt(encryptedTitle)
        }.getOrDefault("")
        val decryptedContent = runCatching {
            cryptoManager.decrypt(encryptedContent)
        }.getOrDefault("")
        return VaultNote(
            id = id,
            title = decryptedTitle,
            content = decryptedContent,
            isPinned = isPinned,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}
