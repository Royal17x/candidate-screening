package com.aicodescreening.contracts.account

import com.aicodescreening.contracts.session.SessionResponse
import kotlinx.serialization.Serializable

@Serializable data class RegisterRequest(val email: String, val password: String, val name: String, val termsVersion: String)
@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class ProfileRequest(val name: String, val avatar: String)
@Serializable data class PasswordChange(val current: String, val replacement: String)
@Serializable data class PasswordConfirmation(val password: String)
@Serializable data class ProfileResponse(val id: String, val email: String, val name: String, val avatar: String)
@Serializable data class LoginResponse(val account: ProfileResponse, val session: SessionResponse)
