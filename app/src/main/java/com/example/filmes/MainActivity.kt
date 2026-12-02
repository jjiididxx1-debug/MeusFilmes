package com.example.filmes

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

// tab: 0 = Filme, 1 = Episódio (pertence a show + season)
data class Item(val uri: String, val title: String, val tab: Int, val cover: String = "", val bio: String = "", val sub: String = "", val show: String = "", val season: String = "")
data class Show(val name: String, val cover: String = "", val bio: String = "", val seasons: List<String> = emptyList())
data class Rel(val v: String, val entrou: List<String>, val saiu: List<String>)
data class Yt(val id: String, val title: String, val thumb: String, val privacy: String)

// Para cada atualização nova, adicione uma entrada NO TOPO desta lista
val releases = listOf(
    Rel("Versão 6", listOf("Player do YouTube dentro do app (vídeos públicos e não listados)"), listOf()),
    Rel("Versão 5", listOf("Aba YouTube: entre com sua conta Google e veja seus vídeos, inclusive os privados"), listOf()),
    Rel("Versão 4", listOf("Transmissão para a TV pelo próprio app (Chromecast)", "Miniatura com uma cena do episódio"), listOf("Capa dos episódios", "Botão de espelhar a tela")),
    Rel("Versão 3", listOf("Séries com temporadas em pastas", "Transmitir para a TV (espelhar a tela)", "Aba Novidades"), listOf("Aba Secretas (senha e digital)")),
    Rel("Versão 2", listOf("Capas e descrição", "Legenda .srt", "Player em tela cheia com ±10 s", "Ícone do app"), listOf()),
    Rel("Versão 1", listOf("Filmes e séries do cartão SD e da memória interna", "Aba Secretas com senha e digital", "Player que lembra onde você parou"), listOf())
)

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("lib", 0)
    fun load(): List<Item> {
        val a = JSONArray(p.getString("items", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Item(o.getString("u"), o.getString("t"), o.getInt("k"), o.optString("c"), o.optString("b"), o.optString("s"), o.optString("w"), o.optString("n"))
        }
    }
    fun save(l: List<Item>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("u", it.uri).put("t", it.title).put("k", it.tab).put("c", it.cover).put("b", it.bio).put("s", it.sub).put("w", it.show).put("n", it.season)) }
        p.edit().putString("items", a.toString()).apply()
    }
    fun loadShows(): List<Show> {
        val a = JSONArray(p.getString("shows", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val s = o.getJSONArray("s")
            Show(o.getString("n"), o.optString("c"), o.optString("b"), (0 until s.length()).map { i -> s.getString(i) })
        }
    }
    fun saveShows(l: List<Show>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("n", it.name).put("c", it.cover).put("b", it.bio).put("s", JSONArray(it.seasons))) }
        p.edit().putString("shows", a.toString()).apply()
    }
    fun pos(u: String): Long = p.getLong("p_$u", 0L)
    fun setPos(u: String, v: Long) = p.edit().putLong("p_$u", v).apply()
}

fun keep(c: Context, u: Uri) {
    runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

fun nameOf(c: Context, u: Uri): String =
    (c.contentResolver.query(u, null, null, null, null)?.use {
        if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
    } ?: u.lastPathSegment ?: "Vídeo").substringBeforeLast('.')

class MainActivity : FragmentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val store = Store(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { App(store, this) }
            }
        }
    }
}

