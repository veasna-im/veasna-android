package im.veasna.lite.ui

/** What the person changed about who is in a group. Applied to the group as it is when it is saved. */
data class PeopleChanges(val added: Set<String> = emptySet(), val takenOut: Set<String> = emptySet()) {
    /** Who the group has with these changes, when it has [now]. */
    fun applied(now: List<String>): List<String> = now.filter { it !in takenOut } + added.filter { it !in now }

    /** After a tap on [root], when the group has [now]. */
    fun toggled(root: String, now: List<String>): PeopleChanges {
        val was = root in applied(now)
        val member = root in now
        return PeopleChanges(
            added = if (was || member) added - root else added + root,
            takenOut = if (was && member) takenOut + root else takenOut - root,
        )
    }
}
