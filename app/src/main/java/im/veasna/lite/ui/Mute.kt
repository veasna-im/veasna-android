package im.veasna.lite.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Muting a chat's notifications (PROTOCOL §7.1.2): the choices, the words, and the bell in the
// chat's top bar.

/** "Until I turn it back on": 9999-01-01, the same moment every Veasna and Nokor IM app uses. */
const val MUTE_FOREVER_MS = 253_370_764_800_000L

/** The choices; a null length means until the person turns it back on. */
val MUTE_CHOICES: List<Pair<String, Long?>> = listOf(
    "For 1 hour" to 3_600_000L,
    "For 8 hours" to 8 * 3_600_000L,
    "For 2 days" to 2 * 86_400_000L,
    "Until I turn it back on" to null,
)

fun muteUntil(lengthMs: Long?, now: Long = System.currentTimeMillis()): Long =
    lengthMs?.let { now + it } ?: MUTE_FOREVER_MS

fun isMuted(untilMs: Long, now: Long = System.currentTimeMillis()): Boolean = untilMs > now

/** "Muted until 17:30", "Muted until 23 Dec, 09:00", or "Muted" for good; null when not muted. */
fun mutedLabel(untilMs: Long, now: Long = System.currentTimeMillis()): String? {
    if (!isMuted(untilMs, now)) return null
    if (untilMs >= MUTE_FOREVER_MS - 86_400_000L) return "Muted"
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(untilMs).atZone(zone)
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(at)
    return if (at.toLocalDate() == LocalDate.now(zone)) "Muted until $time"
    else "Muted until ${DateTimeFormatter.ofPattern("d MMM").format(at)}, $time"
}

/** The bell in a chat's top bar: a menu of mute choices, or Unmute with until when. */
@Composable
fun MuteAction(untilMs: Long, onMute: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = mutedLabel(untilMs)
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                if (label != null) Icons.Filled.NotificationsOff else Icons.Filled.Notifications,
                contentDescription = label ?: "Mute notifications",
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (label != null) {
                DropdownMenuItem(
                    text = { Text("Unmute") },
                    leadingIcon = { Icon(Icons.Filled.Notifications, contentDescription = null) },
                    onClick = { open = false; onMute(null) },
                )
                DropdownMenuItem(text = { Text(label) }, onClick = {}, enabled = false)
            } else {
                MUTE_CHOICES.forEach { (text, length) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        leadingIcon = { Icon(Icons.Filled.NotificationsOff, contentDescription = null) },
                        onClick = { open = false; onMute(muteUntil(length)) },
                    )
                }
            }
        }
    }
}