@Composable
fun App(store: Store, act: FragmentActivity) {
    val ctx = LocalContext.current
    var lib by remember { mutableStateOf(store.load()) }
    var shows by remember { mutableStateOf(store.loadShows()) }
    var tab by remember { mutableIntStateOf(0) }
    var showSel by remember { mutableStateOf<String?>(null) }
    var seasonSel by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Item?>(null) }
    var playing by remember { mutableStateOf<Item?>(null) }
    var dialog by remember { mutableStateOf("") }
    var delShow by remember { mutableStateOf<Show?>(null) }
    var onCover by remember { mutableStateOf<(String) -> Unit>({}) }
    var yt by remember { mutableStateOf<List<Yt>>(emptyList()) }
    var ytMsg by remember { mutableStateOf("Toque em Entrar com Google para ver seus vídeos.") }
    var ytPlaying by remember { mutableStateOf<Yt?>(null) }
    val scope = rememberCoroutineScope()

    fun ytFetch(token: String) {
        scope.launch {
            ytMsg = "Carregando…"
            val r = withContext(Dispatchers.IO) { runCatching { fetchVideos(token) } }
            r.onSuccess { yt = it; ytMsg = if (it.isEmpty()) "Nenhum vídeo encontrado." else "" }
            r.onFailure { ytMsg = "Erro: ${it.message}" }
        }
    }
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val t = runCatching { Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(r.data).accessToken }.getOrNull()
        if (t != null) ytFetch(t) else ytMsg = "Login cancelado."
    }
    fun ytAuth() {
        ytMsg = "Conectando…"
        val req = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/youtube.readonly"))).build()
        Identity.getAuthorizationClient(ctx).authorize(req)
            .addOnSuccessListener { res ->
                val pi = res.pendingIntent
                if (res.hasResolution() && pi != null) authLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                else res.accessToken?.let { ytFetch(it) }
            }
            .addOnFailureListener { ytMsg = "Falha no login: ${it.message}" }
    }

    fun saveLib(l: List<Item>) { lib = l; store.save(l) }
    fun saveShows(l: List<Show>) { shows = l; store.saveShows(l) }
    fun upd(old: Item, new: Item) {
        saveLib(lib.map { if (it.uri == old.uri && it.show == old.show && it.season == old.season) new else it })
        selected = new
    }
    fun updShow(old: Show, new: Show) = saveShows(shows.map { if (it.name == old.name) new else it })

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val ss = showSel
        val se = seasonSel
        val add = uris.map { u ->
            keep(ctx, u)
            Item(u.toString(), nameOf(ctx, u), if (ss != null && se != null) 1 else 0, show = ss ?: "", season = se ?: "")
        }.sortedBy { it.title }
        saveLib(lib + add)
    }
    val coverPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) { keep(ctx, u); onCover(u.toString()) }
    }
    val subPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        val s = selected
        if (u != null && s != null) { keep(ctx, u); upd(s, s.copy(sub = u.toString())) }
    }

    val cur = playing
    val sel = selected
    val sh = shows.find { it.name == showSel }
    val se = seasonSel
    val yp = ytPlaying
    when {
        yp != null -> YtPlayer(yp, act) { ytPlaying = null }
        cur != null -> Player(cur, store, act) { playing = null }
        sel != null -> Detail(
            sel,
            onPlay = { playing = sel },
            onCover = { onCover = { c -> upd(sel, sel.copy(cover = c)) }; coverPick.launch(arrayOf("image/*")) },
            onSub = { subPick.launch(arrayOf("*/*")) },
            onSave = { upd(sel, it) },
            onBack = { selected = null }
        )
        sh != null && se != null -> SeasonScreen(
            sh, se, lib.filter { it.show == sh.name && it.season == se },
            onOpen = { selected = it },
            onDel = { saveLib(lib - it) },
            onAdd = { picker.launch(arrayOf("video/*")) },
            onBack = { seasonSel = null }
        )
        sh != null -> ShowScreen(
            sh, lib.filter { it.show == sh.name },
            onSeason = { seasonSel = it },
            onAddSeason = { dialog = "season" },
            onDelSeason = { s ->
                updShow(sh, sh.copy(seasons = sh.seasons - s))
                saveLib(lib.filter { !(it.show == sh.name && it.season == s) })
            },
            onCover = { onCover = { c -> updShow(sh, sh.copy(cover = c)) }; coverPick.launch(arrayOf("image/*")) },
            onBio = { updShow(sh, sh.copy(bio = it)) },
            onBack = { showSel = null }
        )
        else -> Scaffold(floatingActionButton = {
            if (tab == 0) FloatingActionButton(onClick = { picker.launch(arrayOf("video/*")) }) { Text("+") }
            else if (tab == 1) FloatingActionButton(onClick = { dialog = "show" }) { Text("+") }
        }) { pad ->
            Column(Modifier.padding(pad)) {
                TabRow(selectedTabIndex = tab) {
                    listOf("Filmes", "Séries", "YouTube", "Novidades").forEachIndexed { i, n ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(n) })
                    }
                }
                when (tab) {
                    0 -> LazyColumn {
                        items(lib.filter { it.tab == 0 }) { x -> ItemRow(x, { selected = x }) { saveLib(lib - x) } }
                    }
                    1 -> LazyColumn {
                        items(shows) { s ->
                            Row(Modifier.fillMaxWidth().clickable { showSel = s.name }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(s.cover, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(s.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${s.seasons.size} temporada(s)", style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { delShow = s }) { Text("✕") }
                            }
                        }
                    }
                    2 -> Column {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { ytAuth() }) { Text(if (yt.isEmpty()) "Entrar com Google" else "Atualizar") }
                            if (yt.isNotEmpty()) TextButton(onClick = { yt = emptyList(); ytMsg = "Toque em Entrar com Google para ver seus vídeos." }) { Text("Sair") }
                        }
                        if (ytMsg.isNotEmpty()) Text(ytMsg, Modifier.padding(16.dp))
                        LazyColumn {
                            items(yt) { v ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    if (v.privacy == "private") openYt(ctx, v.id) else ytPlaying = v
                                }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    UrlThumb(v.thumb, Modifier.size(120.dp, 68.dp).clip(RoundedCornerShape(8.dp)))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(v.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(if (v.privacy == "private") "🔒 Privado" else if (v.privacy == "unlisted") "Não listado" else "Público", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    else -> Novidades()
                }
            }
        }
    }

    if (dialog == "show") TextDialog("Nome da série", "", 1, { dialog = "" }) { n ->
        if (n.isNotBlank() && shows.none { it.name == n.trim() }) saveShows(shows + Show(n.trim()))
        dialog = ""
    }
    if (dialog == "season" && sh != null) TextDialog("Nome da temporada", "Temporada ${sh.seasons.size + 1}", 1, { dialog = "" }) { n ->
        if (n.isNotBlank() && n.trim() !in sh.seasons) updShow(sh, sh.copy(seasons = sh.seasons + n.trim()))
        dialog = ""
    }
    delShow?.let { d ->
        AlertDialog(
            onDismissRequest = { delShow = null },
            confirmButton = { TextButton(onClick = { saveShows(shows - d); saveLib(lib.filter { it.show != d.name }); delShow = null }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { delShow = null }) { Text("Cancelar") } },
            title = { Text("Remover ${d.name}?") },
            text = { Text("Remove a série e as temporadas do app. Os arquivos continuam no celular.") }
        )
    }
}

@Composable
fun Cover(uri: String, mod: Modifier, video: String = "") {
    val ctx = LocalContext.current
    val bmp = remember(uri) {
        if (uri.isEmpty()) null else runCatching {
            ctx.contentResolver.openInputStream(Uri.parse(uri))!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 3 })
            }?.asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) Image(bmp, null, mod, contentScale = ContentScale.Crop)
    else if (video.isNotEmpty()) Thumb(video, mod)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Text("🎬") }
}

