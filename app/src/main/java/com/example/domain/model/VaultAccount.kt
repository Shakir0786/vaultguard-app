package com.example.domain.model

import com.example.security.PasswordGenerator
import com.example.security.PasswordStrength

enum class VaultCategory(val displayName: String) {
    LOGIN("Logins"),
    FINANCE("Finance"),
    SOCIAL("Social"),
    WORK("Work"),
    SHOPPING("Shopping"),
    OTHER("Other");

    companion object {
        fun fromStored(value: String): VaultCategory {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: LOGIN
        }
    }
}

data class VaultAccount(
    val id: Long = 0L,
    val title: String,
    val username: String,
    val email: String = "",
    val phone: String = "",
    val password: String,
    val website: String = "",
    val category: VaultCategory = VaultCategory.LOGIN,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val strength: PasswordStrength
        get() = PasswordGenerator.evaluateStrength(password)
}
