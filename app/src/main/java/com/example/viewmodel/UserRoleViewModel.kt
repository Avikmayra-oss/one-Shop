package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.extractFirestoreMessage
import com.example.data.model.AppRole
import com.example.data.model.Business
import com.example.data.repository.AuthRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface BusinessVerificationState {
    data object NotRegistered : BusinessVerificationState
    data class Draft(val business: Business) : BusinessVerificationState
    data class PendingVerification(val business: Business, val stage: String) : BusinessVerificationState
    data class Approved(val business: Business) : BusinessVerificationState
    data class Rejected(val business: Business, val reason: String) : BusinessVerificationState
    data class Suspended(val business: Business) : BusinessVerificationState
}

data class UserRoleUiState(
    val uid: String? = null,
    val email: String? = null,
    val isEmailVerified: Boolean = false,
    val isSuperAdminAuthorized: Boolean = false,
    val superAdminChecked: Boolean = false,
    val superAdminDocSynced: Boolean = false,
    val activeRole: AppRole? = null,
    val activeBusiness: Business? = null,
    val verificationState: BusinessVerificationState = BusinessVerificationState.NotRegistered,
    val canAccessBusinessDashboard: Boolean = false,
    val canEditAndResubmit: Boolean = false,
    val canOpenSuperAdminPortal: Boolean = false,
    val statusHeadline: String = "No Store Registered",
    val statusMessage: String = "Register your business to start onboarding with ONE SHOP.",
    val statusGuidance: String = "",
    val isCheckingStatus: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
)

class UserRoleViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AuthRepository(app)

    private val _state = MutableStateFlow(UserRoleUiState())
    val state: StateFlow<UserRoleUiState> = _state.asStateFlow()

    private var lastSyncedSuperAdminUid: String? = null
    private var currentFirebaseUser: FirebaseUser? = null

    fun syncUserAndRole(authState: AuthUiState, observedBusiness: Business?) {
        val user = authState.user
        currentFirebaseUser = user
        val effectiveBusiness = observedBusiness ?: authState.activeBusiness
        val emailAuthorized = isAuthorizedSuperAdminEmail(user?.email, user?.isEmailVerified == true)
        val isSuperAdmin = authState.isSuperAdmin || emailAuthorized || _state.value.isSuperAdminAuthorized

        val verification = resolveVerificationState(effectiveBusiness)
        val (headline, message, guidance) = buildVerificationCopy(
            verification = verification,
            isSuperAdmin = isSuperAdmin
        )

        _state.update { cur ->
            cur.copy(
                uid = user?.uid,
                email = user?.email,
                isEmailVerified = user?.isEmailVerified == true,
                isSuperAdminAuthorized = if (user == null) false else isSuperAdmin,
                superAdminChecked = if (user == null) false else (authState.superAdminChecked || cur.superAdminChecked || emailAuthorized),
                superAdminDocSynced = if (user == null) false else cur.superAdminDocSynced,
                activeRole = authState.activeRole,
                activeBusiness = effectiveBusiness,
                verificationState = verification,
                canAccessBusinessDashboard = verification is BusinessVerificationState.Approved,
                canEditAndResubmit = verification is BusinessVerificationState.Draft || verification is BusinessVerificationState.Rejected,
                canOpenSuperAdminPortal = user != null && isSuperAdmin,
                statusHeadline = headline,
                statusMessage = message,
                statusGuidance = guidance
            )
        }

        if (user != null && lastSyncedSuperAdminUid != user.uid) {
            lastSyncedSuperAdminUid = user.uid
            authorizeSuperAdminInFirestore(user)
        } else if (user == null) {
            lastSyncedSuperAdminUid = null
        }
    }

    private fun authorizeSuperAdminInFirestore(user: FirebaseUser) {
        viewModelScope.launch {
            val res = repo.syncSuperAdminAuthorization(user)
            res.onSuccess { authorized ->
                _state.update { cur ->
                    val updatedSuper = cur.isSuperAdminAuthorized || authorized
                    val (_, _, guidance) = buildVerificationCopy(cur.verificationState, updatedSuper)
                    cur.copy(
                        isSuperAdminAuthorized = updatedSuper,
                        superAdminChecked = true,
                        superAdminDocSynced = authorized,
                        canOpenSuperAdminPortal = cur.uid != null && updatedSuper,
                        statusGuidance = guidance
                    )
                }
            }.onFailure { err ->
                _state.update { cur ->
                    cur.copy(
                        superAdminChecked = true,
                        errorMessage = extractFirestoreMessage(err, "Unable to verify role permissions")
                    )
                }
            }
        }
    }

    fun refreshVerificationStatus() {
        val user = currentFirebaseUser
        val businessId = _state.value.activeBusiness?.id
        viewModelScope.launch {
            _state.update { it.copy(isCheckingStatus = true, errorMessage = null, bannerMessage = null) }
            val superResult = repo.syncSuperAdminAuthorization(user)
            val businessResult = if (!businessId.isNullOrBlank()) {
                repo.fetchBusinessById(businessId)
            } else {
                Result.success(_state.value.activeBusiness)
            }

            val latestSuper = superResult.getOrElse { _state.value.isSuperAdminAuthorized }
            businessResult.onSuccess { latestBiz ->
                val resolvedBiz = latestBiz ?: _state.value.activeBusiness
                val verification = resolveVerificationState(resolvedBiz)
                val (headline, message, guidance) = buildVerificationCopy(verification, latestSuper)
                _state.update { cur ->
                    cur.copy(
                        isCheckingStatus = false,
                        isSuperAdminAuthorized = latestSuper,
                        superAdminChecked = true,
                        superAdminDocSynced = latestSuper,
                        canOpenSuperAdminPortal = cur.uid != null && latestSuper,
                        activeBusiness = resolvedBiz,
                        verificationState = verification,
                        canAccessBusinessDashboard = verification is BusinessVerificationState.Approved,
                        canEditAndResubmit = verification is BusinessVerificationState.Draft || verification is BusinessVerificationState.Rejected,
                        statusHeadline = headline,
                        statusMessage = message,
                        statusGuidance = guidance,
                        bannerMessage = resolvedBiz?.let { "Verification status: ${it.status}" }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCheckingStatus = false,
                        errorMessage = extractFirestoreMessage(err, "Could not refresh verification status")
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    companion object {
        val AUTHORIZED_SUPER_ADMIN_EMAILS = setOf(
            "homepc21111@gmail.com",
            "avikmayra1@gmail.com"
        )

        fun isAuthorizedSuperAdminEmail(email: String?, isEmailVerified: Boolean): Boolean {
            if (!isEmailVerified) return false
            val normalized = email?.trim()?.lowercase() ?: return false
            return normalized in AUTHORIZED_SUPER_ADMIN_EMAILS
        }

        fun resolveVerificationState(business: Business?): BusinessVerificationState {
            if (business == null) return BusinessVerificationState.NotRegistered
            return when (business.status) {
                "Approved" -> BusinessVerificationState.Approved(business)
                "Draft" -> BusinessVerificationState.Draft(business)
                "Rejected" -> BusinessVerificationState.Rejected(
                    business = business,
                    reason = business.rejectionReason.ifBlank { "Please check details and resubmit." }
                )
                "Suspended" -> BusinessVerificationState.Suspended(business)
                else -> BusinessVerificationState.PendingVerification(
                    business = business,
                    stage = business.status.ifBlank { "Submitted" }
                )
            }
        }

        private fun buildVerificationCopy(
            verification: BusinessVerificationState,
            isSuperAdmin: Boolean
        ): Triple<String, String, String> {
            val guidance = if (isSuperAdmin) {
                "Super Admin account authorized. Tap Switch Workspace and select ONE SHOP Super Admin to review and approve this store."
            } else {
                "Only an authorized Super Admin Google account can approve pending applications. Switch accounts or switch workspaces below."
            }
            return when (verification) {
                is BusinessVerificationState.NotRegistered -> Triple(
                    "No Store Registered",
                    "Register your business to start onboarding with ONE SHOP.",
                    guidance
                )
                is BusinessVerificationState.Draft -> Triple(
                    "Application Status: Draft",
                    "Your business registration is saved as a draft. Submit it for Super Admin verification to go live.",
                    guidance
                )
                is BusinessVerificationState.PendingVerification -> Triple(
                    "Application Status: ${verification.stage}",
                    "Your store application is under Super Admin verification. Once approved, your Admin Dashboard and public Storefront activate immediately.",
                    guidance
                )
                is BusinessVerificationState.Approved -> Triple(
                    "Application Status: Approved",
                    "Your business is verified and live on ONE SHOP.",
                    ""
                )
                is BusinessVerificationState.Rejected -> Triple(
                    "Application Status: Rejected",
                    "Your application requires updates: ${verification.reason}",
                    guidance
                )
                is BusinessVerificationState.Suspended -> Triple(
                    "Application Status: Suspended",
                    "Your storefront is currently suspended by platform administration.",
                    guidance
                )
            }
        }
    }
}
