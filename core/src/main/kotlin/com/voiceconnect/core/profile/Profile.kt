package com.voiceconnect.core.profile

enum class Gender(val code: String) {
    MALE("m"), FEMALE("f");

    companion object {
        fun of(code: String?): Gender? = entries.firstOrNull { it.code == code }
    }
}

/** Onboarding screens. Which ones a person sees, and in what order, depends on the profile they chose. */
enum class Step { PHONE, CHOOSE_PROFILE, FACE_CHECK, AVATAR, ABOUT, PLEDGE, DONE }

/**
 * Everything onboarding collects. No photos: [avatar] is the id of a built-in illustrated avatar,
 * and [faceChecked] only records that the on-phone face check passed.
 */
data class Profile(
    /** Phone number confirmed by OTP (kept on this phone only, never shared with other users). */
    val phone: String? = null,
    val gender: Gender? = null,
    val name: String? = null,
    val avatar: String? = null,
    val languages: List<String> = emptyList(),
    val faceChecked: Boolean = false,
    val pledged: Boolean = false,
)

/**
 * State-based onboarding: the next screen is worked out from what the profile already has,
 * so a finished profile never sees onboarding again and a half-done one resumes where it stopped.
 *  - Phone OTP first, when [otp] is on (the app has a sign-in service set up)
 *  - Male:   About you (name + language) -> Avatar -> Safety pledge
 *  - Female: Face check -> Avatar -> About you -> Safety pledge
 */
object Onboarding {
    fun steps(gender: Gender?, otp: Boolean = false): List<Step> = (if (otp) listOf(Step.PHONE) else emptyList()) + when (gender) {
        null -> listOf(Step.CHOOSE_PROFILE)
        Gender.MALE -> listOf(Step.CHOOSE_PROFILE, Step.ABOUT, Step.AVATAR, Step.PLEDGE)
        Gender.FEMALE -> listOf(Step.CHOOSE_PROFILE, Step.FACE_CHECK, Step.AVATAR, Step.ABOUT, Step.PLEDGE)
    }

    private fun isDone(p: Profile, s: Step) = when (s) {
        Step.PHONE -> p.phone != null
        Step.CHOOSE_PROFILE -> p.gender != null
        Step.FACE_CHECK -> p.faceChecked
        Step.AVATAR -> p.avatar != null && Avatars.belongsTo(p.avatar, p.gender)
        Step.ABOUT -> validName(p.name) != null && p.languages.isNotEmpty()
        Step.PLEDGE -> p.pledged
        Step.DONE -> true
    }

    fun next(p: Profile, otp: Boolean = false): Step = steps(p.gender, otp).firstOrNull { !isDone(p, it) } ?: Step.DONE

    fun done(p: Profile, otp: Boolean = false) = next(p, otp) == Step.DONE

    /** "Step 2 of 4" for the progress bar. */
    fun position(p: Profile, otp: Boolean = false): Pair<Int, Int> {
        val all = steps(p.gender, otp)
        val i = all.indexOf(next(p, otp)).let { if (it < 0) all.size else it }
        return (i + 1).coerceAtMost(all.size) to all.size
    }

    /** Back button: undo the step before the current one, so it shows again (keeping what was typed). */
    fun back(p: Profile, otp: Boolean = false): Profile {
        val all = steps(p.gender, otp)
        val i = all.indexOf(next(p, otp))
        val prev = if (i <= 0) return p else all[i - 1]
        return when (prev) {
            Step.PHONE -> p // a confirmed number isn't undone by Back
            Step.CHOOSE_PROFILE -> Profile(phone = p.phone, name = p.name, languages = p.languages)
            Step.FACE_CHECK -> p.copy(faceChecked = false)
            Step.AVATAR -> p.copy(avatar = null)
            Step.ABOUT -> p.copy(languages = emptyList())
            Step.PLEDGE -> p.copy(pledged = false)
            Step.DONE -> p
        }
    }

    /** Picking a profile type: a female profile always needs its own face check; avatars are per type. */
    fun choose(p: Profile, g: Gender): Profile =
        if (p.gender == g) p else p.copy(gender = g, faceChecked = false, avatar = null, pledged = false)

    /** Usernames: 2-20 letters, digits, spaces, dots or underscores. Returns the cleaned name or null. */
    fun validName(raw: String?): String? {
        val n = raw?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        if (n.length !in 2..20) return null
        if (!n.all { it.isLetterOrDigit() || it == ' ' || it == '.' || it == '_' }) return null
        if (n.none { it.isLetter() }) return null
        return n
    }

    /** Indian mobile numbers: 10 digits starting 6-9, with or without +91 / 0. Returns +91XXXXXXXXXX or null. */
    fun indianMobile(raw: String): String? {
        var d = raw.filter { it.isDigit() }
        if (d.length == 12 && d.startsWith("91")) d = d.drop(2)
        if (d.length == 11 && d.startsWith("0")) d = d.drop(1)
        return if (d.length == 10 && d[0] in '6'..'9') "+91$d" else null
    }

    const val MAX_LANGUAGES = 3
    val languages = listOf("English", "Hindi", "Tamil", "Telugu", "Kannada", "Malayalam", "Bengali", "Marathi", "Gujarati", "Punjabi", "Odia", "Urdu")

    fun toggleLanguage(current: List<String>, lang: String): List<String> = when {
        lang in current -> current - lang
        current.size >= MAX_LANGUAGES -> current
        else -> current + lang
    }
}

/** Built-in illustrated avatars (no real photos). Ids match the drawables avatar_<id>. */
object Avatars {
    val female = (1..8).map { "f$it" }
    val male = (1..8).map { "m$it" }

    fun forGender(g: Gender?): List<String> = when (g) {
        Gender.FEMALE -> female
        Gender.MALE -> male
        null -> emptyList()
    }

    fun belongsTo(id: String?, g: Gender?) = id != null && id in forGender(g)

    /** Only known ids are accepted from other phones, so nothing else can be shown as an avatar. */
    fun safe(id: String?): String? = id?.takeIf { it in female || it in male }
}
