package im.veasna.lite.ui

/**
 * The admin tools a group shows this account (PROTOCOL §4.8.7, §4.8.7.1, §4.8.10). Older apps
 * can't follow a demote or a takeover, so those wait until every member's app supports them
 * (`v2`). Kept free of the engine's types so it can be tested on its own.
 */
class AdminTools(
    live: Boolean,
    private val iAdmin: Boolean,
    iDisplaced: Boolean,
    private val allSupport: Boolean,
    private val v2: Boolean,
    private val adminCount: Int,
    canTakeOver: Boolean,
) {
    /** An admin, or an admin someone took over from: may change the group. */
    val inCharge = live && (iAdmin || iDisplaced)
    /** The group has no admin yet and every app supports admins: anyone may become its admin. */
    val claim = live && adminCount == 0 && allSupport
    /** You are one of several admins and may give it up. */
    val stepDown = live && iAdmin && adminCount > 1 && v2
    /** Every admin has been silent for 30 days: you may take over. */
    val takeOver = live && canTakeOver && v2
    /** Someone took over while you were away: you may take it back. */
    val takeBack = live && iDisplaced && v2

    /** What a member's row offers: "make", "remove" or nothing. */
    fun member(me: Boolean, admin: Boolean): String? = when {
        !inCharge || me -> null
        !admin -> if (allSupport || adminCount == 1) "make" else null
        v2 && adminCount > 1 -> "remove"
        else -> null
    }

    /** A member may be taken out of the group: never someone a takeover put aside, an admin only with v2. */
    fun canTakeOut(admin: Boolean, displaced: Boolean): Boolean =
        !displaced && (!admin || (v2 && adminCount > 1))
}
