package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.extractFirestoreMessage
import com.example.data.model.Announcement
import com.example.data.model.AppRole
import com.example.data.model.Business
import com.example.data.model.Employee
import com.example.data.model.EmployeePermission
import com.example.data.model.MobileInvitePointer
import com.example.data.model.NotificationItem
import com.example.data.model.UserProfile
import com.example.data.repository.AuthRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Context.prefsDataStore by preferencesDataStore(name = "oneshop_prefs")

data class AuthUiState(
    val authChecked: Boolean = false,
    val user: FirebaseUser? = null,
    val profile: UserProfile? = null,
    val isSuperAdmin: Boolean = false,
    val superAdminChecked: Boolean = false,
    val ownedBusinesses: List<Business> = emptyList(),
    val staffBusinesses: List<Business> = emptyList(),
    val pendingInvite: MobileInvitePointer? = null,
    val activeRole: AppRole? = null,
    val activeBusinessId: String? = null,
    val activeEmployee: Employee? = null,
    val activePermissions: Set<EmployeePermission> = emptySet(),
    val notifications: List<NotificationItem> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val languageCode: String = "en",
    val darkMode: Boolean = false,
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
) {
    val activeBusiness: Business?
        get() = (ownedBusinesses + staffBusinesses).firstOrNull { it.id == activeBusinessId }
            ?: ownedBusinesses.firstOrNull()
            ?: staffBusinesses.firstOrNull()

    val unreadNotificationsCount: Int
        get() = notifications.count { !it.read }
}

