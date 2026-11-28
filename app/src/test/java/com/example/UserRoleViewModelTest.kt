package com.example

import com.example.data.model.Business
import com.example.viewmodel.BusinessVerificationState
import com.example.viewmodel.UserRoleViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserRoleViewModelTest {
    @Test
    fun authorizedSuperAdminEmails_requireVerifiedAllowlistedEmail() {
        assertTrue(UserRoleViewModel.isAuthorizedSuperAdminEmail("homepc21111@gmail.com", true))
        assertTrue(UserRoleViewModel.isAuthorizedSuperAdminEmail("AVIKMAYRA1@GMAIL.COM", true))
        assertFalse(UserRoleViewModel.isAuthorizedSuperAdminEmail("homepc21111@gmail.com", false))
        assertFalse(UserRoleViewModel.isAuthorizedSuperAdminEmail("avikmayra1@gmail.com", false))
        assertFalse(UserRoleViewModel.isAuthorizedSuperAdminEmail("other@gmail.com", true))
        assertFalse(UserRoleViewModel.isAuthorizedSuperAdminEmail(null, true))
    }

    @Test
    fun resolveVerificationState_mapsAllBusinessStatusesAccurately() {
        assertEquals(BusinessVerificationState.NotRegistered, UserRoleViewModel.resolveVerificationState(null))

        val draft = Business(id = "b1", status = "Draft")
        assertTrue(UserRoleViewModel.resolveVerificationState(draft) is BusinessVerificationState.Draft)

        val submitted = Business(id = "b2", status = "Submitted")
        val pending = UserRoleViewModel.resolveVerificationState(submitted)
        assertTrue(pending is BusinessVerificationState.PendingVerification)
        assertEquals("Submitted", (pending as BusinessVerificationState.PendingVerification).stage)

        val approved = Business(id = "b3", status = "Approved")
        assertTrue(UserRoleViewModel.resolveVerificationState(approved) is BusinessVerificationState.Approved)

        val rejected = Business(id = "b4", status = "Rejected", rejectionReason = "Missing GSTIN")
        val rejState = UserRoleViewModel.resolveVerificationState(rejected)
        assertTrue(rejState is BusinessVerificationState.Rejected)
        assertEquals("Missing GSTIN", (rejState as BusinessVerificationState.Rejected).reason)

        val suspended = Business(id = "b5", status = "Suspended")
        assertTrue(UserRoleViewModel.resolveVerificationState(suspended) is BusinessVerificationState.Suspended)
    }
}
