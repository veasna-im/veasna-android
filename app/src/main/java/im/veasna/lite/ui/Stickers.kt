package im.veasna.lite.ui

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.veasna.core.NewStickerView
import im.veasna.core.StickerView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stickers (veasna-core PROTOCOL §5.6): the built-in packs the app carries (assets/stickers/builtin,
 * filled by scripts/sync-stickers.py), packs added from a Nokor IM server (kept on this phone),
 * recent and favourite stickers, and checked pictures. A sticker travels as a reference only.
 */
object Stickers {
    const val RECENT_MAX = 50
    const val FAV_MAX = 30

    data class PackSticker(val id: String, val sha256: String, val size: Long, val w: Int, val h: Int, val emoji: String, val keywords: List<String>)
    /** A pack: built-in, from a Main Server, or a P2P pack (§5.6.3) with the relays that keep it and
     *  the stickers a relay saw first from someone else. */
    data class Pack(
        val src: String, val id: String, val title: String, val verified: Boolean, val icon: String, val creator: String?,
        val stickers: List<PackSticker>, val relays: List<String> = emptyList(), val copied: List<String> = emptyList(),
    ) {
        val key get() = "$src|$id"
        val p2p get() = src.startsWith("p2p:")
    }
    data class Credit(val credit: String, val licenceUrl: String)

    @Volatile private var builtin: Pair<List<Pack>, List<Credit>>? = null

    private fun loadBuiltin(context: Context): Pair<List<Pack>, List<Credit>> {
        builtin?.let { return it }
        val r = runCatching {
            val root = JSONObject(context.assets.open("stickers/builtin/builtin.json").bufferedReader().use { it.readText() })
            val packs = root.optJSONArray("packs") ?: JSONArray()
            val list = mutableListOf<Pack>()
            val credits = mutableListOf<Credit>()
            for (i in 0 until packs.length()) {
                val p = packs.getJSONObject(i)
                val arr = p.getJSONArray("stickers")
                val stickers = (0 until arr.length()).map { j ->
                    val s = arr.getJSONObject(j)
                    val emoji = s.optJSONArray("emoji")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                    val kw = s.optJSONObject("keywords")
                    val words = listOf("en", "km").flatMap { l -> kw?.optJSONArray(l)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty() }
                    PackSticker(s.getString("id"), s.getString("sha256"), s.getLong("size"), s.getInt("w"), s.getInt("h"), emoji.firstOrNull().orEmpty(), emoji.drop(1) + words)
                }
                val title = p.optJSONObject("title")?.optString("en").orEmpty().ifEmpty { p.getString("id") }
                list += Pack("builtin", p.getString("id"), title, true, p.optString("icon"), null, stickers)
                credits += Credit(p.optString("credit"), p.optString("licence_url"))
            }
            list.toList() to credits.toList()
        }.getOrDefault(emptyList<Pack>() to emptyList())
        builtin = r
        return r
    }

    fun builtinPacks(context: Context) = loadBuiltin(context).first
    fun credits(context: Context) = loadBuiltin(context).second

    fun ref(p: Pack, s: PackSticker) = StickerView(p.src, p.id, s.id, s.sha256, s.size.toULong(), s.w.toUInt(), s.h.toUInt(), s.emoji,
        if (p.p2p) p.relays.take(2) else emptyList())
    fun same(a: StickerView, b: StickerView) = a.src == b.src && a.pack == b.pack && a.id == b.id

    // ---- lists kept on this phone

    val recent = mutableStateListOf<StickerView>()
    val favourites = mutableStateListOf<StickerView>()
    val added = mutableStateListOf<Pack>()
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("stickers", Context.MODE_PRIVATE)