@Composable
fun ItemRow(x: Item, onClick: () -> Unit, onDel: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (x.tab == 1) Thumb(x.uri, Modifier.size(120.dp, 68.dp).clip(RoundedCornerShape(8.dp)))
        else Cover(x.cover, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)), x.uri)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(x.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (x.bio.isNotEmpty()) Text(x.bio, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onDel) { Text("✕") }
    }
}

@Composable
fun TextDialog(title: String, initial: String, lines: Int, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onOk(t) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, minLines = lines) }
    )
}

@Composable
fun ShowScreen(
    sh: Show, eps: List<Item>, onSeason: (String) -> Unit, onAddSeason: () -> Unit, onDelSeason: (String) -> Unit,
    onCover: () -> Unit, onBio: (String) -> Unit, onBack: () -> Unit
) {
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Column {
                TextButton(onClick = onBack) { Text("← Voltar") }
                Cover(sh.cover, Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)).clickable { onCover() })
                Spacer(Modifier.height(12.dp))
                Text(sh.name, style = MaterialTheme.typography.headlineSmall)
                Text(if (sh.bio.isEmpty()) "Sem descrição." else sh.bio, Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCover) { Text("Capa") }
                    OutlinedButton(onClick = { edit = true }) { Text("Descrição") }
                }
                Text("Temporadas", Modifier.padding(top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        items(sh.seasons) { s ->
            Row(Modifier.fillMaxWidth().clickable { onSeason(s) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📁 $s", Modifier.weight(1f))
                Text("${eps.count { it.season == s }} ep.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onDelSeason(s) }) { Text("✕") }
            }
        }
        item { Button(onClick = onAddSeason, modifier = Modifier.padding(top = 12.dp)) { Text("+ Temporada") } }
    }
    if (edit) TextDialog("Descrição", sh.bio, 3, { edit = false }) { onBio(it); edit = false }
}

@Composable
fun SeasonScreen(sh: Show, season: String, eps: List<Item>, onOpen: (Item) -> Unit, onDel: (Item) -> Unit, onAdd: () -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    Scaffold(floatingActionButton = { FloatingActionButton(onClick = onAdd) { Text("+") } }) { pad ->
        Column(Modifier.padding(pad)) {
            TextButton(onClick = onBack) { Text("← ${sh.name}") }
            Text(season, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
            if (eps.isEmpty()) Text("Toque no + para adicionar os episódios.", Modifier.padding(16.dp))
            LazyColumn { items(eps) { x -> ItemRow(x, { onOpen(x) }) { onDel(x) } } }
        }
    }
}

@Composable
fun Novidades() {
    LazyColumn(Modifier.padding(16.dp)) {
        items(releases) { r ->
            Column(Modifier.padding(bottom = 20.dp)) {
                Text(r.v, style = MaterialTheme.typography.titleMedium)
                r.entrou.forEach { Text("+  $it") }
                r.saiu.forEach { Text("−  $it", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
fun Detail(m: Item, onPlay: () -> Unit, onCover: () -> Unit, onSub: () -> Unit, onSave: (Item) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("← Voltar") }
        if (m.tab == 1) Thumb(m.uri, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)))
        else Cover(m.cover, Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)), m.uri)
        Spacer(Modifier.height(12.dp))
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(if (m.bio.isEmpty()) "Sem descrição. Toque em Editar para escrever." else m.bio, Modifier.padding(vertical = 12.dp))
        Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("▶ Assistir") }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Transmitir para a TV", Modifier.weight(1f))
            AndroidView(factory = { c -> MediaRouteButton(c).also { b -> runCatching { CastButtonFactory.setUpMediaRouteButton(c, b) } } }, modifier = Modifier.size(48.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.tab == 0) OutlinedButton(onClick = onCover, modifier = Modifier.weight(1f)) { Text("Capa") }
            OutlinedButton(onClick = onSub, modifier = Modifier.weight(1f)) { Text(if (m.sub.isEmpty()) "Legenda" else "Legenda ✓") }
            OutlinedButton(onClick = { edit = true }, modifier = Modifier.weight(1f)) { Text("Editar") }
        }
    }
    if (edit) {
        var t by remember { mutableStateOf(m.title) }
        var b by remember { mutableStateOf(m.bio) }
        AlertDialog(
            onDismissRequest = { edit = false },
            confirmButton = { TextButton(onClick = { onSave(m.copy(title = t, bio = b)); edit = false }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { edit = false }) { Text("Cancelar") } },
            title = { Text("Editar") },
            text = {
                Column {
                    OutlinedTextField(t, { t = it }, label = { Text("Título") })
                    OutlinedTextField(b, { b = it }, label = { Text("Descrição") }, minLines = 3)
                }
            }
        )
    }
}

@Composable
fun LocalPlayer(m: Item, store: Store, act: FragmentActivity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val exo = remember {
        ExoPlayer.Builder(ctx).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build().apply {
            val b = MediaItem.Builder().setUri(Uri.parse(m.uri))
            if (m.sub.isNotEmpty()) {
                b.setSubtitleConfigurations(listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(m.sub))
                        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                        .setLanguage("pt")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                ))
            }
            setMediaItem(b.build())
            seekTo(store.pos(m.uri))
            prepare()
            playWhenReady = true
        }
    }
    BackHandler { onBack() }
    DisposableEffect(Unit) {
        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val c = WindowCompat.getInsetsController(act.window, act.window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) exo.pause() }
        act.lifecycle.addObserver(o)
        onDispose {
            act.lifecycle.removeObserver(o)
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            c.show(WindowInsetsCompat.Type.systemBars())
            store.setPos(m.uri, exo.currentPosition)
            exo.release()
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = {
            PlayerView(it).apply {
                player = exo
                keepScreenOn = true
                setShowSubtitleButton(true)
                setShowRewindButton(true)
                setShowFastForwardButton(true)
                setControllerShowTimeoutMs(3000)
            }
        }, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun Player(m: Item, store: Store, act: FragmentActivity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val sess = remember { runCatching { CastContext.getSharedInstance(ctx).sessionManager.currentCastSession }.getOrNull() }
    if (sess != null && sess.isConnected) CastRemote(m, store, act, sess, onBack) else LocalPlayer(m, store, act, onBack)
}

// Miniatura: uma cena do vídeo (20% do tempo), guardada em cache
@Composable
fun Thumb(uri: String, mod: Modifier) {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(uri) { bmp = withContext(Dispatchers.IO) { frameOf(ctx, uri)?.asImageBitmap() } }
    val b = bmp
    if (b != null) Image(b, null, mod, contentScale = ContentScale.Crop)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Text("🎬") }
}

fun frameOf(c: Context, uri: String): Bitmap? {
    val f = File(c.cacheDir, "th_${uri.hashCode()}.jpg")
    if (f.exists()) return BitmapFactory.decodeFile(f.path)
    return runCatching {
        val r = MediaMetadataRetriever()
        r.setDataSource(c, Uri.parse(uri))
        val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        val bm = r.getFrameAtTime(dur * 200, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        r.release()
        bm?.let {
            val sc = Bitmap.createScaledBitmap(it, 480, (480f * it.height / it.width).toInt(), true)
            f.outputStream().use { o -> sc.compress(Bitmap.CompressFormat.JPEG, 80, o) }
            sc
        }
    }.getOrNull()
}

@Composable
fun CastRemote(m: Item, store: Store, act: FragmentActivity, sess: CastSession, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val client = sess.remoteMediaClient
    var msg by remember { mutableStateOf("Conectando à TV…") }
    BackHandler { onBack() }
    LaunchedEffect(m.uri) {
        val u = Uri.parse(m.uri)
        val url = withContext(Dispatchers.IO) { FileServer.url(ctx, u) }
        if (url == null || client == null) { msg = "Não consegui conectar. Confira o Wi-Fi."; return@LaunchedEffect }
        val md = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE)
        md.putString(MediaMetadata.KEY_TITLE, m.title)
        val info = MediaInfo.Builder(url).setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(ctx.contentResolver.getType(u) ?: "video/mp4").setMetadata(md).build()
        client.load(MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).setCurrentTime(store.pos(m.uri)).build())
        msg = "Transmitindo para ${sess.castDevice?.friendlyName ?: "a TV"}"
    }
    DisposableEffect(Unit) {
        act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            runCatching { client?.let { store.setPos(m.uri, it.approximateStreamPosition) } }
        }
    }
    fun seek(d: Long) {
        client?.let { it.seek(MediaSeekOptions.Builder().setPosition(maxOf(0L, it.approximateStreamPosition + d)).build()) }
    }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(msg, Modifier.padding(vertical = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { seek(-10_000) }) { Text("−10 s") }
            Button(onClick = { client?.togglePlayback() }) { Text("⏯") }
            OutlinedButton(onClick = { seek(10_000) }) { Text("+10 s") }
        }
        TextButton(onClick = {
            runCatching { CastContext.getSharedInstance(ctx).sessionManager.endCurrentSession(true) }
            onBack()
        }) { Text("Parar transmissão") }
    }
}

