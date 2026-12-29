package im.veasna.lite.ui

import im.veasna.core.AskedDeviceView

/** The words of the question before the first writing in a group (PROTOCOL §7.2.4), as on the desktop. */
object FirstWritingWords {
    const val YES_ONLY = "Say yes only if it's yours. Your answer counts for all groups that came from it."
    const val KEPT = "What you're sending is kept, and goes out after a yes."
    const val LEFT = "You can write in this group now. Do you still want to send it?"
    const val REMOVED = "You removed it since. It stays removed after a yes too."

    private fun called(d: AskedDeviceView) =
        d.name.ifBlank { if (d.kind.isEmpty()) "a device without a name" else kindOf(d.kind) }

    private fun list(names: List<String>) =
        if (names.size < 2) names.joinToString("") else names.dropLast(1).joinToString(", ") + " and " + names.last()

    /** [changed]: the device changed a group that others brought. [group]: its title, where it isn't clear which is meant. */
    fun title(d: AskedDeviceView, changed: Boolean, group: String? = null): String {
        if (!changed) return if (d.name.isBlank()) "Is this device yours?" else "Is ${d.name} your device?"
        val what = if (group == null) "this group" else "the group $group"
        return if (d.name.isBlank()) "A device changed $what. Is it yours?" else "${d.name} changed $what. Is it your device?"
    }

    /** When it was added, and what came from it or isn't shown yet. */
    fun text(d: AskedDeviceView, changed: Boolean, waits: Boolean, group: String? = null): String {
        val kind = if (d.name.isBlank() && d.kind.isNotEmpty()) kindOf(d.kind) + ". " else ""
        val what = if (group == null) "This group" else "The group $group"
        val rest = when {
            changed -> "Until you answer you see the group as it was before."
            waits -> "$what came from that device. What members changed since is shown after you answer."
            else -> "$what came from that device."
        }
        return "${kind}It was added to your account on ${dayOf(d.addedMs)}. $rest"
    }

    fun disagree(devices: List<AskedDeviceView>) =
        "${list(devices.map(::called))} say different things about this group, for example who is in it. You're asked about each of them."

    fun closed(devices: List<AskedDeviceView>, group: String? = null): String {
        val what = if (group == null) "this group" else "the group $group"
        val not = if (devices.size == 1) "isn't" else "aren't"
        return "You can read $what but not write in it: you said ${list(devices.map(::called))} $not yours. " +
            "That changes when a member or another device of yours brings the group, or when you say yes after all."
    }

    /** What isn't on the screen while it waits. */
    fun keptHere(names: List<String>) = "Kept only while this chat is open: ${names.joinToString(", ")}."

    fun left(names: List<String>) = "Not sent yet: ${names.joinToString(", ")}"

    fun lost(group: String, names: List<String>) =
        "Not sent to $group: ${names.joinToString(", ")}."

    fun mine(d: AskedDeviceView) = if (d.name.isBlank()) "It is mine" else "${d.name} is mine"
}
