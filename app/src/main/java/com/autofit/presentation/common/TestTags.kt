package com.autofit.presentation.common

/**
 * Stable ids for automated UI tests (androidTest `onNodeWithTag`, Maestro `id:`). Naming: `screen_element[_index]`,
 * lower_snake_case, indexes 1-based. They are exposed as Android resource ids by `testTagsAsResourceId` in MainActivity.
 * New interactive UI gets an id here (CLAUDE.md section 6). No behaviour depends on these strings.
 */
object TestTags {
    // ---- Workout
    fun workoutEx(ex: Int) = "workout_ex_$ex"
    fun workoutExReason(ex: Int) = "workout_ex_${ex}_reason"
    fun workoutExCallout(ex: Int) = "workout_ex_${ex}_callout"
    fun setRow(ex: Int, set: Int) = "workout_ex_${ex}_set_$set"
    fun setWeight(ex: Int, set: Int) = "${setRow(ex, set)}_kg"
    fun setReps(ex: Int, set: Int) = "${setRow(ex, set)}_reps"
    fun setRir(ex: Int, set: Int) = "${setRow(ex, set)}_rir"
    fun setDone(ex: Int, set: Int) = "${setRow(ex, set)}_done"
    /** The "as planned" label under a ticked row saved as RirSource.PLANNED. */
    fun setPlanned(ex: Int, set: Int) = "${setRow(ex, set)}_planned"

    /** [tap] is the lower-case name: easy, good or hard. */
    fun effort(ex: Int, tap: String) = "workout_ex_${ex}_effort_$tap"

    const val WORKOUT_READINESS_LINE = "workout_readiness_line"
    const val WORKOUT_FINISH = "workout_finish"
    const val WORKOUT_ADD = "workout_add"

    // ---- Finish sheet
    const val FINISH_SHEET_FINISH = "finish_sheet_finish"
    const val FINISH_SHEET_KEEP = "finish_sheet_keep"
    const val FINISH_SHEET_AUTOMATIC = "finish_sheet_automatic"
    const val FINISH_SHEET_MANUAL = "finish_sheet_manual"

    // ---- Check-in sheet and Today chips
    const val CHECKIN_FRESH = "checkin_fresh"
    const val CHECKIN_TIRED = "checkin_tired"
    const val CHECKIN_RUNDOWN = "checkin_rundown"
    const val TODAY_CHECKIN_FRESH = "today_checkin_fresh"
    const val TODAY_CHECKIN_TIRED = "today_checkin_tired"
    const val TODAY_CHECKIN_RUNDOWN = "today_checkin_rundown"

    // ---- Today
    const val TODAY_READINESS = "today_readiness"
    const val TODAY_READINESS_HEADLINE = "today_readiness_headline"
    const val TODAY_UPNEXT = "today_upnext"
    const val TODAY_START_UPNEXT = "today_start_upnext"
    const val TODAY_START_EMPTY = "today_start_empty"

    // ---- Readiness screen
    const val READINESS_HEADLINE = "readiness_headline"
    const val READINESS_DELOAD_CARD = "readiness_deload_card"
    const val READINESS_PRIMARY = "readiness_primary"

    // ---- Bottom navigation (the real tabs are Today, Routine, History, Profile; there is no Progress tab)
    const val NAV_TODAY = "nav_today"
    const val NAV_ROUTINE = "nav_routine"
    const val NAV_HISTORY = "nav_history"
    const val NAV_PROFILE = "nav_profile"

    // ---- Profile edit
    /** [level] is the lower-case name: new, some, returning or consistent. */
    fun profileLevel(level: String) = "profile_level_$level"
    const val PROFILE_SAVE = "profile_save"

    // ---- Settings
    /** [scenario] is the lower-case name: off, green, yellow, red or deload. Debug builds only. */
    fun demo(scenario: String) = "demo_$scenario"
    const val SETTINGS_SHOW_RIR = "settings_show_rir"
    const val SETTINGS_ASK_CHECKIN = "settings_ask_checkin"