// Servidor local: a TV busca o vídeo no celular pelo Wi-Fi (com suporte a avançar/voltar)
object FileServer {
    private var ss: ServerSocket? = null
    private var cr: android.content.ContentResolver? = null
    private var cur: Uri? = null

    fun url(ctx: Context, u: Uri): String? {
        cr = ctx.applicationContext.contentResolver
        cur = u
        if (ss == null) {
            val srv = ServerSocket(0)
            ss = srv
            Thread {
                while (true) {
                    val s = runCatching { srv.accept() }.getOrNull() ?: break
                    Thread { runCatching { handle(s) }; runCatching { s.close() } }.start()
                }
            }.start()
        }
        val ip = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address && it.isSiteLocalAddress }?.hostAddress ?: return null
        return "http://$ip:${ss!!.localPort}/video"
    }

    private fun handle(s: Socket) {
        val rd = s.getInputStream().bufferedReader()
        val req = rd.readLine() ?: return
        var range = ""
        while (true) {
            val l = rd.readLine() ?: break
            if (l.isEmpty()) break
            if (l.startsWith("Range:", true)) range = l.substring(6).trim()
        }
        val u = cur ?: return
        val pfd = cr?.openFileDescriptor(u, "r") ?: return
        val size = pfd.statSize
        var start = 0L
        var end = size - 1
        val m = Regex("bytes=(\\d*)-(\\d*)").find(range)
        if (m != null) {
            val a = m.groupValues[1]
            val b = m.groupValues[2]
            if (a.isNotEmpty()) { start = a.toLong(); if (b.isNotEmpty()) end = minOf(b.toLong(), size - 1) }
            else if (b.isNotEmpty()) start = maxOf(0L, size - b.toLong())
        }
        val len = end - start + 1
        val type = cr?.getType(u) ?: "video/mp4"
        val head = "HTTP/1.1 " + (if (m != null) "206 Partial Content" else "200 OK") + "\r\n" +
            "Content-Type: $type\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\n" +
            (if (m != null) "Content-Range: bytes $start-$end/$size\r\n" else "") +
            "Access-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
        val out = s.getOutputStream()
        out.write(head.toByteArray())
        if (!req.startsWith("HEAD")) {
            FileInputStream(pfd.fileDescriptor).use { fis ->
                fis.channel.position(start)
                val buf = ByteArray(65536)
                var left = len
                while (left > 0) {
                    val n = fis.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n)
                    left -= n
                }
            }
        }
        out.flush()
        pfd.close()
    }
}

