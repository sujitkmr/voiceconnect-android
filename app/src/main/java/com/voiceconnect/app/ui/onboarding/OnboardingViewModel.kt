package com.voiceconnect.app.ui.onboarding

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.AuthRepository
import com.voiceconnect.app.data.ProfileRepository
import com.voiceconnect.app.data.SessionStore
import com.voiceconnect.core.domain.AgeCheck
import com.voiceconnect.core.domain.AgePolicy
import com.voiceconnect.core.domain.Validators
import com.voiceconnect.core.model.AccountStatus
import com.voiceconnect.core.model.Gender
import com.voiceconnect.core.domain.ListenerRate
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.VerificationStatus
import com.voiceconnect.core.safety.ContentScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class OnboardingState(
    val dateOfBirth: LocalDate? = null,
    val ageError: String? = null,
    val blockedUnderage: Boolean = false,
    val mobile: String = "",
    val mobileError: String? = null,
    val otpRequestId: String? = null,
    val otpDestination: String = "",
    val otp: String = "",
    val otpError: String? = null,
    val resendIn: Int = 0,
    val email: String = "",
    val emailError: String? = null,
    val emailRequestId: String? = null,
    val emailOtp: String = "",
    val emailVerified: Boolean = false,
    /** Woman = listener, man = speaker. Chosen once here and locked afterwards. */
    val gender: Gender? = null,
    val ratePerMinute: Int = ListenerRate.DEFAULT,
    val fullName: String = "",
    val city: String = "",
    val state: String = "",
    val avatar: Uri? = null,
    val fieldErrors: Map<String, String> = emptyMap(),
    val languages: Set<String> = emptySet(),
    val bio: String = "",
    val bioError: String? = null,
    val interests: Set<String> = emptySet(),
    val selfieStatus: VerificationStatus = VerificationStatus.NOT_STARTED,
    val idStatus: VerificationStatus = VerificationStatus.NOT_STARTED,
    val privacy: PrivacySettings = PrivacySettings(),
    val acceptedTerms: Boolean = false,
    val acceptedPrivacy: Boolean = false,
    val acceptedGuidelines: Boolean = false,
    /** One tick on the mobile screen: "I'm 18 or older and agree to the Terms, Privacy Policy and Guidelines". */
    val agreed: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val allConsents get() = acceptedTerms && acceptedPrivacy && acceptedGuidelines
}

