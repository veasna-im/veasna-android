package im.veasna.lite

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import im.veasna.lite.ui.SectionTitle
import im.veasna.lite.data.Drops
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import im.veasna.lite.ui.AddContactScreen
import im.veasna.lite.ui.RemovedScreen
import im.veasna.lite.ui.BackupScreen
import im.veasna.lite.ui.Bar
import im.veasna.lite.ui.BlockedScreen
import im.veasna.lite.ui.ChatScreen
import im.veasna.lite.ui.ChatsScreen
import im.veasna.lite.ui.CreateScreen
import im.veasna.lite.ui.DevicesScreen
import im.veasna.lite.ui.RelayScreen
import im.veasna.lite.ui.RelaysScreen
import im.veasna.lite.ui.AddLinkScreen
import im.veasna.lite.ui.QuickDropScreen
import im.veasna.lite.ui.NearbyScreen
import im.veasna.lite.ui.NearbyChatScreen
import im.veasna.lite.ui.ErrorText
import im.veasna.lite.ui.FirstWritingCard
import im.veasna.lite.ui.GroupScreen
import im.veasna.lite.ui.chatList
import im.veasna.lite.ui.LinkThisPhoneScreen
import im.veasna.lite.ui.NetworkScreen
import im.veasna.lite.ui.PersonScreen
import im.veasna.lite.ui.RestoreScreen
import im.veasna.lite.ui.SettingsScreen
import im.veasna.lite.ui.VeasnaTheme
import im.veasna.lite.ui.WelcomeScreen
import im.veasna.lite.ui.attempt
import im.veasna.lite.ui.load
import im.veasna.lite.ui.rememberFirstWriting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    /** What another app or a notification asked for: a chat, a contact link or a shared file. */
    private val pending = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pending.value = intent
        val engine = (application as VeasnaApp).engine
        setContent {
            VeasnaTheme {
                Surface(color = MaterialTheme.colorScheme.background) { App(engine, pending) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pending.value = intent
    }

    companion object {
        const val OPEN_CHAT = "im.veasna.lite.OPEN_CHAT"
        const val OPEN_DROP = "im.veasna.lite.OPEN_DROP"
        const val CONTACT = "contact"
    }
}

@Composable
private fun App(engine: Engine, pending: androidx.compose.runtime.MutableState<Intent?>) {
    var error by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    val status by engine.status.collectAsStateCompat()
    LaunchedEffect(Unit) {
        try {
            engine.openIfPossible()
        } catch (e: Exception) {
            error = e.plain
            engine.refreshStatus()
        }
        ready = true
    }
    val s = status
    when {
        s == null || !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        s.removed -> RemovedScreen(engine)
        error != null && s.account && !s.open -> Column(Modifier.padding(dp())) {
            Text("Veasna Lite can't open your account.", style = MaterialTheme.typography.titleLarge)
            ErrorText(error)
        }
        else -> Nav(engine, s.open, pending)
    }
}

private fun dp() = androidx.compose.ui.unit.Dp(24f)

@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateCompat() = collectAsStateWithLifecycle()

@Composable
private fun Nav(engine: Engine, open: Boolean, pending: androidx.compose.runtime.MutableState<Intent?>) {
    val nav = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    var words by remember { mutableStateOf<List<String>>(emptyList()) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(open) {
        if (open) {
            if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
            ConnectionService.start(context)
        }
    }
    // Follow what another app or a notification asked for, once the account is open.
    val intent = pending.value
    LaunchedEffect(intent, open) {
        if (intent == null || !open) return@LaunchedEffect
        pending.value = null
        when {
            intent.action == MainActivity.OPEN_CHAT -> intent.getStringExtra(MainActivity.CONTACT)?.let { nav.navigate("chat/$it") }
            intent.action == MainActivity.OPEN_DROP -> nav.navigate("drop")
            intent.action == Intent.ACTION_VIEW && intent.data?.scheme == "veasna" -> {
                val link = intent.data.toString()
                when {
                    link.startsWith("veasna://link/") -> nav.navigate("devices")
                    else -> nav.navigate("addlink?link=" + Uri.encode(link))
                }
            }
            intent.action == Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                shared.value = Shared(listOfNotNull(uri), text)
                nav.navigate("share")
            }
            intent.action == Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                shared.value = Shared(uris, null)
                nav.navigate("share")
            }
        }
    }
    // Chosen once: opening the account later must not reset the screens.
    val start = remember { if (open) "chats" else "welcome" }
    NavHost(nav, startDestination = start) {
        composable("welcome") {
            WelcomeScreen(
                onCreate = { nav.navigate("create") },
                onRestore = { nav.navigate("restore") },
                onLink = { nav.navigate("link-phone") },
            )
        }
        composable("create") {
            CreateScreen(engine, onBack = { nav.popBackStack() }) { w ->
                words = w
                nav.navigate("backup-new") { popUpTo("welcome") { inclusive = true } }
            }
        }
        composable("backup-new") {
            BackupScreen(engine, words, onBack = null) {
                words = emptyList()
                nav.navigate("chats") { popUpTo(0) }
            }
        }
        composable("restore") {
            RestoreScreen(engine, onBack = { nav.popBackStack() }) { nav.navigate("chats") { popUpTo(0) } }
        }
        composable("link-phone") {
            LinkThisPhoneScreen(engine, onBack = { nav.popBackStack() }) { nav.navigate("chats") { popUpTo(0) } }
        }
        composable("chats") {
            ChatsScreen(
                engine,
                onOpen = { hex, at -> nav.navigate(if (at == null) "chat/$hex" else "chat/$hex?at=$at") },
                onAdd = { nav.navigate("add") },
                onAddLink = { nav.navigate("addlink") },
                onNewGroup = { nav.navigate("group-new") },
                onSettings = { nav.navigate("settings") },
                onBackup = { nav.navigate("backup") },
                onDrop = { nav.navigate("drop") },
                onNearby = { nav.navigate("nearby") },
                onDevices = { remove -> nav.navigate("devices" + if (remove == null) "" else "?remove=$remove") },
            )
        }
        composable("drop") { QuickDropScreen(engine, onBack = { nav.popBackStack() }) }
        composable("nearby") { NearbyScreen(engine, onBack = { nav.popBackStack() }, onChat = { nav.navigate("nearby/$it") }) }
        composable("nearby/{key}") { e ->
            NearbyChatScreen(engine, e.arguments?.getString("key").orEmpty(), onBack = { nav.popBackStack() })
        }
        // `at`: the message to open it at; 0 is none.
        composable("chat/{hex}?at={at}", arguments = listOf(navArgument("at") { type = NavType.LongType; defaultValue = 0L })) { e ->
            val hex = e.arguments?.getString("hex") ?: ""
            ChatScreen(engine, hex, onBack = { nav.popBackStack() }, onPerson = { group ->
                nav.navigate(if (group) "group/$hex" else "person/$hex")
            }, onMember = { member -> nav.navigate("person/$member") }, at = e.arguments?.getLong("at")?.takeIf { it > 0 },
                onDevices = { remove -> nav.navigate("devices" + if (remove == null) "" else "?remove=$remove") })
        }
        composable("group-new") {
            GroupScreen(engine, null, onBack = { nav.popBackStack() }) { uid ->
                nav.navigate("chat/$uid") { popUpTo("chats") }
            }
        }
        composable("group/{hex}") { e ->
            GroupScreen(
                engine, e.arguments?.getString("hex"), onBack = { nav.popBackStack() },
                onDevices = { remove -> nav.navigate("devices" + if (remove == null) "" else "?remove=$remove") },
                onGone = { nav.popBackStack("chats", inclusive = false) },
            ) { uid ->
                nav.navigate("chat/$uid") { popUpTo("chats") }
            }
        }
        composable("person/{hex}") { e ->
            PersonScreen(engine, e.arguments?.getString("hex") ?: "", onBack = { nav.popBackStack() }) {
                nav.navigate("chats") { popUpTo("chats") { inclusive = true } }
            }
        }
        composable(
            "add?link={link}",
            arguments = listOf(androidx.navigation.navArgument("link") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }),
        ) { e ->
            AddContactScreen(engine, e.arguments?.getString("link"), onBack = { nav.popBackStack() }) { hex ->
                nav.navigate("chat/$hex") { popUpTo("chats") }
            }
        }
        composable("settings") {
            SettingsScreen(
                engine,
                onBack = { nav.popBackStack() },
                onBackup = { nav.navigate("backup") },
                onDevices = { nav.navigate("devices") },
                onBlocked = { nav.navigate("blocked") },
                onNetwork = { nav.navigate("network") },
                onRelays = { nav.navigate("relays") },
            )
        }
        composable("relays") {
            RelaysScreen(engine, onBack = { nav.popBackStack() }) { url -> nav.navigate("relay?url=" + Uri.encode(url)) }
        }
        composable(
            "addlink?link={link}",
            arguments = listOf(androidx.navigation.navArgument("link") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }),
        ) { e ->
            AddLinkScreen(
                engine,
                e.arguments?.getString("link"),
                onBack = { nav.popBackStack() },
                onContactAdded = { hex -> nav.navigate("chat/$hex") { popUpTo("chats") } },
                onOpenRelay = { url -> nav.navigate("relay?url=" + Uri.encode(url)) { popUpTo("chats") } },
                onDevices = { nav.navigate("devices") },
                onAddContact = { nav.navigate("add") },
            )
        }
        composable(
            "relay?url={url}",
            arguments = listOf(androidx.navigation.navArgument("url") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }),
        ) { e ->
            RelayScreen(engine, e.arguments?.getString("url").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("backup") {
            val w by load(Unit) { engine.messenger.accountWords() }
            val list = w?.getOrNull()
            if (list != null) BackupScreen(engine, list, onBack = { nav.popBackStack() }) { nav.popBackStack() }
        }
        composable(
            "devices?remove={remove}",
            arguments = listOf(androidx.navigation.navArgument("remove") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }),
        ) { e ->
            DevicesScreen(engine, e.arguments?.getString("remove"), onBack = { nav.popBackStack() })
        }
        composable("blocked") { BlockedScreen(engine, onBack = { nav.popBackStack() }) }
        composable("network") { NetworkScreen(engine, onBack = { nav.popBackStack() }) }
        composable("share") { ShareScreen(engine, nav) }
    }
}

