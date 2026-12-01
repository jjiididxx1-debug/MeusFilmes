package com.example.filmes

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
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
import org.json.JSONArray
import org.json.JSONObject

// tab: 0 = Filme, 1 = Episódio (pertence a show + season)
data class Item(val uri: String, val title: String, val tab: Int, val cover: String = "", val bio: String = "", val sub: String = "", val show: String = "", val season: String = "")
data class Show(val name: String, val cover: String = "", val bio: String = "", val seasons: List<String> = emptyList())
data class Rel(val v: String, val entrou: List<String>, val saiu: List<String>)

// Para cada atualização nova, adicione uma entrada NO TOPO desta lista
val releases = listOf(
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

// Espelha a tela do celular na TV (Smart View / Transmitir tela)
fun castScreen(c: Context) {
    runCatching { c.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) }.onFailure {
        Toast.makeText(c, "Abra o Smart View (Transmitir) no painel rápido do celular", Toast.LENGTH_LONG).show()
    }
}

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
    when {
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
                    listOf("Filmes", "Séries", "Novidades").forEachIndexed { i, n ->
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
fun Cover(uri: String, mod: Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(uri) {
        if (uri.isEmpty()) null else runCatching {
            ctx.contentResolver.openInputStream(Uri.parse(uri))!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 3 })
            }?.asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) Image(bmp, null, mod, contentScale = ContentScale.Crop)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { Text("🎬") }
}

@Composable
fun ItemRow(x: Item, onClick: () -> Unit, onDel: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(x.cover, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)))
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
        Cover(m.cover, Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.height(12.dp))
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(if (m.bio.isEmpty()) "Sem descrição. Toque em Editar para escrever." else m.bio, Modifier.padding(vertical = 12.dp))
        Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("▶ Assistir") }
        OutlinedButton(onClick = { castScreen(ctx) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📺 Transmitir para a TV") }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCover, modifier = Modifier.weight(1f)) { Text("Capa") }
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
fun Player(m: Item, store: Store, act: FragmentActivity, onBack: () -> Unit) {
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
        TextButton(onClick = { castScreen(ctx) }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { Text("📺") }
    }
}
