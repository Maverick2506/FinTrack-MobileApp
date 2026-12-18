package com.example.ui.viewmodel

import com.example.data.remote.AdvisorMessage
import com.example.data.remote.FinancialAdviceCardData

enum class AuthMode {
    NEEDS_LOGIN,
    CONNECTED,
    OFFLINE_LOCAL
}

data class BackendConnectionState(
    val authMode: AuthMode = AuthMode.NEEDS_LOGIN,
    val baseUrl: String = "",
    val isLoggingIn: Boolean = false,
    val isTestingHealth: Boolean = false,
    val isSyncing: Boolean = false,
    val healthStatusMessage: String? = null,
    val serverAiAvailable: Boolean = false,
    val authError: String? = null,
    val syncError: String? = null,
    val lastSyncedMillis: Long? = null
)

data class AdvisorUiState(
    val messages: List<AdvisorMessage> = emptyList(),
    val isSending: Boolean = false,
    val error: String? = null,
    val financialAdvice: FinancialAdviceCardData? = null,
    val isLoadingAdvice: Boolean = false,
    val adviceError: String? = null
)
