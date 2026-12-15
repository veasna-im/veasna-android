package im.veasna.lite.ui

import java.util.Locale

/** Plain words and numbers for Relays you run (PROTOCOL §9.7). Pure, tested in RelayWordsTest. */
object RelayWords {
    /** "3 days 4 h", "2 h 5 min", "5 min", "45 s". */
    fun uptime(secs: Long): String {
        val d = secs / 86_400
        val h = (secs % 86_400) / 3600
        val m = (secs % 3600) / 60
        return when {
            d > 0 -> "$d ${if (d == 1L) "day" else "days"} $h h"
            h > 0 -> "$h h $m min"
            m > 0 -> "$m min"
            else -> "$secs s"
        }
    }

    /** The line under a contact's name (PROTOCOL §9.8): "online", "last seen 5 min ago" or
     *  "last seen recently"; empty before the first answer. */
    fun statusLine(state: String?, lastSeenMs: Long, now: Long = System.currentTimeMillis()): String = when {
        state == null -> ""
        state == "online" -> "online"
        (state == "away" || state == "offline") && lastSeenMs > 0 -> "last seen ${ago(lastSeenMs, now)}"
        else -> "last seen recently"
    }

    /** "just now", "5 min ago", "3 h ago", "2 days ago". */
    fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
        val s = ((now - ms) / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "just now"
            s < 3600 -> "${s / 60} min ago"
            s < 86_400 -> "${s / 3600} h ago"
            else -> (s / 86_400).let { "$it ${if (it == 1L) "day" else "days"} ago" }
        }
    }

    /** "1,204". */
    fun count(n: Long): String = String.format(Locale.US, "%,d", n)

    /** "25 %" of a limit, or "" without one. */
    fun percent(n: Long, max: Long): String = if (max <= 0) "" else "${minOf(100L, Math.round(n * 100.0 / max))} %"

    /** The first 8 and last 4 hex digits of a key. */
    fun shortKey(hex: String): String = if (hex.length > 16) "${hex.take(8)}…${hex.takeLast(4)}" else hex

    /** Who an account on the relay is, as far as this phone knows. */
    fun who(me: Boolean, contact: String, atName: String, rootHex: String): String = when {
        me -> "You"
        contact.isNotBlank() -> contact
        atName.isNotBlank() -> "@@$atName"
        else -> "Account ${shortKey(rootHex)}"
    }

    fun refusal(code: String): String = when (code) {
        "rate_limited" -> "Too many at once"
        "full" -> "Mailbox full"
        "no_pass" -> "Sender had no permission"
        "blocked" -> "Account blocked"
        "not_registered" -> "No such mailbox"
        "invalid" -> "Unreadable"
        "duplicate" -> "Sent twice"
        "post_quantum" -> "Missing quantum-safe signature"
        "intro_limit" -> "Too many first messages"
        "intro_pending" -> "First message already waiting"
        else -> code.replace('_', ' ')
    }

    fun action(code: String): String = when (code) {
        "redeem" -> "Linked an admin"
        "clear_mailbox" -> "Cleared a mailbox"
        "drop_mailbox" -> "Removed a mailbox"
        "block_root" -> "Blocked an account"
        "unblock_root" -> "Unblocked an account"
        "block_endpoint" -> "Blocked a device"
        "unblock_endpoint" -> "Unblocked a device"
        "reload" -> "Reloaded"
        "prune" -> "Removed expired mail"
        "invite" -> "Made an admin invite"
        "revoke" -> "Removed an admin"
        else -> code
    }

    /** What an action did, in a sentence. */
    fun done(action: String, changed: Long, bytes: Long): String = when (action) {
        "clear_mailbox" -> if (changed == 0L) "That mailbox was already empty." else
            "Removed ${count(changed)} waiting ${if (changed == 1L) "message" else "messages"} (${sizeOf(bytes.toULong())})."
        "drop_mailbox" -> "The mailbox is gone. The account makes a new one the next time it connects."
        "block_root" -> "The account is blocked, and its mailbox is gone."
        "unblock_root" -> "The account is unblocked."
        "block_endpoint" -> "That device can no longer connect."
        "unblock_endpoint" -> "That device can connect again."
        "reload" -> "The relay read its allow lists and files again."
        "prune" -> if (changed == 0L) "Nothing was out of date." else
            "Removed ${count(changed)} expired ${if (changed == 1L) "item" else "items"} (${sizeOf(bytes.toULong())})."
        "invite" -> "Here is the invite."
        "revoke" -> "That admin can no longer manage the relay."
        else -> "Done."
    }
}
