package im.veasna.lite.ui

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.core.content.edit
import im.veasna.core.MessageView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** 0:04, 1:05. */
fun clock(ms: Long): String {
    val s = max(0L, ms / 1000)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** Bars to draw: 24 for short notes up to 40 for long ones (phones are narrower than desktops). */
private fun barCount(durationMs: Long): Int = (24 + (durationMs / 1000.0 - 2) * 1.2).roundToInt().coerceIn(24, 40)

private fun bars(wave: ByteArray, n: Int): List<Int> {
    if (wave.isEmpty()) return List(n) { 0 }
    return List(n) { i ->
        val a = i * wave.size / n
        val b = max(a + 1, (i + 1) * wave.size / n)
        (a until b).maxOf { wave[it].toInt() and 31 }
    }
}

/**
 * One recording at a time, AAC in MP4 into a private temp file that is read and deleted at the
 * end. Loudness is sampled every 50 ms for the waveform.
 */
class VoiceRecording(context: Context) {
    private val file = File.createTempFile("voice", ".m4a", context.cacheDir)
    private val rec: MediaRecorder =
        (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(32_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
    val startedAt = SystemClock.elapsedRealtime()
    val levels = ArrayList<Float>()

    /** The latest loudness, 0..1. */
    fun sample(): Float {
        val v = runCatching { rec.maxAmplitude }.getOrDefault(0) / 32767f
        levels.add(v)
        return v
    }

    /** Stops; returns the recording and its length, or null when cancelled or it failed. */
    fun finish(keep: Boolean): Pair<ByteArray, Long>? {
        val ms = SystemClock.elapsedRealtime() - startedAt
        val ok = runCatching { rec.stop() }.isSuccess
        rec.release()
        val bytes = if (keep && ok) runCatching { file.readBytes() }.getOrNull() else null
        file.delete()
        return bytes?.let { it to ms }
    }
}

/** The recording bar that replaces the message box. */
@Composable
fun RecordBar(
    onSend: (ByteArray, Long, List<Float>) -> Unit,
    onCancel: () -> Unit,
    onFailed: (String) -> Unit,
) {
    val context = LocalContext.current
    val t = LocalTokens.current
    var rec by remember { mutableStateOf<VoiceRecording?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    // Newest last: the strip scrolls in from the right, one bar every 100 ms.
    val strip = remember { mutableStateListOf<Float>() }
    DisposableEffect(Unit) {
        rec = runCatching { VoiceRecording(context) }.getOrElse {
            onFailed("The microphone can't be used right now. Try again in a moment.")
            null
        }
        onDispose { rec?.finish(false); rec = null }
    }
    LaunchedEffect(rec) {
        val r = rec ?: return@LaunchedEffect
        var ticks = 0
        while (true) {
            level = r.sample()
            if (ticks++ % 2 == 0) {
                strip.add(stripHeight(level))
                while (strip.size > STRIP_BARS) strip.removeAt(0)
            }
            elapsed = SystemClock.elapsedRealtime() - r.startedAt
            if (elapsed >= 60 * 60 * 1000L) break
            delay(50)
        }
    }
    fun done(send: Boolean) {
        val r = rec ?: return
        rec = null
        val levels = r.levels.toList()
        val got = r.finish(send)
        when {
            !send -> onCancel()
            got == null -> onFailed("Nothing was recorded. Check the microphone and try again.")
            got.second < 1000 -> onFailed("Hold on a little longer: a voice message needs at least 1 second.")
            else -> onSend(got.first, got.second, levels)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(8.dp).semantics { contentDescription = "Recording a voice message" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val pulse by rememberInfiniteTransition(label = "recording").animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
            label = "dot",
        )
        Box(Modifier.size(12.dp).alpha(pulse).background(t.danger, CircleShape))
        Text(
            clock(elapsed),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite; stateDescription = "Recording" },
        )
        val barColor = MaterialTheme.colorScheme.primary
        Canvas(Modifier.weight(1f).height(28.dp).semantics { contentDescription = "Microphone level" }) {
            val w = 3.dp.toPx()
            val gap = 2.dp.toPx()
            var x = size.width - w
            for (i in strip.indices.reversed()) {
                if (x < 0f) break
                val h = max(w, strip[i] * size.height)
                drawRoundRect(barColor, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
                x -= w + gap
            }
        }
        TextButton(onClick = { done(false) }) { Text("Cancel", color = t.danger) }
        Button(onClick = { done(true) }, enabled = rec != null) { Text("Send") }
    }
}

private const val STRIP_BARS = 48

/** A loudness reading (0..1, speech is quiet on this scale) as a bar height 0..1. */
internal fun stripHeight(level: Float): Float = if (level <= 0f) 0f else kotlin.math.sqrt(level * 2f).coerceIn(0f, 1f)

/** Plays one voice message at a time in the whole app. */
private object Playing {
    var player: MediaPlayer? = null
    var stop: (() -> Unit)? = null
}

private class Bytes(val b: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= b.size) return -1
        val n = minOf(size.toLong(), b.size - position).toInt()
        System.arraycopy(b, position.toInt(), buffer, offset, n)
        return n
    }
    override fun getSize(): Long = b.size.toLong()
    override fun close() {}
}

private val SPEEDS = listOf(1f, 1.5f, 2f)

/** A voice message: play / pause, a waveform that fills as it plays (tap to move), time, speed. */
@Composable
fun VoiceBody(engine: Engine, rootHex: String, m: MessageView, onPlayed: () -> Unit) {
    val v = m.voice ?: return
    val t = LocalTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("voice", Context.MODE_PRIVATE) }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("speed", 1f)) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var on by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var problem by remember { mutableStateOf<String?>(null) }
    val total = v.durationMs.toLong()
    val available = m.file?.available == true
    val n = remember(total) { barCount(total) }
    val shown = remember(v.waveform, n) { bars(v.waveform, n) }

    fun stopHere() {
        player?.pause()
        on = false
    }
    DisposableEffect(m.id) {
        onDispose {
            if (Playing.player == player) { Playing.player = null; Playing.stop = null }
            player?.release()
            player = null
        }
    }
    LaunchedEffect(on) {
        while (on) {
            pos = player?.currentPosition?.toLong() ?: 0L
            delay(100)
        }
    }
    suspend fun ensure(): MediaPlayer? {
        player?.let { return it }
        val bytes = runCatching { engine.messenger.fileBytes(m.id) }.getOrNull() ?: run {
            problem = "This voice message hasn't arrived yet."
            return null
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(Bytes(bytes))
                    prepare()
                    setOnCompletionListener { on = false; pos = 0L }
                }
            }.getOrNull()
        }.also {
            if (it == null) problem = "This phone can't play this recording's format."
            player = it
        }
    }
    fun toggle() {
        scope.launch {
            problem = null
            val p = ensure() ?: return@launch
            if (p.isPlaying) { stopHere(); return@launch }
            if (Playing.player != p) Playing.stop?.invoke()
            Playing.player = p
            Playing.stop = { stopHere() }
            runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) }
            p.start()
            on = true
            if (!m.outgoing && !m.listened) {
                runCatching { engine.messenger.markPlayed(rootHex, m.id) }
                onPlayed()
            }
        }
    }
    fun seek(fraction: Float) {
        scope.launch {
            val p = ensure() ?: return@launch
            val to = (fraction.coerceIn(0f, 1f) * p.duration).toInt()
            p.seekTo(to)
            pos = to.toLong()
        }
    }
    val length = if (player != null) player!!.duration.toLong().coerceAtLeast(1) else total
    val fraction = (pos.toFloat() / max(1L, length)).coerceIn(0f, 1f)

    Column(Modifier.widthIn(min = 240.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(onClick = { toggle() }, enabled = available, modifier = Modifier.size(44.dp)) {
                Icon(
                    if (on) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (on) "Pause voice message" else "Play voice message",
                )
            }
            Spacer(Modifier.width(8.dp))
            val played = MaterialTheme.colorScheme.primary
            val rest = t.text2.copy(alpha = 0.45f)
            Canvas(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .pointerInput(available) { if (available) detectTapGestures { seek(it.x / size.width) } }
                    .pointerInput(available) {
                        if (available) detectHorizontalDragGestures { c, _ -> seek(c.position.x / size.width) }
                    }
                    .semantics {
                        contentDescription = "Position in the voice message"
                        stateDescription = "${clock(pos)} of ${clock(length)}"
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                        if (available) setProgress { seek(it); true }
                    },
            ) {
                val gap = 2.dp.toPx()
                val w = (size.width - gap * (n - 1)) / n
                shown.forEachIndexed { i, v ->
                    val h = max(size.height * 0.12f, size.height * v / 31f)
                    drawRoundRect(
                        if ((i + 0.5f) / n <= fraction) played else rest,
                        topLeft = Offset(i * (w + gap), (size.height - h) / 2),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(w / 2),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(clock(if (on || pos > 0) pos else total), style = MaterialTheme.typography.bodySmall, color = t.text2)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
                    prefs.edit { putFloat("speed", speed) }
                    player?.let { p -> if (p.isPlaying) runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) } }
                },
                modifier = Modifier.semantics { contentDescription = "Playback speed ${speedText(speed)}. Change speed" },
            ) { Text(speedText(speed)) }
            if (!m.listened) {
                Box(
                    Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                        .semantics { contentDescription = "Not played yet" },
                )
            }
            if (!available) Text("  Arriving…", style = MaterialTheme.typography.bodySmall, color = t.text2)
        }
        problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = t.danger) }
    }
}

private fun speedText(s: Float) = if (s == 1f) "1×" else if (s == 2f) "2×" else "1.5×"
