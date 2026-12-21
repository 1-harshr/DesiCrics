package com.harsh.desicrics.ui.profile

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.api.ProfileError
import com.harsh.desicrics.api.UpdateProfileRequest
import com.harsh.desicrics.data.AuthRepository
import com.harsh.desicrics.data.AuthUser
import com.harsh.desicrics.data.UserRepository
import com.harsh.desicrics.model.BattingStyle
import com.harsh.desicrics.model.BowlingStyle
import com.harsh.desicrics.model.PlayerRole
import com.harsh.desicrics.model.UserProfile
import com.harsh.desicrics.ui.teams.attempt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ProfileFormError {
    data class Invalid(val error: ProfileError) : ProfileFormError
    data object SaveFailed : ProfileFormError
}

data class ProfileFormState(
    val loading: Boolean = true,
    val name: String = "",
    val phone: String = "",
    /** The number came from phone sign-in, so it's already verified and can't be edited here. */
    val phoneVerified: Boolean = false,
    val city: String = "",
    val role: PlayerRole = PlayerRole.BATTER,
    val battingStyle: BattingStyle = BattingStyle.RIGHT_HAND,
    val bowlingStyle: BowlingStyle = BowlingStyle.NONE,
    /** Kept as it is unless a new one is uploaded, so saving the form never drops an uploaded photo. */
    val photoUrl: String? = null,
    val uploadingPhoto: Boolean = false,
    val photoFailed: Boolean = false,
    val saving: Boolean = false,
    val error: ProfileFormError? = null,
    /**
     * The saved profile didn't load, so the fields are only a new user's defaults. Editing must not offer
     * them as the user's own: saving would overwrite the real city, photo and styles.
     */
    val loadFailed: Boolean = false,
    /** Something differs from the profile as loaded or last saved, so leaving would lose it. */
    val hasChanges: Boolean = false,
    /** Just saved, for the screen to close; survives the activity being recreated while saving. */
    val saved: Boolean = false,
)