class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AuthRepository(app)
    private val langKey = stringPreferencesKey("language_code")
    private val darkKey = booleanPreferencesKey("dark_mode")

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private var userListenersJob: Job? = null
    private var employeeListenerJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = getApplication<Application>().prefsDataStore.data.first()
            _state.update {
                it.copy(
                    languageCode = prefs[langKey] ?: "en",
                    darkMode = prefs[darkKey] ?: false
                )
            }
        }
        viewModelScope.launch {
            repo.observeAuthState().collect { firebaseUser ->
                onAuthUserChanged(firebaseUser)
            }
        }
    }

    private fun onAuthUserChanged(firebaseUser: FirebaseUser?) {
        userListenersJob?.cancel()
        employeeListenerJob?.cancel()

        if (firebaseUser == null) {
            _state.update {
                it.copy(
                    authChecked = true,
                    user = null,
                    profile = null,
                    isSuperAdmin = false,
                    superAdminChecked = false,
                    ownedBusinesses = emptyList(),
                    staffBusinesses = emptyList(),
                    pendingInvite = null,
                    activeRole = null,
                    activeBusinessId = null,
                    activeEmployee = null,
                    activePermissions = emptySet(),
                    notifications = emptyList(),
                    announcements = emptyList()
                )
            }
            return
        }

        _state.update { it.copy(authChecked = true, user = firebaseUser, superAdminChecked = false) }

        userListenersJob = viewModelScope.launch {
            val isSuper = repo.checkIsSuperAdmin(firebaseUser)
            _state.update { it.copy(isSuperAdmin = isSuper, superAdminChecked = true) }

            launch {
                repo.observeUserProfile(firebaseUser.uid).collect { profile ->
                    _state.update { cur ->
                        val nextLang = profile?.preferredLanguage?.takeIf { it.isNotBlank() } ?: cur.languageCode
                        cur.copy(profile = profile, languageCode = nextLang)
                    }
                    val mob = profile?.mobileNumber.orEmpty()
                    if (mob.isNotBlank() && !_state.value.isBusy) {
                        checkMobileInvite(mob)
                    }
                }
            }

            launch {
                repo.observeOwnedBusinesses(firebaseUser.uid).collect { owned ->
                    _state.update { it.copy(ownedBusinesses = owned) }
                }
            }

            launch {
                repo.observeStaffBusinesses(firebaseUser.uid).collect { staff ->
                    _state.update { it.copy(staffBusinesses = staff) }
                }
            }

            launch {
                repo.observeNotifications(firebaseUser.uid).collect { notifs ->
                    _state.update { it.copy(notifications = notifs) }
                }
            }

            launch {
                repo.observeActiveAnnouncements().collect { anns ->
                    _state.update { it.copy(announcements = anns) }
                }
            }
        }
    }

    fun attemptAutoSignIn(activityContext: Context) {
        viewModelScope.launch {
            repo.attemptAutoSignIn(activityContext)
        }
    }

    fun signInWithGoogle(activityContext: Context, onSignedIn: (FirebaseUser) -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            val res = repo.signInWithGoogle(activityContext)
            _state.update { it.copy(isBusy = false) }
            res.onSuccess { user ->
                onSignedIn(user)
            }.onFailure { err ->
                _state.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Google Sign-In cancelled or failed")
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repo.signOut()
            _state.update {
                it.copy(activeRole = null, activeBusinessId = null, bannerMessage = null, errorMessage = null)
            }
        }
    }

    fun switchGoogleAccount(activityContext: Context, onSignedIn: (FirebaseUser) -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            repo.signOut()
            _state.update {
                it.copy(activeRole = null, activeBusinessId = null, bannerMessage = null)
            }
            val res = repo.signInWithGoogle(activityContext)
            _state.update { it.copy(isBusy = false) }
            res.onSuccess { user ->
                onSignedIn(user)
            }.onFailure { err ->
                _state.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Google Sign-In cancelled or failed")
                }
            }
        }
    }

    fun saveUserProfile(
        fullName: String,
        mobileNumber: String,
        mobileVerified: Boolean,
        cityArea: String,
        photoUri: String = _state.value.profile?.photoUri.orEmpty(),
        savedAddresses: List<String> = _state.value.profile?.savedAddresses ?: emptyList(),
        promoNotifications: Boolean = _state.value.profile?.promoNotifications ?: true,
        onComplete: () -> Unit = {}
    ) {
        val user = _state.value.user ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            val res = repo.saveUserProfile(
                uid = user.uid,
                fullName = fullName,
                mobileNumber = mobileNumber,
                mobileVerified = mobileVerified,
                email = user.email.orEmpty(),
                preferredLanguage = _state.value.languageCode,
                cityArea = cityArea,
                photoUri = photoUri,
                savedAddresses = savedAddresses,
                promoNotifications = promoNotifications
            )
            _state.update { it.copy(isBusy = false) }
            res.onSuccess {
                checkMobileInvite(mobileNumber)
                _state.update { it.copy(bannerMessage = "Profile saved") }
                onComplete()
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Failed to save profile")) }
            }
        }
    }

    fun checkMobileInvite(mobileNumber: String) {
        if (mobileNumber.isBlank()) return
        viewModelScope.launch {
            repo.lookupMobileInvite(mobileNumber).onSuccess { invite ->
                _state.update { it.copy(pendingInvite = invite?.takeIf { p -> p.status == "Pending" }) }
            }
        }
    }

    fun acceptInvite(invite: MobileInvitePointer, onAccepted: () -> Unit = {}) {
        val uid = _state.value.user?.uid ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            val res = repo.acceptMobileInvite(uid, invite)
            _state.update { it.copy(isBusy = false) }
            res.onSuccess {
                _state.update {
                    it.copy(
                        pendingInvite = null,
                        activeRole = AppRole.PARTNER_EMPLOYEE,
                        activeBusinessId = invite.businessId,
                        bannerMessage = "Joined ${invite.businessName} as ${invite.designation}"
                    )
                }
                bindEmployeeListener(invite.businessId, uid)
                onAccepted()
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Could not accept invite")) }
            }
        }
    }

    fun selectRole(role: AppRole, businessId: String? = null) {
        val resolvedBizId = businessId ?: when (role) {
            AppRole.BUSINESS_ADMIN -> _state.value.ownedBusinesses.firstOrNull()?.id
            AppRole.PARTNER_EMPLOYEE -> _state.value.staffBusinesses.firstOrNull()?.id
            else -> null
        }
        _state.update {
            it.copy(
                activeRole = role,
                activeBusinessId = resolvedBizId,
                errorMessage = null
            )
        }
        val uid = _state.value.user?.uid
        if (role == AppRole.PARTNER_EMPLOYEE && !resolvedBizId.isNullOrBlank() && !uid.isNullOrBlank()) {
            bindEmployeeListener(resolvedBizId, uid)
        } else {
            employeeListenerJob?.cancel()
            _state.update { it.copy(activeEmployee = null, activePermissions = emptySet()) }
        }
    }

    private fun bindEmployeeListener(businessId: String, uid: String) {
        employeeListenerJob?.cancel()
        employeeListenerJob = viewModelScope.launch {
            repo.observeMyEmployeeAssignment(businessId, uid).collect { emp ->
                val perms = emp?.permissions
                    ?.mapNotNull { EmployeePermission.fromString(it) }
                    ?.toSet() ?: emptySet()
                _state.update {
                    it.copy(
                        activeEmployee = emp,
                        activePermissions = if (emp?.status == "Active") perms else emptySet()
                    )
                }
            }
        }
    }

    fun setLanguage(code: String) {
        _state.update { it.copy(languageCode = code) }
        viewModelScope.launch {
            getApplication<Application>().prefsDataStore.edit { it[langKey] = code }
            _state.value.user?.uid?.let { uid ->
                if (_state.value.profile != null) {
                    repo.updatePreferredLanguage(uid, code)
                }
            }
        }
    }

    fun toggleDarkMode() {
        val next = !_state.value.darkMode
        _state.update { it.copy(darkMode = next) }
        viewModelScope.launch {
            getApplication<Application>().prefsDataStore.edit { it[darkKey] = next }
        }
    }

    fun toggleFavouriteShop(businessId: String) {
        val uid = _state.value.user?.uid ?: return
        val isFav = _state.value.profile?.favouriteShopIds?.contains(businessId) == true
        viewModelScope.launch {
            repo.toggleFavouriteShop(uid, businessId, isFav)
        }
    }

    fun recordRecentShop(businessId: String) {
        val uid = _state.value.user?.uid ?: return
        val recent = _state.value.profile?.recentShopIds ?: emptyList()
        viewModelScope.launch {
            repo.recordRecentShop(uid, businessId, recent)
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repo.markNotificationRead(id) }
    }

    fun clearMessages() {
        _state.update { it.copy(bannerMessage = null, errorMessage = null) }
    }
}