    // ---- Account (google-signin): Sign in, Create account, Verify your email, Profile hub > Account
    const val SIGNIN_GOOGLE = "signin_google"
    const val SIGNIN_EMAIL = "signin_email"
    const val SIGNIN_PASSWORD = "signin_password"
    const val SIGNIN_SUBMIT = "signin_submit"
    const val SIGNIN_FORGOT = "signin_forgot"
    const val SIGNIN_CREATE = "signin_create"
    const val SIGNIN_PRIVACY = "signin_privacy"
    const val SIGNIN_TERMS = "signin_terms"
    /** Debug builds only. */
    const val SIGNIN_DEBUG_FAKE_USER = "signin_debug_fake_user"
    const val AUTH_ERROR = "auth_error"
    const val AUTH_INFO = "auth_info"
    const val CREATE_EMAIL = "create_email"
    const val CREATE_PASSWORD = "create_password"
    const val CREATE_PASSWORD_RULE = "create_password_rule"
    const val CREATE_SUBMIT = "create_submit"
    const val CREATE_BACK_TO_SIGNIN = "create_back_to_signin"
    const val VERIFY_EMAIL_ADDRESS = "verify_email_address"
    const val VERIFY_CHECK = "verify_check"
    const val VERIFY_RESEND = "verify_resend"
    const val VERIFY_MESSAGE = "verify_message"
    const val VERIFY_SIGN_OUT = "verify_sign_out"
    const val ACCOUNT_EMAIL = "account_email"
    const val ACCOUNT_SIGN_OUT = "account_sign_out"
    const val ACCOUNT_DELETE = "account_delete"
    const val ACCOUNT_SIGN_OUT_CONFIRM = "account_sign_out_confirm"
    const val ACCOUNT_DELETE_ERASE = "account_delete_erase"
    const val ACCOUNT_DELETE_CONFIRM = "account_delete_confirm"
    const val ACCOUNT_REAUTH_PASSWORD = "account_reauth_password"
    const val ACCOUNT_REAUTH_CONFIRM = "account_reauth_confirm"
    const val ACCOUNT_ERROR = "account_error"
    /** profile-today-polish: the hub's identity header (opens Account) and the Training profile row (opens Edit profile). */
    const val PROFILE_HEADER = "profile_header"
    const val PROFILE_EDIT = "profile_edit"
    /** Settings > Demo mode, debug builds only. */
    const val SETTINGS_FAKE_USER = "settings_fake_user"
    const val SETTINGS_FAKE_USER_VERIFIED = "settings_fake_user_verified"

    // ---- Routine editor: the options button of one exercise card, keyed by its name (names are unique in a day).
    fun routineExerciseOptions(exerciseName: String): String =
        "routine_options_" + exerciseName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    // ---- Number keypad (a custom keypad, if one is ever added; the phone's own keyboard cannot be tagged)
    fun keypad(key: String) = "keypad_$key"

    /** Every fixed tag, for the uniqueness test. Indexed tags are checked by sample in TestTagsTest. */
    fun allConstants(): List<String> = listOf(
        WORKOUT_READINESS_LINE, WORKOUT_FINISH, WORKOUT_ADD,
        FINISH_SHEET_FINISH, FINISH_SHEET_KEEP, FINISH_SHEET_AUTOMATIC, FINISH_SHEET_MANUAL,
        CHECKIN_FRESH, CHECKIN_TIRED, CHECKIN_RUNDOWN,
        TODAY_CHECKIN_FRESH, TODAY_CHECKIN_TIRED, TODAY_CHECKIN_RUNDOWN,
        TODAY_READINESS, TODAY_READINESS_HEADLINE, TODAY_UPNEXT, TODAY_START_UPNEXT, TODAY_START_EMPTY,
        READINESS_HEADLINE, READINESS_DELOAD_CARD, READINESS_PRIMARY,
        NAV_TODAY, NAV_ROUTINE, NAV_HISTORY, NAV_PROFILE,
        PROFILE_SAVE, SETTINGS_SHOW_RIR, SETTINGS_ASK_CHECKIN,
        SIGNIN_GOOGLE, SIGNIN_EMAIL, SIGNIN_PASSWORD, SIGNIN_SUBMIT, SIGNIN_FORGOT, SIGNIN_CREATE, SIGNIN_PRIVACY, SIGNIN_TERMS,
        SIGNIN_DEBUG_FAKE_USER, AUTH_ERROR, AUTH_INFO,
        CREATE_EMAIL, CREATE_PASSWORD, CREATE_PASSWORD_RULE, CREATE_SUBMIT, CREATE_BACK_TO_SIGNIN,
        VERIFY_EMAIL_ADDRESS, VERIFY_CHECK, VERIFY_RESEND, VERIFY_MESSAGE, VERIFY_SIGN_OUT,
        ACCOUNT_EMAIL, ACCOUNT_SIGN_OUT, ACCOUNT_DELETE, ACCOUNT_SIGN_OUT_CONFIRM, ACCOUNT_DELETE_ERASE, ACCOUNT_DELETE_CONFIRM,
        ACCOUNT_REAUTH_PASSWORD, ACCOUNT_REAUTH_CONFIRM, ACCOUNT_ERROR, PROFILE_HEADER, PROFILE_EDIT,
        SETTINGS_FAKE_USER, SETTINGS_FAKE_USER_VERIFIED
    ) +
        listOf("new", "some", "returning", "consistent").map(::profileLevel) +
        listOf("off", "green", "yellow", "red", "deload").map(::demo) +
        listOf("easy", "good", "hard").map { effort(1, it) } +
        listOf(workoutEx(1), workoutExReason(1), workoutExCallout(1), setRow(1, 1), setWeight(1, 1), setReps(1, 1), setRir(1, 1), setDone(1, 1), setPlanned(1, 1))
}