    private fun stickerJson(list: List<StickerView>) = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().put("src", s.src).put("pack", s.pack).put("id", s.id).put("sha256", s.sha256)
                .put("size", s.size.toLong()).put("w", s.w.toInt()).put("h", s.h.toInt()).put("emoji", s.emoji)
                .put("relays", JSONArray(s.relays)))
        }
    }.toString()

    private fun stickersOf(text: String?) = runCatching {
        val a = JSONArray(text ?: "[]")
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            StickerView(o.getString("src"), o.getString("pack"), o.getString("id"), o.getString("sha256"),
                o.getLong("size").toULong(), o.getInt("w").toUInt(), o.getInt("h").toUInt(), o.optString("emoji"), strings(o.optJSONArray("relays")))
        }
    }.getOrDefault(emptyList())

    private fun packJson(list: List<Pack>) = JSONArray().apply {
        list.forEach { p ->
            put(JSONObject().put("src", p.src).put("id", p.id).put("title", p.title).put("verified", p.verified).put("icon", p.icon)
                .put("creator", p.creator ?: "").put("relays", JSONArray(p.relays)).put("copied", JSONArray(p.copied)).put("stickers", JSONArray().apply {
                    p.stickers.forEach { s ->
                        put(JSONObject().put("id", s.id).put("sha256", s.sha256).put("size", s.size).put("w", s.w).put("h", s.h)
                            .put("emoji", s.emoji).put("keywords", JSONArray(s.keywords)))
                    }
                }))
        }
    }.toString()

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(c)
        recent.addAll(stickersOf(p.getString("recent", null)))
        favourites.addAll(stickersOf(p.getString("favourites", null)))
        runCatching {
            val a = JSONArray(p.getString("added", "[]"))
            (0 until a.length()).mapNotNull { i -> a.getJSONObject(i).let { parsePack(it.getString("src"), it) } }
        }.getOrNull()?.let { added.addAll(it) }
    }

    fun noteRecent(c: Context, s: StickerView) {
        load(c)
        val next = (listOf(s) + recent.filterNot { same(it, s) }).take(RECENT_MAX)
        recent.clear(); recent.addAll(next)
        prefs(c).edit().putString("recent", stickerJson(next)).apply()
    }

    fun isFavourite(s: StickerView) = favourites.any { same(it, s) }

    fun toggleFavourite(c: Context, s: StickerView) {
        load(c)
        val next = if (isFavourite(s)) favourites.filterNot { same(it, s) } else (listOf(s) + favourites).take(FAV_MAX)
        favourites.clear(); favourites.addAll(next)
        prefs(c).edit().putString("favourites", stickerJson(next)).apply()
    }

    fun isAdded(src: String, id: String) = added.any { it.src == src && it.id == id }

    fun setAdded(c: Context, p: Pack, on: Boolean) {
        load(c)
        val next = added.filterNot { it.src == p.src && it.id == p.id } + if (on) listOf(p) else emptyList()
        added.clear(); added.addAll(next)
        prefs(c).edit().putString("added", packJson(next)).apply()
    }

    fun parsePack(src: String, o: JSONObject): Pack? {
        val id = o.optString("id").ifEmpty { return null }
        val arr = o.optJSONArray("stickers") ?: JSONArray()
        val stickers = (0 until arr.length()).mapNotNull { i ->
            val s = arr.optJSONObject(i) ?: return@mapNotNull null
            val sid = s.optString("id").ifEmpty { return@mapNotNull null }
            val sha = s.optString("sha256").ifEmpty { return@mapNotNull null }
            val kw = s.optJSONArray("keywords")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            PackSticker(sid, sha, s.optLong("size"), s.optInt("w", 512), s.optInt("h", 512), s.optString("emoji"), kw)
        }
        val p2p = src.startsWith("p2p:")
        return Pack(src, id, o.optString("title").ifEmpty { id }, o.optBoolean("verified"),
            o.optString("icon").ifEmpty { stickers.firstOrNull()?.id.orEmpty() }, o.optString("creator").ifEmpty { null }, stickers,
            if (p2p) strings(o.optJSONArray("relays")) else emptyList(), if (p2p) strings(o.optJSONArray("copied")) else emptyList())
    }

    private fun strings(a: JSONArray?) = a?.let { (0 until it.length()).mapNotNull { i -> it.optString(i).ifEmpty { null } } }.orEmpty()

    /** A pack's description: built-in, one of ours, its public JSON on its server, or a P2P pack
     *  from the relays its stickers name (signature checked by the engine). */
    suspend fun packOf(c: Context, engine: Engine, src: String, pack: String, relays: List<String> = emptyList()): Pack? {
        if (src == "builtin") return builtinPacks(c).firstOrNull { it.id == pack }
        mine.firstOrNull { it.src == src && it.id == pack }?.let { return it }
        if (!src.startsWith("server:") && !src.startsWith("p2p:")) return null
        return runCatching { parsePack(src, JSONObject(engine.messenger.stickerPackVia(src, pack, relays))) }.getOrNull()
    }

    // ---- this person's own P2P packs (§5.6.3), kept by the engine

    val mine = mutableStateListOf<Pack>()

    /** Reads our own packs; the engine also hands them to our relays again so they keep them. */
    suspend fun loadMine(engine: Engine) {
        val list = runCatching { engine.messenger.myStickerPacks() }.getOrDefault(emptyList())
            .mapNotNull { t -> runCatching { JSONObject(t).let { parsePack(it.getString("src"), it) } }.getOrNull() }
        withContext(Dispatchers.Main) { mine.clear(); mine.addAll(list) }
        if (list.isNotEmpty()) runCatching { engine.messenger.renewStickerPacks() }
    }

    /** A pack id from a title: lowercase letters, digits and dashes, plus a short random tail. */
    fun packIdFor(title: String): String {
        val base = java.text.Normalizer.normalize(title.lowercase(), java.text.Normalizer.Form.NFKD)
            .replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "pack" }
        val tail = (1..4).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
        return "$base-$tail"
    }

    fun match(packs: List<Pack>, q: String, limit: Int = 40): List<StickerView> {
        val t = q.trim().lowercase()
        if (t.isEmpty()) return emptyList()
        val out = mutableListOf<StickerView>()
        for (p in packs) for (s in p.stickers) {
            if (s.emoji == t || s.id.contains(t) || s.keywords.any { it.lowercase().startsWith(t) }) {
                out += ref(p, s)
                if (out.size >= limit) return out
            }
        }
        return out
    }

    /** Text that is one emoji (with its modifiers), for sticker suggestions while typing. */
    fun singleEmoji(text: String): String? {
        val t = text.trim()
        if (t.isEmpty() || t.length > 16) return null
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(t)
        it.first()
        if (it.next() != t.length) return null
        val cp = t.codePointAt(0)
        return if (cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || Character.getType(cp) == Character.OTHER_SYMBOL.toInt()) t else null
    }

    private val images = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /**
     * The picture, or null (its emoji shows instead). A built-in sticker is used only when the
     * reference names exactly the file the app carries; any other file comes from the engine, which
     * checks it against the reference first.
     */
    suspend fun bitmap(c: Context, engine: Engine, s: StickerView): Bitmap? {
        images.get(s.sha256)?.let { return it }
        return withContext(Dispatchers.IO) {
            val bytes = if (s.src == "builtin") {
                val e = builtinPacks(c).firstOrNull { it.id == s.pack }?.stickers?.firstOrNull { it.id == s.id }
                if (e == null || e.sha256 != s.sha256 || e.size.toULong() != s.size || e.w.toUInt() != s.w || e.h.toUInt() != s.h) return@withContext null
                runCatching { c.assets.open("stickers/builtin/${s.pack}/${s.id}.webp").use { it.readBytes() } }.getOrNull()
            } else {
                runCatching { java.io.File(engine.messenger.stickerFile(s)).readBytes() }.getOrNull()
            } ?: return@withContext null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { images.put(s.sha256, it) }
        }
    }
}