/** Drives the ten onboarding steps. Each step validates locally, then the server validates again. */
class OnboardingViewModel(
    private val auth: AuthRepository,
    private val profile: ProfileRepository,
    private val session: SessionStore,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state
    private val screen = ContentScreen()
    private var timer: Job? = null

    fun clearError() = _state.update { it.copy(error = null) }

    /** Forgets every answer, so a second person signing up on this phone starts from a blank form. */
    fun reset() {
        timer?.cancel()
        _state.value = OnboardingState()
    }

    private fun launchTask(onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                block()
                _state.update { it.copy(loading = false) }
                onSuccess()
            } catch (e: AppException) {
                _state.update { it.copy(loading = false, error = e.userMessage) }
            }
        }
    }

    // O2 age gate
    fun setDateOfBirth(date: LocalDate) = _state.update { it.copy(dateOfBirth = date, ageError = null) }

    fun confirmAge(onAdult: () -> Unit) {
        when (AgePolicy.check(_state.value.dateOfBirth, LocalDate.now())) {
            is AgeCheck.Adult -> onAdult()
            AgeCheck.Underage -> _state.update { it.copy(blockedUnderage = true, dateOfBirth = null) }
            AgeCheck.Missing -> _state.update { it.copy(ageError = "Select your date of birth") }
            AgeCheck.Invalid -> _state.update { it.copy(ageError = "Enter a valid date of birth") }
        }
    }

    // Mobile screen consent (replaces the separate age gate and consent steps)
    fun setAgreed(v: Boolean) = _state.update {
        it.copy(agreed = v, acceptedTerms = v, acceptedPrivacy = v, acceptedGuidelines = v, mobileError = null)
    }

    // O3 mobile
    fun setMobile(v: String) = _state.update { it.copy(mobile = v.filter { c -> c.isDigit() }.take(10), mobileError = null) }

    fun sendOtp(onSent: () -> Unit) {
        if (!_state.value.agreed) { _state.update { it.copy(mobileError = "Tick the box to confirm you're 18+ and agree") }; return }
        val err = Validators.mobileError(_state.value.mobile)
        if (err != null) { _state.update { it.copy(mobileError = err) }; return }
        launchTask(onSent) {
            val t = auth.sendMobileOtp(_state.value.mobile)
            _state.update { it.copy(otpRequestId = t.requestId, otpDestination = t.destinationMasked, otp = "", otpError = null) }
            startTimer(t.resendAfterSeconds)
        }
    }

    private fun startTimer(seconds: Int) {
        timer?.cancel()
        timer = viewModelScope.launch {
            for (s in seconds downTo 0) {
                _state.update { it.copy(resendIn = s) }
                delay(1000)
            }
        }
    }

    // O4 OTP
    fun setOtp(v: String) = _state.update { it.copy(otp = v, otpError = null) }

    fun verifyOtp(onVerified: (isNewUser: Boolean, onboarded: Boolean) -> Unit) {
        val s = _state.value
        if (Validators.otpError(s.otp) != null) { _state.update { it.copy(otpError = "Enter the 6-digit code") }; return }
        val requestId = s.otpRequestId ?: return
        var result: Pair<Boolean, Boolean> = true to false
        launchTask({ onVerified(result.first, result.second) }) {
            val signedIn = auth.verifyMobileOtp(requestId, s.otp)
            session.signIn(signedIn.userId, signedIn.accessToken, onboardingComplete = false)
            var onboarded = false
            if (!signedIn.isNewUser) {
                runCatching { profile.refresh() }
                onboarded = profile.me.value?.status in setOf(AccountStatus.ACTIVE, AccountStatus.UNDER_REVIEW, AccountStatus.SUSPENDED)
                if (onboarded) session.markOnboardingComplete()
            }
            result = signedIn.isNewUser to onboarded
        }
    }

    // O5 email (optional)
    fun setEmail(v: String) = _state.update { it.copy(email = v.trim(), emailError = null) }
    fun setEmailOtp(v: String) = _state.update { it.copy(emailOtp = v) }

    fun sendEmailOtp() {
        val err = Validators.emailError(_state.value.email)
        if (err != null) { _state.update { it.copy(emailError = err) }; return }
        launchTask {
            val t = auth.sendEmailOtp(_state.value.email)
            _state.update { it.copy(emailRequestId = t.requestId, emailOtp = "") }
            startTimer(t.resendAfterSeconds)
        }
    }

    fun verifyEmail(onVerified: () -> Unit) {
        val id = _state.value.emailRequestId ?: return
        launchTask(onVerified) {
            auth.verifyEmailOtp(id, _state.value.emailOtp)
            _state.update { it.copy(emailVerified = true) }
        }
    }

    // O6 personal details
    fun setFullName(v: String) = _state.update { it.copy(fullName = v.take(40), fieldErrors = it.fieldErrors - "name") }
    fun setCity(v: String) = _state.update { it.copy(city = v.take(40), fieldErrors = it.fieldErrors - "city") }
    fun setStateName(v: String) = _state.update { it.copy(state = v, fieldErrors = it.fieldErrors - "state") }
    fun setAvatar(uri: Uri?) = _state.update { it.copy(avatar = uri) }

    fun savePersonal(onSaved: () -> Unit) {
        val s = _state.value
        val errors = buildMap {
            Validators.nameError(s.fullName)?.let { put("name", it) }
            if (screen.screen(s.fullName).isNotEmpty()) put("name", "Use your name only, without contact details")
            Validators.requiredError(s.city, "city")?.let { put("city", it) }
            Validators.requiredError(s.state, "state")?.let { put("state", it) }
        }
        if (errors.isNotEmpty()) { _state.update { it.copy(fieldErrors = errors) }; return }
        val dob = s.dateOfBirth ?: return
        launchTask(onSaved) { profile.saveBasics(s.fullName, dob, s.city, s.state, s.avatar) }
    }

    // O7 profile details
    fun toggleLanguage(code: String) = _state.update { st ->
        st.copy(languages = if (code in st.languages) st.languages - code else st.languages + code, error = null)
    }
    fun toggleInterest(i: String) = _state.update { st ->
        st.copy(interests = if (i in st.interests) st.interests - i else if (st.interests.size < 6) st.interests + i else st.interests)
    }
    fun setBio(v: String) = _state.update { it.copy(bio = v.take(Validators.BIO_MAX), bioError = null) }

    fun saveDetails(onSaved: () -> Unit) {
        val s = _state.value
        if (s.languages.isEmpty()) { _state.update { it.copy(error = "Pick at least one language") }; return }
        val issue = screen.screen(s.bio).firstOrNull()
        if (issue != null) { _state.update { it.copy(bioError = issue.message) }; return }
        launchTask(onSaved) { profile.saveDetails(s.languages.toList(), s.bio, s.interests.toList()) }
    }

    fun setGender(g: Gender) = _state.update { it.copy(gender = g, fieldErrors = it.fieldErrors - "gender") }
    fun setRate(r: Int) = _state.update { it.copy(ratePerMinute = r.coerceIn(ListenerRate.MIN, ListenerRate.MAX)) }

    /**
     * The single "About you" step: name, date of birth, languages, optional photo and city.
     * Saves the profile, default privacy settings and the consent given on the mobile screen, then opens Home.
     */
    fun finishSignup(onDone: () -> Unit) {
        val s = _state.value
        val errors = buildMap {
            if (s.gender == null) put("gender", "Choose woman or man")
            Validators.nameError(s.fullName)?.let { put("name", it) }
            if (screen.screen(s.fullName).isNotEmpty()) put("name", "Use your name only, without contact details")
            if (s.dateOfBirth == null) put("dob", "Select your date of birth")
        }
        if (errors.isNotEmpty()) { _state.update { it.copy(fieldErrors = errors) }; return }
        when (AgePolicy.check(s.dateOfBirth, LocalDate.now())) {
            is AgeCheck.Adult -> Unit
            AgeCheck.Underage -> { _state.update { it.copy(blockedUnderage = true) }; return }
            else -> { _state.update { it.copy(fieldErrors = mapOf("dob" to "Enter a valid date of birth")) }; return }
        }
        if (s.languages.isEmpty()) { _state.update { it.copy(error = "Pick at least one language you speak") }; return }
        val dob = s.dateOfBirth ?: return
        val gender = s.gender ?: return
        launchTask(onDone) {
            profile.saveBasics(s.fullName, dob, s.city, "", s.avatar)
            profile.setRole(gender, if (gender == Gender.FEMALE) s.ratePerMinute else null)
            profile.saveDetails(s.languages.toList(), "", emptyList())
            profile.updatePrivacy(s.privacy.copy(availableForCalls = true))
            profile.completeOnboarding(LEGAL_VERSION)
            session.markOnboardingComplete()
        }
    }

    /** Shows the saved verification state when the Get verified screen is opened from the profile. */
    fun loadVerification(selfie: VerificationStatus, id: VerificationStatus) =
        _state.update { it.copy(selfieStatus = selfie, idStatus = id) }

    // O8 verification
    fun uploadSelfie(uri: Uri) = launchTask {
        profile.uploadSelfie(uri)
        _state.update { it.copy(selfieStatus = VerificationStatus.PENDING) }
    }

    fun uploadId(uri: Uri) = launchTask {
        profile.uploadIdDocument(uri)
        _state.update { it.copy(idStatus = VerificationStatus.PENDING) }
    }

    // O9 privacy and consent
    fun updatePrivacy(p: PrivacySettings) = _state.update { it.copy(privacy = p) }
    fun setTerms(v: Boolean) = _state.update { it.copy(acceptedTerms = v) }
    fun setPrivacyAccepted(v: Boolean) = _state.update { it.copy(acceptedPrivacy = v) }
    fun setGuidelines(v: Boolean) = _state.update { it.copy(acceptedGuidelines = v) }

    fun complete(onDone: () -> Unit) {
        if (!_state.value.allConsents) { _state.update { it.copy(error = "Please accept all three to continue") }; return }
        launchTask(onDone) {
            profile.updatePrivacy(_state.value.privacy)
            profile.completeOnboarding(LEGAL_VERSION)
            session.markOnboardingComplete()
        }
    }

    companion object {
        const val LEGAL_VERSION = "2026-12-11"
    }
}
