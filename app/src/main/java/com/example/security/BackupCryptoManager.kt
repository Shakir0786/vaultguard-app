package com.example.security

import android.os.Build
import android.util.Base64
import com.example.domain.model.VaultAccount
import com.example.domain.model.VaultCategory
import com.example.domain.model.VaultNote
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

data class BackupBundle(
    val accounts: List<VaultAccount>,
    val notes: List<VaultNote>
)

object BackupCryptoManager {

    private const val BACKUP_FORMAT = "VAULTGUARD_BACKUP_V1"
    private const val DEFAULT_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val KDF_SHA256 = "PBKDF2WithHmacSHA256"
    private const val KDF_SHA1 = "PBKDF2WithHmacSHA1"

    fun encryptBackup(bundle: BackupBundle, passphrase: String): String {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters" }
        val payloadJson = serializeBundle(bundle).toString()

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val kdfAlgorithm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) KDF_SHA256 else KDF_SHA1
        val key = deriveAesKey(passphrase, salt, kdfAlgorithm, DEFAULT_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encryptedBytes = cipher.doFinal(payloadJson.toByteArray(StandardCharsets.UTF_8))

        return JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("kdf", kdfAlgorithm)
            put("iterations", DEFAULT_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(encryptedBytes, Base64.NO_WRAP))
        }.toString(2)
    }

    fun decryptBackup(backupContent: String, passphrase: String): BackupBundle {
        require(passphrase.isNotEmpty()) { "Enter your backup passphrase" }
        val envelope = JSONObject(backupContent)
        val format = envelope.optString("format")
        require(format == BACKUP_FORMAT) { "Unsupported or invalid VaultGuard backup file" }

        val kdfAlgorithm = envelope.optString("kdf", KDF_SHA256)
        val iterations = envelope.optInt("iterations", DEFAULT_ITERATIONS)
        val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)

        require(iv.size == IV_BYTES) { "Invalid backup header" }

        val key = deriveAesKey(passphrase, salt, kdfAlgorithm, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        val payloadObj = JSONObject(String(plainBytes, StandardCharsets.UTF_8))
        return deserializeBundle(payloadObj)
    }

    private fun deriveAesKey(
        passphrase: String,
        salt: ByteArray,
        algorithm: String,
        iterations: Int
    ): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance(algorithm)
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun serializeBundle(bundle: BackupBundle): JSONObject {
        val accountsArray = JSONArray()
        bundle.accounts.forEach { acc ->
            accountsArray.put(
                JSONObject().apply {
                    put("title", acc.title)
                    put("username", acc.username)
                    put("email", acc.email)
                    put("phone", acc.phone)
                    put("password", acc.password)
                    put("website", acc.website)
                    put("category", acc.category.name)
                    put("notes", acc.notes)
                    put("createdAt", acc.createdAt)
                    put("updatedAt", acc.updatedAt)
                }
            )
        }

        val notesArray = JSONArray()
        bundle.notes.forEach { note ->
            notesArray.put(
                JSONObject().apply {
                    put("title", note.title)
                    put("content", note.content)
                    put("isPinned", note.isPinned)
                    put("createdAt", note.createdAt)
                    put("updatedAt", note.updatedAt)
                }
            )
        }

        return JSONObject().apply {
            put("accounts", accountsArray)
            put("notes", notesArray)
        }
    }

    private fun deserializeBundle(obj: JSONObject): BackupBundle {
        val accounts = mutableListOf<VaultAccount>()
        val accountsArr = obj.optJSONArray("accounts") ?: JSONArray()
        for (i in 0 until accountsArr.length()) {
            val item = accountsArr.getJSONObject(i)
            accounts.add(
                VaultAccount(
                    title = item.optString("title"),
                    username = item.optString("username"),
                    email = item.optString("email"),
                    phone = item.optString("phone"),
                    password = item.optString("password"),
                    website = item.optString("website"),
                    category = VaultCategory.fromStored(item.optString("category", "LOGIN")),
                    notes = item.optString("notes"),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = item.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        val notes = mutableListOf<VaultNote>()
        val notesArr = obj.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until notesArr.length()) {
            val item = notesArr.getJSONObject(i)
            notes.add(
                VaultNote(
                    title = item.optString("title"),
                    content = item.optString("content"),
                    isPinned = item.optBoolean("isPinned", false),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = item.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        return BackupBundle(accounts = accounts, notes = notes)
    }
}
