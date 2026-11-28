package com.example.data.repository

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.Announcement
import com.example.data.model.Business
import com.example.data.model.Employee
import com.example.data.model.MobileInvitePointer
import com.example.data.model.NotificationItem
import com.example.data.model.UserProfile
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthRepository(private val context: Context) {
    private val auth = Firebase.auth
    private val db: FirebaseFirestore = FirestoreProvider.get(context)
    private val credentialManager = CredentialManager.create(context)

    fun currentUser(): FirebaseUser? = auth.currentUser

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun attemptAutoSignIn(activityContext: Context): Result<FirebaseUser?> {
        return try {
            if (auth.currentUser != null) return Result.success(auth.currentUser)
            val webClientId = context.getString(R.string.default_web_client_id)
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authRes = auth.signInWithCredential(firebaseCred).await()
                Result.success(authRes.user)
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            Result.success(null)
        } catch (e: Exception) {
            Log.w("AuthRepository", "Auto sign-in skipped: ${e.message}")
            Result.success(null)
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        return try {
            val webClientId = context.getString(R.string.default_web_client_id)
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authRes = auth.signInWithCredential(firebaseCred).await()
                val user = authRes.user
                    ?: return Result.failure(IllegalStateException("Google Sign-In returned empty user"))
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Unsupported credential type returned"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("AuthRepository", "Google Sign-In credential flow cancelled by user or play-services configuration: ${e.message}", e)
            Result.failure(IllegalStateException("Google Sign-In was cancelled. Please select an account to continue.", e))
        } catch (e: Exception) {
            Log.w("AuthRepository", "Google Sign-In failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                auth.signOut()
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("AuthRepository", "Sign out cleanup warning: ${e.message}")
            }
        }
    }

    suspend fun checkIsSuperAdmin(user: FirebaseUser?): Boolean {
        if (user == null) return false
        val email = user.email?.trim()?.lowercase()
        if (email in SUPER_ADMIN_EMAILS && user.isEmailVerified) {
            return true
        }
        return try {
            val snap = db.collection("superAdmins").document(user.uid).get().await()
            snap.exists() && snap.getBoolean("active") != false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncSuperAdminAuthorization(user: FirebaseUser?): Result<Boolean> {
        if (user == null) return Result.success(false)
        val email = user.email?.trim()?.lowercase().orEmpty()
        if (email in SUPER_ADMIN_EMAILS && user.isEmailVerified) {
            return try {
                val payload = mapOf(
                    "uid" to user.uid,
                    "email" to email,
                    "role" to "SUPER_ADMIN",
                    "active" to true,
                    "authorizedBy" to "email_allowlist",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("superAdmins").document(user.uid).set(payload).await()
                Result.success(true)
            } catch (e: Exception) {
                Log.w("AuthRepository", "Super Admin Firestore sync warning: ${e.message}")
                // Still authorized by verified email token in Firestore rules
                Result.success(true)
            }
        }
        return try {
            val snap = db.collection("superAdmins").document(user.uid).get().await()
            Result.success(snap.exists() && snap.getBoolean("active") != false)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchBusinessById(businessId: String): Result<Business?> {
        if (businessId.isBlank()) return Result.success(null)
        return try {
            val snap = db.collection("businesses").document(businessId).get().await()
            Result.success(snap.toObject(Business::class.java, FirestoreProvider.estimateOption))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val reg = db.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.GET, "users/$uid")
                    return@addSnapshotListener
                }
                val profile = snap?.toObject(UserProfile::class.java, FirestoreProvider.estimateOption)
                trySend(profile)
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveUserProfile(
        uid: String,
        fullName: String,
        mobileNumber: String,
        mobileVerified: Boolean,
        email: String,
        preferredLanguage: String,
        cityArea: String,
        photoUri: String = "",
        savedAddresses: List<String> = emptyList(),
        promoNotifications: Boolean = true
    ): Result<Unit> {
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val normalizedMobile = normalizeMobile(mobileNumber)
            if (existing.exists()) {
                val updates = mapOf(
                    "fullName" to fullName.trim(),
                    "mobileNumber" to normalizedMobile,
                    "mobileVerified" to mobileVerified,
                    "email" to email.trim(),
                    "preferredLanguage" to preferredLanguage,
                    "cityArea" to cityArea.trim(),
                    "photoUri" to photoUri,
                    "savedAddresses" to savedAddresses,
                    "promoNotifications" to promoNotifications,
                    "updatedAt" to serverTs()
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to fullName.trim().ifBlank { "ONE SHOP User" },
                    "mobileNumber" to normalizedMobile,
                    "mobileVerified" to mobileVerified,
                    "email" to email.trim(),
                    "preferredLanguage" to preferredLanguage,
                    "cityArea" to cityArea.trim(),
                    "photoUri" to photoUri,
                    "savedAddresses" to savedAddresses,
                    "favouriteShopIds" to emptyList<String>(),
                    "recentShopIds" to emptyList<String>(),
                    "promoNotifications" to promoNotifications,
                    "loyaltyPoints" to 0L,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(uid: String, languageCode: String): Result<Unit> {
        return try {
            db.collection("users").document(uid).update(
                mapOf("preferredLanguage" to languageCode, "updatedAt" to serverTs())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleFavouriteShop(uid: String, businessId: String, currentlyFav: Boolean): Result<Unit> {
        return try {
            val op = if (currentlyFav) {
                FieldValue.arrayRemove(businessId)
            } else {
                FieldValue.arrayUnion(businessId)
            }
            db.collection("users").document(uid).update(
                mapOf("favouriteShopIds" to op, "updatedAt" to serverTs())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun recordRecentShop(uid: String, businessId: String, currentRecent: List<String>) {
        try {
            val next = (listOf(businessId) + currentRecent.filterNot { it == businessId }).take(15)
            db.collection("users").document(uid).update(
                mapOf("recentShopIds" to next, "updatedAt" to serverTs())
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun lookupMobileInvite(mobileNumber: String): Result<MobileInvitePointer?> {
        val clean = normalizeMobile(mobileNumber)
        if (clean.length < 8) return Result.success(null)
        return try {
            val snap = db.collection("mobileInvites").document(clean).get().await()
            val invite = snap.toObject(MobileInvitePointer::class.java, FirestoreProvider.estimateOption)
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "mobileInvites/$clean")
            Result.failure(e)
        }
    }

    suspend fun acceptMobileInvite(uid: String, invite: MobileInvitePointer): Result<Unit> {
        return try {
            val bizRef = db.collection("businesses").document(invite.businessId)
            bizRef.update(
                mapOf(
                    "staffUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to serverTs()
                )
            ).await()

            if (invite.employeeDocId.isNotBlank()) {
                bizRef.collection("employees").document(invite.employeeDocId).update(
                    mapOf(
                        "employeeUid" to uid,
                        "status" to "Active",
                        "updatedAt" to serverTs()
                    )
                ).await()
            }

            db.collection("mobileInvites").document(invite.mobileNumber).update(
                mapOf(
                    "status" to "Accepted",
                    "updatedAt" to serverTs()
                )
            ).await()

            if (invite.branchId.isNotBlank()) {
                db.collection("branches").document(invite.branchId).update(
                    mapOf(
                        "staffUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to serverTs()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "mobileInvites/${invite.mobileNumber}")
            Result.failure(e)
        }
    }

    fun observeOwnedBusinesses(uid: String): Flow<List<Business>> = callbackFlow {
        val reg = db.collection("businesses")
            .whereEqualTo("ownerUid", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Business::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeStaffBusinesses(uid: String): Flow<List<Business>> = callbackFlow {
        val reg = db.collection("businesses")
            .whereArrayContains("staffUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Business::class.java, FirestoreProvider.estimateOption)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyEmployeeAssignment(businessId: String, uid: String): Flow<Employee?> = callbackFlow {
        val reg = db.collection("businesses").document(businessId)
            .collection("employees")
            .whereEqualTo("employeeUid", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/employees")
                    return@addSnapshotListener
                }
                val emp = snap?.documents?.firstOrNull()
                    ?.toObject(Employee::class.java, FirestoreProvider.estimateOption)
                trySend(emp)
            }
        awaitClose { reg.remove() }
    }

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = callbackFlow {
        val reg = db.collection("notifications")
            .whereEqualTo("recipientUid", uid)
            .limit(50)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "notifications")
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull {
                    it.toObject(NotificationItem::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun markNotificationRead(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId)
                .update("read", true)
                .await()
        } catch (_: Exception) {
        }
    }

    suspend fun createNotification(
        recipientUid: String,
        title: String,
        body: String,
        category: String,
        targetRoute: String = ""
    ) {
        if (recipientUid.isBlank()) return
        try {
            val id = FirestoreProvider.newId("notif")
            val payload = mapOf(
                "recipientUid" to recipientUid,
                "title" to title.take(140),
                "body" to body.take(400),
                "category" to category.take(40),
                "targetRoute" to targetRoute.take(120),
                "read" to false,
                "createdAt" to serverTs()
            )
            db.collection("notifications").document(id).set(payload).await()
        } catch (e: Exception) {
            Log.w("AuthRepository", "Notification write skipped: ${e.message}")
        }
    }

    fun observeActiveAnnouncements(): Flow<List<Announcement>> = callbackFlow {
        val reg = db.collection("announcements")
            .whereEqualTo("active", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "announcements")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Announcement::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    companion object {
        private val SUPER_ADMIN_EMAILS = setOf(
            "homepc21111@gmail.com",
            "avikmayra1@gmail.com"
        )

        fun normalizeMobile(raw: String): String {
            val digits = raw.filter { it.isDigit() }
            return when {
                digits.length == 10 -> "+91$digits"
                raw.trim().startsWith("+") -> "+$digits"
                digits.isNotEmpty() -> "+$digits"
                else -> ""
            }
        }
    }
}
