package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.extractFirestoreMessage
import com.example.data.model.Announcement
import com.example.data.model.Business
import com.example.data.model.Review
import com.example.data.repository.BusinessRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SuperAdminUiState(
    val allBusinesses: List<Business> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val reportedReviews: List<Review> = emptyList(),
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
)

class SuperAdminViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = BusinessRepository(app)
    private val _state = MutableStateFlow(SuperAdminUiState())
    val state: StateFlow<SuperAdminUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun start() {
        if (job != null) return
        job = viewModelScope.launch {
            launch {
                repo.observeAllBusinessesForSuperAdmin().collect { list ->
                    _state.update { it.copy(allBusinesses = list) }
                    refreshReportedReviews(list.map { it.id })
                }
            }
            launch {
                repo.observeAllAnnouncementsForSuperAdmin().collect { list ->
                    _state.update { it.copy(announcements = list) }
                }
            }
        }
    }

    private fun refreshReportedReviews(bizIds: List<String>) {
        if (bizIds.isEmpty()) return
        viewModelScope.launch {
            val revs = repo.fetchReportedReviews(bizIds)
            _state.update { it.copy(reportedReviews = revs) }
        }
    }

    fun updateApproval(business: Business, newStatus: String, reason: String = "") {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            repo.updateBusinessApprovalBySuperAdmin(business, newStatus, reason)
                .onSuccess {
                    _state.update { it.copy(isBusy = false, bannerMessage = "${business.businessName} -> $newStatus") }
                }
                .onFailure { err ->
                    _state.update { it.copy(isBusy = false, errorMessage = extractFirestoreMessage(err, "Status update failed")) }
                }
        }
    }

    fun updateSubscription(businessId: String, tier: String, status: String) {
        viewModelScope.launch {
            repo.updateSubscriptionBySuperAdmin(businessId, tier, status)
                .onSuccess { _state.update { it.copy(bannerMessage = "Subscription updated to $tier ($status)") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Update failed")) } }
        }
    }

    fun createAnnouncement(title: String, message: String, uid: String) {
        viewModelScope.launch {
            repo.createAnnouncement(title, message, uid)
                .onSuccess { _state.update { it.copy(bannerMessage = "Announcement published") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = extractFirestoreMessage(err, "Publish failed")) } }
        }
    }

    fun deleteAnnouncement(id: String) {
        viewModelScope.launch {
            repo.deleteAnnouncement(id)
        }
    }

    fun moderateReview(review: Review, hide: Boolean) {
        viewModelScope.launch {
            repo.moderateReview(review.businessId, review.id, hide)
                .onSuccess {
                    _state.update { cur ->
                        cur.copy(
                            reportedReviews = cur.reportedReviews.filterNot { it.id == review.id },
                            bannerMessage = if (hide) "Review hidden" else "Review dismissed & kept visible"
                        )
                    }
                }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(bannerMessage = null, errorMessage = null) }
    }
}
