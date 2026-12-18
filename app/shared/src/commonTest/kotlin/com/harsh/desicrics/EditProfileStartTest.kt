package com.harsh.desicrics

import com.harsh.desicrics.data.AuthUser
import com.harsh.desicrics.model.BowlingStyle
import com.harsh.desicrics.model.UserProfile
import com.harsh.desicrics.ui.profile.startingForm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What Edit profile starts from, and that a failed load isn't taken for "no profile yet" (#93). */
class EditProfileStartTest {

    private val user = AuthUser("u1", "Rohan from Google", null, null, "https://google/photo.jpg")
    private val saved = UserProfile("u1", "Rohan Iyer", city = "Pune", photoUrl = "/images/abc", bowlingStyle = BowlingStyle.RIGHT_ARM_OFF_SPIN)

    @Test
    fun aSavedProfileFillsTheForm() {
        val form = startingForm(user, null, Result.success(saved))
        assertEquals("Pune", form.city)
        assertEquals("/images/abc", form.photoUrl)
        assertEquals(BowlingStyle.RIGHT_ARM_OFF_SPIN, form.bowlingStyle)
        assertFalse(form.loadFailed)
    }

    @Test
    fun noProfileYetStartsFromTheSignInAccount() {
        val form = startingForm(user, null, Result.success(null))
        assertEquals("Rohan from Google", form.name)
        assertEquals("https://google/photo.jpg", form.photoUrl)
        assertFalse(form.loadFailed)
    }

    @Test
    fun aFailedLoadIsMarkedSoEditingDoesNotOfferDefaults() {
        val form = startingForm(user, null, Result.failure(RuntimeException("offline")))
        assertTrue(form.loadFailed)
        assertFalse(form.loading)
    }
}
