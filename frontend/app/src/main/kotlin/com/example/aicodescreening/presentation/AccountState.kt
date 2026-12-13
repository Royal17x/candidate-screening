package com.example.aicodescreening.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.aicodescreening.backend.AccountLogin
import com.example.aicodescreening.backend.AccountProfile
import com.example.aicodescreening.backend.BackendApi
import com.example.aicodescreening.backend.BackendFailure
import com.example.aicodescreening.backend.BackendSession
import com.example.aicodescreening.backend.PersonalGigaChatResponse
import com.example.aicodescreening.backend.GigaChatBalanceEntry
import com.example.aicodescreening.storage.AccountSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AccountState(
    private val api: BackendApi,
    private val saved: AccountSessionStore,
    private val scope: CoroutineScope,
    private val onIdentityChanged: () -> Unit
) {
    var session by mutableStateOf<BackendSession?>(null)
        private set
    var profile by mutableStateOf<AccountProfile?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var gigaChat by mutableStateOf<PersonalGigaChatResponse?>(null)
        private set
    var gigaChatBalance by mutableStateOf<List<GigaChatBalanceEntry>?>(null)
        private set
    var recoveryCode by mutableStateOf<String?>(null)
        private set

    fun restore() = run {
        if (session != null) {
            profile = api.profile(requireSession())
        } else {
            val restored = withContext(Dispatchers.IO) { saved.read() }
            if (restored != null) {
                session = restored
                profile = api.profile(restored)
                onIdentityChanged()
            }
        }
    }

    fun login(email: String, password: String) = run { setLogin(api.login(email, password)) }
    fun register(email: String, password: String, name: String) = run { setLogin(api.register(email, password, name)) }
    fun resetPassword(email: String, code: String, password: String) = run {
        recoveryCode = api.resetPassword(email, code, password).recoveryCode
        message = "Пароль изменён. Войдите с новым паролем."
    }

    fun dismissRecoveryCode() {
        recoveryCode = null
    }
    fun update(name: String, avatar: String, photo: String?, onSaved: () -> Unit) = run {
        profile = api.updateProfile(requireSession(), name, avatar, photo)
        message = "Профиль сохранён."
        onSaved()
    }

    fun changePassword(current: String, replacement: String) = run {
        api.changePassword(requireSession(), current, replacement)
        message = "Пароль изменён."
    }

    fun logout() = run {
        api.logout(requireSession())
        clear()
        message = "Вы вышли из аккаунта."
    }

    fun delete(password: String) = run {
        api.deleteAccount(requireSession(), password)
        clear()
        message = "Аккаунт удалён."
    }

    fun loadGigaChat() = run { gigaChat = api.personalGigaChat(requireSession()) }

    fun loadGigaChatBalance() = run { gigaChatBalance = api.gigaChatBalance(requireSession()).entries }

    fun updateGigaChatBudget(tokens: Long, onSaved: () -> Unit) = run {
        gigaChat = api.updateGigaChatBudget(requireSession(), tokens)
        onSaved()
    }

    fun connectGigaChat(key: String, scope: String, onConnected: () -> Unit) = run {
        gigaChat = api.connectGigaChat(requireSession(), key, scope)
        gigaChatBalance = null
        message = "Личный ключ подключён."
        onConnected()
    }

    fun disconnectGigaChat() = run {
        api.disconnectGigaChat(requireSession())
        gigaChatBalance = null
        gigaChat = api.personalGigaChat(requireSession())
        message = "Ключ отключён."
    }

    private suspend fun setLogin(login: AccountLogin) {
        withContext(Dispatchers.IO) { saved.save(login.session) }
        session = login.session
        profile = login.account
        recoveryCode = login.recoveryCode
        onIdentityChanged()
    }

    private suspend fun clear() {
        withContext(Dispatchers.IO) { saved.clear() }
        val hadSession = session != null
        session = null
        profile = null
        gigaChat = null
        gigaChatBalance = null
        recoveryCode = null
        if (hadSession) onIdentityChanged()
    }

    private fun requireSession() = session ?: throw BackendFailure("Войдите в аккаунт.")

    private fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackendFailure) {
                if (error.httpStatus == 401) clear()
                message = error.message
            } catch (_: Exception) {
                message = "Не удалось выполнить действие с аккаунтом."
            } finally {
                busy = false
            }
        }
    }
}