class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(c: Context): CastOptions =
        CastOptions.Builder().setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID).build()
    override fun getAdditionalSessionProviders(c: Context): List<SessionProvider>? = null
}

fun http(url: String, token: String): JSONObject {
    val c = URL(url).openConnection() as HttpURLConnection
    c.setRequestProperty("Authorization", "Bearer $token")
    val code = c.responseCode
    val txt = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().use { it.readText() }
    if (code !in 200..299) error("HTTP $code ${txt.take(150)}")
    return JSONObject(txt)
}

// Lista os uploads do canal da conta (inclui privados e não listados)
fun fetchVideos(token: String): List<Yt> {
    val b = "https://www.googleapis.com/youtube/v3/"
    val up = http(b + "channels?part=contentDetails&mine=true", token).getJSONArray("items").getJSONObject(0)
        .getJSONObject("contentDetails").getJSONObject("relatedPlaylists").getString("uploads")
    val out = ArrayList<Yt>()
    var page = ""
    repeat(6) {
        val j = http(b + "playlistItems?part=snippet,status&maxResults=50&playlistId=$up$page", token)
        val a = j.getJSONArray("items")
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val sn = o.getJSONObject("snippet")
            val th = sn.optJSONObject("thumbnails")?.let { t -> (t.optJSONObject("medium") ?: t.optJSONObject("default"))?.optString("url") } ?: ""
            out += Yt(sn.getJSONObject("resourceId").getString("videoId"), sn.getString("title"), th, o.optJSONObject("status")?.optString("privacyStatus") ?: "")
        }
        val n = j.optString("nextPageToken")
        if (n.isEmpty()) return out
        page = "&pageToken=$n"
    }
    return out
}

