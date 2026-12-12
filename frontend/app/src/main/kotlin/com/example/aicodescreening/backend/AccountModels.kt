package com.example.aicodescreening.backend

import kotlinx.serialization.Serializable
import com.example.aicodescreening.storage.HistoryItem
import com.example.aicodescreening.storage.HistoryRecord

@Serializable internal data class AccountProfile(
    val id: String, val email: String, val name: String, val avatar: String, val avatarPhoto: String? = null
)
@Serializable internal data class AccountLogin(val account: AccountProfile, val session: BackendSession, val recoveryCode: String? = null)
@Serializable internal data class AccountLoginRequest(val email: String, val password: String)
@Serializable internal data class AccountRegistration(val email: String, val password: String, val name: String, val termsVersion: String)
@Serializable internal data class AccountProfileUpdate(val name: String, val avatar: String, val avatarPhoto: String? = null)
@Serializable internal data class AccountPasswordChange(val current: String, val replacement: String)
@Serializable internal data class AccountPasswordConfirmation(val password: String)
@Serializable internal data class AccountPasswordReset(val email: String, val recoveryCode: String, val replacement: String)
@Serializable internal data class AccountRecoveryResponse(val recoveryCode: String)
@Serializable internal data class AccountHistoryUpload(val item: HistoryItem, val record: HistoryRecord)
@Serializable internal data class GigaChatDay(val date: String, val tokens: Long)
@Serializable internal data class GigaChatBalanceEntry(val model: String, val tokens: Long)
@Serializable internal data class GigaChatBalanceResponse(val entries: List<GigaChatBalanceEntry>)
@Serializable internal data class GigaChatBudgetRequest(val tokens: Long)
@Serializable internal data class PersonalGigaChatResponse(
    val available: Boolean,
    val scope: String? = null,
    val usedTokens: Long = 0,
    val tokenBudget: Long = 100_000,
    val dailyUsage: List<GigaChatDay> = emptyList(),
    val today: String? = null
)
@Serializable internal data class GigaChatKeyRequest(val key: String, val scope: String)