private data class Shared(val uris: List<Uri>, val text: String?)

private val shared = mutableStateOf<Shared?>(null)

/**
 * Files or text shared from another app: pick the chat they go to, or (files only) one of your own
 * devices nearby, which gets them with Quick Drop.
 */
@Composable
private fun ShareScreen(engine: Engine, nav: NavHostController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    // A group may have a question about a device first (PROTOCOL §7.2.4).
    val first = rememberFirstWriting(engine)
    var about by remember { mutableStateOf("") }
    val contacts by load(Unit) {
        val (all, groups) = chatList(engine)
        all.filter { it.state == "approved" && groups[it.rootHex]?.left != true }
    }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            again++
        }
    }
    val what = shared.value
    val files = what?.uris.orEmpty()
    val devices by load(again) { if (files.isEmpty()) emptyList() else engine.messenger.dropNearby() }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Scaffold(topBar = { Bar("Send to", onBack = { nav.popBackStack() }) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
            ErrorText(error)
            FirstWritingCard(first, scope, group = about) { remove -> nav.navigate("devices" + if (remove == null) "" else "?remove=$remove") }
            if (busy) Text("Getting the files ready…", modifier = Modifier.padding(horizontal = 16.dp))
            val mine = devices?.getOrNull().orEmpty()
            if (mine.isNotEmpty()) {
                SectionTitle("Your devices nearby")
                mine.forEach { d ->
                    val label = d.deviceName.ifBlank { "Your other device" }
                    ListItem(
                        headlineContent = { Text(label) },
                        supportingContent = { Text("Quick Drop") },
                        modifier = Modifier.clickable(enabled = !busy) {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    val paths = withContext(Dispatchers.IO) { Drops.stageFiles(context, files) }
                                    val id = engine.messenger.dropSend(d.deviceHex, paths)
                                    paths.firstOrNull()?.let { java.io.File(it).parentFile }?.let { engine.dropStaged[id] = it }
                                    shared.value = null
                                    nav.navigate("drop") { popUpTo("chats") }
                                } catch (e: Exception) {
                                    error = e.plain
                                }
                                busy = false
                            }
                        },
                    )
                }
                SectionTitle("Chats")
            }
            contacts?.getOrNull().orEmpty().forEach { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    modifier = Modifier.clickable {
                        about = c.name
                        scope.launch {
                            attempt({ error = it }) {
                                first.before(c.rootHex, "share") {
                                    attempt({ error = it }) {
                                        for (uri in files) {
                                            withContext(Dispatchers.IO) { im.veasna.lite.ui.sendUriStreamed(engine, context, c.rootHex, uri) }
                                        }
                                        if (files.isEmpty() && !what?.text.isNullOrBlank()) {
                                            engine.messenger.sendText(c.rootHex, what?.text.orEmpty(), null)
                                        }
                                        shared.value = null
                                        nav.navigate("chat/${c.rootHex}") { popUpTo("chats") }
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