@Composable
fun StickerImage(engine: Engine, sticker: StickerView, size: Dp, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val bmp by produceState<Bitmap?>(null, sticker.sha256) { value = Stickers.bitmap(c, engine, sticker) }
    Box(modifier.size(size).semantics { contentDescription = "Sticker ${sticker.emoji}" }, contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Fit)
        else Text(sticker.emoji, fontSize = (size.value * 0.6f).sp)
    }
}

/** A sticker message: the 160 dp picture with no bubble; a tap opens its pack. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerMessage(engine: Engine, sticker: StickerView, onOpenPack: () -> Unit, onMenu: () -> Unit) {
    StickerImage(engine, sticker, 160.dp, Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(
        onClickLabel = "Show this sticker's pack", onClick = onOpenPack, onLongClickLabel = "Message options", onLongClick = onMenu,
    ))
}

/** Built-in stickers for a lone emoji in the message box. */
@Composable
fun StickerSuggestions(engine: Engine, text: String, onPick: (StickerView) -> Unit) {
    val c = LocalContext.current
    val e = remember(text) { Stickers.singleEmoji(text) } ?: return
    val list = remember(e) { Stickers.match(Stickers.builtinPacks(c), e, 12).filter { it.emoji == e } }
    if (list.isEmpty()) return
    LazyRow(
        Modifier.fillMaxWidth().semantics { contentDescription = "Stickers for this emoji" },
        contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(list, key = { it.sha256 }) { s ->
            StickerImage(engine, s, 64.dp, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Send sticker ${s.emoji}") { onPick(s) })
        }
    }
}

/** The sticker panel: search, Recent, Favourites and each pack. Long-press keeps a favourite. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StickerPicker(engine: Engine, onPick: (StickerView) -> Unit, onOpenPack: (String, String, List<String>) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContext.current
    remember { Stickers.load(c); true }
    LaunchedEffect(Unit) { Stickers.loadMine(engine) }
    var making by remember { mutableStateOf(false) }
    val packs = Stickers.builtinPacks(c) + Stickers.mine + Stickers.added
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(if (Stickers.recent.isNotEmpty()) "recent" else packs.firstOrNull()?.key ?: "recent") }
    val current = packs.firstOrNull { it.key == tab }
    val shown = when {
        query.isNotBlank() -> Stickers.match(packs, query)
        tab == "recent" -> Stickers.recent.toList()
        tab == "favourites" -> Stickers.favourites.toList()
        current != null -> current.stickers.map { Stickers.ref(current, it) }
        else -> emptyList()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search stickers: a word or an emoji") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (query.isBlank()) {
                LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item { Tab("Recent", tab == "recent", { tab = "recent" }) { Text("🕘", fontSize = 20.sp) } }
                    item { Tab("Favourites", tab == "favourites", { tab = "favourites" }) { Text("⭐", fontSize = 20.sp) } }
                    items(packs, key = { it.key }) { p ->
                        val icon = p.stickers.firstOrNull { it.id == p.icon } ?: p.stickers.firstOrNull()
                        Tab(p.title, tab == p.key, { tab = p.key }) { if (icon != null) StickerImage(engine, Stickers.ref(p, icon), 32.dp) else Text("🗂") }
                    }
                }
                current?.let { p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton({ onOpenPack(p.src, p.id, p.relays) }) { Text("Pack") }
                    }
                }
            }
            if (shown.isEmpty()) Text(
                when {
                    query.isNotBlank() -> "No stickers match. Try another word or emoji."
                    tab == "recent" -> "Stickers you send show here."
                    tab == "favourites" -> "Long-press a sticker to keep it here."
                    else -> "This pack has no stickers."
                },
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp),
            )
            LazyVerticalGrid(GridCells.Adaptive(72.dp), Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(shown.size, key = { "${shown[it].src}|${shown[it].pack}|${shown[it].id}" }) { i ->
                    val s = shown[i]
                    val fav = Stickers.isFavourite(s)
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).combinedClickable(
                            onClickLabel = "Send sticker ${s.emoji}",
                            onLongClickLabel = if (fav) "Remove from favourites" else "Add to favourites",
                            onClick = { Stickers.noteRecent(c, s); onPick(s) },
                            onLongClick = { Stickers.toggleFavourite(c, s) },
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        StickerImage(engine, s, 60.dp)
                        if (fav) Text("★", color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.align(Alignment.TopEnd).padding(2.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ making = true }) { Text("Make a sticker pack") }
            }
        }
    }
    if (making) MakePackSheet(engine, null) { making = false }
}

@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** One pack: its stickers (tap to send) and Add / Remove for a pack from a server. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPackSheet(
    engine: Engine, src: String, pack: String, relays: List<String>, onSend: ((StickerView) -> Unit)?, onDismiss: () -> Unit,
) {
    val c = LocalContext.current
    remember { Stickers.load(c); true }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val info by produceState<Stickers.Pack?>(null, src, pack) { value = Stickers.packOf(c, engine, src, pack, relays); loaded = true }
    val isMine = Stickers.mine.any { it.src == src && it.id == pack }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            val p = info
            if (p == null) {
                Text(if (loaded) "This pack isn't available." else "Loading the pack…", modifier = Modifier.padding(vertical = 24.dp))
                return@Column
            }
            Text(p.title, style = MaterialTheme.typography.titleLarge)
            Text(
                when {
                    p.src == "builtin" -> "Built into the app."
                    p.p2p -> "${p.stickers.size} stickers · " + if (isMine) "your pack, kept by your relays" else "made by a person, kept by their relays"
                    else -> "${p.stickers.size} stickers" + (p.creator?.let { " by @$it" } ?: "") + " · from ${p.src.removePrefix("server:")}" + if (p.verified) ", verified there" else ""
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (p.copied.isNotEmpty()) Text(
                (if (p.copied.size == 1) "1 sticker" else "${p.copied.size} stickers") +
                    " in this pack were first published by someone else (marked ⚠). The pack's maker may have copied them.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp),
            )
            LazyVerticalGrid(GridCells.Adaptive(72.dp), Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(vertical = 8.dp)) {
                items(p.stickers.size) { i ->
                    val s = Stickers.ref(p, p.stickers[i])
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).let {
                            if (onSend != null) it.clickable(onClickLabel = "Send sticker ${s.emoji}") { Stickers.noteRecent(c, s); onSend(s); onDismiss() } else it
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        StickerImage(engine, s, 60.dp)
                        if (s.id in p.copied) Text("⚠", modifier = Modifier.align(Alignment.BottomStart).padding(2.dp)
                            .semantics { contentDescription = "First published by someone else" })
                    }
                }
            }
            if (isMine) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton({ editing = true }) { Text("Edit pack") }
            } else if (p.src != "builtin") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (Stickers.isAdded(p.src, p.id)) OutlinedButton({ Stickers.setAdded(c, p, false) }) { Text("Remove pack") }
                else Button({ Stickers.setAdded(c, p, true) }) { Text("Add pack") }
            }
        }
    }
    val p = info
    if (editing && p != null) MakePackSheet(engine, p) { editing = false; onDismiss() }
}

private class Draft(val id: String, val webp: ByteArray, emoji: String, keywords: String) {
    var emoji by mutableStateOf(emoji)
    var keywords by mutableStateOf(keywords)
    val bitmap: Bitmap? = BitmapFactory.decodeByteArray(webp, 0, webp.size)
}

private const val MAX_PACK = 100
private const val MAX_PICTURE_BYTES = 20 * 1024 * 1024

/**
 * The sticker maker (PROTOCOL §5.6.3): pick pictures, give each an emoji, publish the pack to your
 * relays. With [pack], edits one of your packs (publishing a new version) or takes it down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakePackSheet(engine: Engine, pack: Stickers.Pack?, onDismiss: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(pack?.title.orEmpty()) }
    val drafts = remember { mutableStateListOf<Draft>() }
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(pack?.key) {
        if (pack == null) return@LaunchedEffect
        busy = "Loading your pack…"
        val list = withContext(Dispatchers.IO) {
            pack.stickers.mapNotNull { s ->
                runCatching { java.io.File(engine.messenger.stickerFile(Stickers.ref(pack, s))).readBytes() }.getOrNull()
                    ?.let { Draft(s.id, it, s.emoji, s.keywords.joinToString(", ")) }
            }
        }
        drafts.clear(); drafts.addAll(list)
        busy = ""
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PACK)) { uris: List<Uri> ->
        val room = MAX_PACK - drafts.size
        if (uris.isEmpty() || room <= 0) return@rememberLauncherForActivityResult
        error = ""
        busy = "Making stickers…"
        scope.launch {
            var failed = 0
            var why = ""
            for (u in uris.take(room)) {
                val made = runCatching {
                    val bytes = withContext(Dispatchers.IO) {
                        c.contentResolver.openInputStream(u)?.use { s ->
                            val b = s.readNBytesCompat(MAX_PICTURE_BYTES + 1)
                            if (b.size > MAX_PICTURE_BYTES) throw IllegalStateException("That picture is too big.") else b
                        } ?: throw IllegalStateException("That picture can't be read.")
                    }
                    engine.messenger.makeSticker(bytes)
                }
                made.onSuccess { m ->
                    val used = drafts.map { it.id }.toSet()
                    var n = drafts.size + 1
                    while ("s$n" in used) n++
                    drafts += Draft("s$n", m.webp, "", "")
                }.onFailure { failed++; why = it.message.orEmpty() }
            }
            if (failed > 0) error = "Couldn't use $failed picture${if (failed > 1) "s" else ""}: $why"
            busy = ""
        }
    }
    val ready = title.isNotBlank() && drafts.isNotEmpty() && drafts.all { it.emoji.isNotBlank() } && busy.isEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(if (pack == null) "Make a sticker pack" else "Edit your pack", style = MaterialTheme.typography.titleLarge)
            if (done) {
                Text("Your pack is published. Anyone you send its stickers to can see them and add the pack.", modifier = Modifier.padding(vertical = 16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Button(onDismiss) { Text("Done") } }
                return@Column
            }
            Text(
                "Pick pictures; each becomes a 512 px sticker. Give each one an emoji. Your relays keep the pack while people use it. Only publish pictures you may share.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp),
            )
            OutlinedTextField(title, { title = it.take(64) }, label = { Text("Pack name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(drafts.size, key = { drafts[it].id }) { i ->
                    val d = drafts[i]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val b = d.bitmap
                        if (b != null) Image(b.asImageBitmap(), "Sticker ${i + 1}", Modifier.size(64.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            OutlinedTextField(d.emoji, { d.emoji = it.take(16) }, label = { Text("Emoji") }, singleLine = true,
                                isError = d.emoji.isBlank(), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(d.keywords, { d.keywords = it }, label = { Text("Search words (optional)") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth())
                        }
                        TextButton({ drafts.remove(d) }) { Text("Remove") }
                    }
                }
            }
            Text(busy.ifEmpty { "${drafts.size} of $MAX_PACK stickers" }, style = MaterialTheme.typography.bodySmall)
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OutlinedButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = busy.isEmpty() && drafts.size < MAX_PACK) { Text("Add pictures") }
                if (pack != null) OutlinedButton({
                    busy = "Taking the pack down…"
                    scope.launch {
                        runCatching { engine.messenger.removeStickerPack(pack.id) }
                            .onSuccess { Stickers.loadMine(engine); onDismiss() }
                            .onFailure { error = it.message.orEmpty(); busy = "" }
                    }
                }, enabled = busy.isEmpty()) { Text("Take down") }
                Button({
                    error = ""
                    busy = "Publishing to your relays…"
                    scope.launch {
                        val list = drafts.map { d ->
                            NewStickerView(d.id, d.webp, d.emoji.trim(), d.keywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(8))
                        }
                        runCatching { engine.messenger.publishStickerPack(pack?.id ?: Stickers.packIdFor(title), title.trim(), list.firstOrNull()?.id.orEmpty(), list) }
                            .onSuccess { Stickers.loadMine(engine); done = true }
                            .onFailure { error = it.message.orEmpty() }
                        busy = ""
                    }
                }, enabled = ready) { Text(if (pack == null) "Publish" else "Publish changes") }
            }
        }
    }
}

/** Reads at most [limit] bytes (InputStream.readNBytes needs API 33). */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
