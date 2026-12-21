package im.veasna.lite.ui

/**
 * The admin tools a group shows this account (PROTOCOL §4.8.7, §4.8.7.1, §4.8.10). Only the owner
 * removes admins and hands the group on; admins change the name and people, make admins and step
 * down. Older apps can't follow the owner rules, so those wait until every member's app supports
 * them (`v2`). Kept free of the engine's types so it can be tested on its own.
 */
class AdminTools(
    live: Boolean,
    iAdmin: Boolean,
    iOwner: Boolean,
    private val allSupport: Boolean,
    private val v2: Boolean,
    private val adminCount: Int,
    canClaimBack: Boolean,
    /** The members made this account owner less than 6 months ago: it can't hand the group on yet. */
    private val handOnLocked: Boolean,
    /** The owner the members replaced, while they may claim it back; "" when none. */
    private val prevOwner: String,
) {
    private val owner = live && iOwner

    /** An admin: may change the group. */
    val inCharge = live && iAdmin
    /** The group has no admin yet and every app supports admins: anyone may become its admin. */
    val claim = live && adminCount == 0 && allSupport
    /** You are an admin but not the owner, and may give it up. */
    val stepDown = inCharge && !iOwner && v2
    /** The members replaced you while you were away: you may claim the group back. */
    val claimBack = live && canClaimBack && v2

    /** What a member's row offers: "make", "remove" or nothing. */
    fun member(me: Boolean, admin: Boolean, isOwner: Boolean, root: String): String? = when {
        !inCharge || me -> null
        !admin -> if (allSupport || adminCount == 1) "make" else null
        owner && v2 && !isOwner && root != prevOwner -> "remove"
        else -> null
    }

    /** The owner may hand the group to this member, who becomes an admin too. */
    fun makeOwner(me: Boolean): Boolean = owner && v2 && !me && !handOnLocked

    /** A member may be taken out: never the owner or a replaced owner; an admin only by the owner. */
    fun canTakeOut(admin: Boolean, isOwner: Boolean, root: String): Boolean =
        !isOwner && root != prevOwner && (!admin || (owner && v2))
}