@Composable
fun UrlThumb(url: String, mod: Modifier) {
    var bmp by remember(url) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isNotEmpty()) bmp = withContext(Dispatchers.IO) {
            runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) Image(b, null, mod, contentScale = ContentScale.Crop)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Text("▶") }
}

fun openYt(c: Context, id: String) {
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id"))) }
}

// Player do YouTube dentro do app (embed). Vídeos privados não tocam aqui: abrem no app do YouTube.
@Composable
fun YtPlayer(v: Yt, act: FragmentActivity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var full by remember { mutableStateOf(false) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            setBackgroundColor(android.graphics.Color.BLACK)
            val html = "<html><body style='margin:0;background:#000'><iframe width='100%' height='100%' style='border:0' " +
                "src='https://www.youtube.com/embed/${v.id}?autoplay=1&playsinline=1&rel=0&fs=0' " +
                "allow='autoplay; encrypted-media' allowfullscreen></iframe></body></html>"
            loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "utf-8", null)
        }
    }
    BackHandler { if (full) full = false else onBack() }
    DisposableEffect(full) {
        if (full) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val c = WindowCompat.getInsetsController(act.window, act.window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                c.show(WindowInsetsCompat.Type.systemBars())
            }
        } else onDispose { }
    }
    DisposableEffect(Unit) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) web.onPause() else if (e == Lifecycle.Event.ON_START) web.onResume()
        }
        act.lifecycle.addObserver(o)
        onDispose { act.lifecycle.removeObserver(o); web.loadUrl("about:blank"); web.destroy() }
    }
    Column(Modifier.fillMaxSize()) {
        if (!full) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { openYt(ctx, v.id) }) { Text("Abrir no YouTube") }
        }
        AndroidView(factory = { web }, modifier = if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        if (!full) Column(Modifier.padding(16.dp)) {
            Text(v.title, style = MaterialTheme.typography.titleMedium)
            Text(if (v.privacy == "unlisted") "Não listado" else "Público", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { full = true }, modifier = Modifier.padding(top = 12.dp)) { Text("⛶ Tela cheia") }
            Text("Se aparecer erro de vídeo indisponível, o dono bloqueou a reprodução fora do YouTube. Toque em Abrir no YouTube.",
                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