/** Backs both first-time onboarding and later profile edits. */
class EditProfileViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileFormState())
    val state: StateFlow<ProfileFormState> = _state

    /** The form as loaded or last saved, to tell whether anything has changed since. */
    private var unchanged: ProfileFormState? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val user = authRepository.currentUser ?: return@launch
            val loaded = attempt { userRepository.getProfile() }
            val start = startingForm(user, authRepository.displayNameHint, loaded)
            unchanged = start
            // A draft restored after the app was recreated counts as a change.
            _state.value = start.withDraft().withChanges()
        }
    }

    /** Loads the profile again after it failed to. */
    fun retry() {
        _state.update { it.copy(loading = true, loadFailed = false) }
        load()
    }

    fun update(transform: (ProfileFormState) -> ProfileFormState) =
        _state.update { transform(it).copy(error = null).also(::keepDraft).withChanges() }

    private fun ProfileFormState.withChanges() = copy(hasChanges = unchanged?.let { changedFrom(it) } ?: false)

    /**
     * What's typed but not saved yet, kept in saved state so it survives the system recreating the screen
     * or killing the app in the background; onboarding asks for it over three steps before saving.
     */
    private fun keepDraft(form: ProfileFormState) {
        savedState[KEY_NAME] = form.name
        savedState[KEY_PHONE] = form.phone
        savedState[KEY_CITY] = form.city
        savedState[KEY_ROLE] = form.role.name
        savedState[KEY_BATTING] = form.battingStyle.name
        savedState[KEY_BOWLING] = form.bowlingStyle.name
    }

    private fun ProfileFormState.withDraft(): ProfileFormState = copy(
        name = savedState[KEY_NAME] ?: name,
        // A number verified by phone sign-in can't be edited, so a draft never replaces it.
        phone = if (phoneVerified) phone else savedState[KEY_PHONE] ?: phone,
        city = savedState[KEY_CITY] ?: city,
        role = savedState.get<String>(KEY_ROLE)?.let { n -> PlayerRole.entries.firstOrNull { it.name == n } } ?: role,
        battingStyle = savedState.get<String>(KEY_BATTING)?.let { n -> BattingStyle.entries.firstOrNull { it.name == n } } ?: battingStyle,
        bowlingStyle = savedState.get<String>(KEY_BOWLING)?.let { n -> BowlingStyle.entries.firstOrNull { it.name == n } } ?: bowlingStyle,
    )

    /** Uploads straight away, before the form is saved; needs a profile to attach to, so onboarding asks after saving. */
    fun uploadPhoto(jpeg: ByteArray?) {
        if (jpeg == null) return
        _state.update { it.copy(uploadingPhoto = true, photoFailed = false) }
        viewModelScope.launch {
            try {
                val profile = userRepository.uploadPhoto(jpeg)
                _state.update { it.copy(photoUrl = profile.photoUrl, uploadingPhoto = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(uploadingPhoto = false, photoFailed = true) }
            }
        }
    }

    /** Runs the server's checks without saving, for a form split over steps. False shows the error. */
    fun check(): Boolean {
        val error = _state.value.toRequest().validate() ?: return true
        _state.update { it.copy(error = ProfileFormError.Invalid(error)) }
        return false
    }

    /** Once saved, [ProfileFormState.saved] tells the screen to close. */
    fun save() {
        val request = _state.value.toRequest()
        // Same check the server runs, for instant feedback.
        request.validate()?.let { error ->
            _state.update { it.copy(error = ProfileFormError.Invalid(error)) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                userRepository.saveProfile(request)
                unchanged = _state.value
                // What's saved is the profile now, whatever failed to load before.
                _state.update { it.copy(hasChanges = false, saved = true, loadFailed = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = ProfileFormError.SaveFailed) }
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }

    /** The screen has closed after [ProfileFormState.saved]. */
    fun savedHandled() = _state.update { it.copy(saved = false) }
}

/**
 * The form to start from: the saved profile, or a new one from the sign-in account when there is none.
 * If the profile couldn't be loaded it's the new one too, marked [ProfileFormState.loadFailed]: right for
 * onboarding, where the session already found no profile, but not for editing an existing one.
 */
internal fun startingForm(user: AuthUser, nameHint: String?, loaded: Result<UserProfile?>): ProfileFormState =
    loaded.getOrNull()?.let {
        ProfileFormState(
            loading = false,
            name = it.name,
            phone = it.phone,
            phoneVerified = user.phone != null && user.phone == it.phone,
            city = it.city,
            role = it.role,
            battingStyle = it.battingStyle,
            bowlingStyle = it.bowlingStyle,
            photoUrl = it.photoUrl,
        )
    } ?: ProfileFormState(
        loading = false,
        name = user.displayName ?: nameHint.orEmpty(),
        phone = user.phone.orEmpty(),
        phoneVerified = user.phone != null,
        // A new profile starts with the sign-in account's photo, e.g. from Google.
        photoUrl = user.photoUrl,
        loadFailed = loaded.isFailure,
    )

/** Whether the fields the user types or picks differ from [other]'s; the photo saves on its own, so it doesn't count. */
internal fun ProfileFormState.changedFrom(other: ProfileFormState): Boolean =
    toRequest().copy(photoUrl = null) != other.toRequest().copy(photoUrl = null)

private fun ProfileFormState.toRequest() = UpdateProfileRequest(
    name = name.trim(),
    phone = phone.trim(),
    city = city.trim(),
    role = role,
    battingStyle = battingStyle,
    bowlingStyle = bowlingStyle,
    photoUrl = photoUrl,
)

private const val KEY_NAME = "profile.name"
private const val KEY_PHONE = "profile.phone"
private const val KEY_CITY = "profile.city"
private const val KEY_ROLE = "profile.role"
private const val KEY_BATTING = "profile.battingStyle"
private const val KEY_BOWLING = "profile.bowlingStyle"
