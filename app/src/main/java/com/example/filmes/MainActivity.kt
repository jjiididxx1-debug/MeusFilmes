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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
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
import android.provider.DocumentsContract
import android.util.Base64
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// tab: 0 = Filme, 1 = Episódio (pertence a show + season)
data class Item(val uri: String, val title: String, val tab: Int, val cover: String = "", val bio: String = "", val sub: String = "", val show: String = "", val season: String = "")
data class Show(val name: String, val cover: String = "", val bio: String = "", val seasons: List<String> = emptyList())
data class Rel(val v: String, val entrou: List<String>, val saiu: List<String>)

// Para cada atualização nova, adicione uma entrada NO TOPO desta lista
val releases = listOf(
    Rel("Versão 9", listOf("Backup e restauração da lista", "Importar pasta inteira da série", "Capas e sinopses automáticas (TMDB)", "Aba Novidades virou Ajustes"), listOf()),
    Rel("Versão 8", listOf("Capas e miniaturas com mais qualidade"), listOf()),
    Rel("Versão 7", listOf("Filmes em grade com capas grandes", "Toque na capa para abrir o filme", "Interface sem emojis"), listOf("Aba YouTube e login Google")),
    Rel("Versão 6", listOf("Player do YouTube dentro do app"), listOf()),
    Rel("Versão 5", listOf("Aba YouTube com login Google"), listOf()),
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
    var tmdb: String
        get() = p.getString("tmdb", "") ?: ""
        set(v) { p.edit().putString("tmdb", v.trim()).apply() }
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

    fun saveLib(l: List<Item>) { lib = l; store.save(l) }
    fun saveShows(l: List<Show>) { shows = l; store.saveShows(l) }
    fun upd(old: Item, new: Item) {
        saveLib(lib.map { if (it.uri == old.uri && it.show == old.show && it.season == old.season) new else it })
        if (selected != null) selected = new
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
        if (u != null) onCover(saveCover(ctx, u))
    }
    val subPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        val s = selected
        if (u != null && s != null) { keep(ctx, u); upd(s, s.copy(sub = u.toString())) }
    }

    val scope = rememberCoroutineScope()
    var treeMode by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()

    fun autoMovie(x: Item) {
        if (store.tmdb.isEmpty()) { toast("Cole a chave do TMDB em Ajustes"); return }
        scope.launch {
            toast("Buscando...")
            val r = withContext(Dispatchers.IO) { runCatching { tmdbFind(ctx, store.tmdb, x.title, false) } }
            val v = r.getOrNull()
            if (v == null) toast(if (r.isFailure) "Erro de rede ou chave inválida" else "Não encontrei esse título")
            else upd(x, x.copy(cover = v.second.ifEmpty { x.cover }, bio = v.first.ifEmpty { x.bio }))
        }
    }
    fun autoShow(s: Show) {
        if (store.tmdb.isEmpty()) { toast("Cole a chave do TMDB em Ajustes"); return }
        scope.launch {
            toast("Buscando...")
            val r = withContext(Dispatchers.IO) { runCatching { tmdbFind(ctx, store.tmdb, s.name, true) } }
            val v = r.getOrNull()
            if (v == null) toast(if (r.isFailure) "Erro de rede ou chave inválida" else "Não encontrei esse título")
            else updShow(s, s.copy(cover = v.second.ifEmpty { s.cover }, bio = v.first.ifEmpty { s.bio }))
        }
    }
    fun autoAll() {
        if (store.tmdb.isEmpty()) { toast("Cole a chave do TMDB acima"); return }
        scope.launch {
            toast("Buscando capas, aguarde...")
            var ok = 0
            for (x in lib.filter { it.tab == 0 && it.cover.isEmpty() }) {
                val v = withContext(Dispatchers.IO) { runCatching { tmdbFind(ctx, store.tmdb, x.title, false) }.getOrNull() }
                if (v != null) { upd(x, x.copy(cover = v.second.ifEmpty { x.cover }, bio = x.bio.ifEmpty { v.first })); ok++ }
            }
            for (s in shows.filter { it.cover.isEmpty() }) {
                val v = withContext(Dispatchers.IO) { runCatching { tmdbFind(ctx, store.tmdb, s.name, true) }.getOrNull() }
                if (v != null) { updShow(s, s.copy(cover = v.second.ifEmpty { s.cover }, bio = s.bio.ifEmpty { v.first })); ok++ }
            }
            toast("Encontrados: $ok")
        }
    }

    val exportPick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(u)!!.use { it.write(exportBackup(ctx, store).toByteArray()) } }.isSuccess
            }
            toast(if (ok) "Backup salvo" else "Não consegui salvar o backup")
        }
    }
    val treePick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val mode = treeMode
            val bk = pending
            scope.launch {
                toast("Lendo a pasta...")
                val files = withContext(Dispatchers.IO) { runCatching { scan(ctx, u) }.getOrDefault(emptyList()) }
                if (mode == "restore" && bk != null) {
                    val (its, shs, miss) = withContext(Dispatchers.IO) { buildRestore(ctx, bk, files) }
                    saveLib(its)
                    saveShows(shs)
                    pending = null
                    toast("Lista restaurada. Arquivos não encontrados: $miss")
                } else {
                    val r = buildSeries(u, files)
                    if (r == null) toast("Nenhum vídeo encontrado nessa pasta")
                    else {
                        val (sw, its) = r
                        saveShows(shows.filter { it.name != sw.name } + sw)
                        saveLib(lib.filter { it.show != sw.name } + its)
                        toast("Série importada: ${sw.name}")
                    }
                }
            }
        }
    }
    val importPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            val j = runCatching { JSONObject(ctx.contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() }) }.getOrNull()
            if (j == null || !j.has("items")) toast("Arquivo de backup inválido")
            else {
                pending = j
                treeMode = "restore"
                toast("Agora escolha a pasta onde estão os vídeos")
                treePick.launch(null)
            }
        }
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
            onAuto = { autoMovie(sel) },
            onDel = { saveLib(lib.filter { !(it.uri == sel.uri && it.show == sel.show && it.season == sel.season) }); selected = null },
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
            onAuto = { autoShow(sh) },
            onBack = { showSel = null }
        )
        else -> Scaffold(floatingActionButton = {
            if (tab == 0) FloatingActionButton(onClick = { picker.launch(arrayOf("video/*")) }) { Text("+") }
            else if (tab == 1) FloatingActionButton(onClick = { dialog = "show" }) { Text("+") }
        }) { pad ->
            Column(Modifier.padding(pad)) {
                TabRow(selectedTabIndex = tab) {
                    listOf("Filmes", "Séries", "Ajustes").forEachIndexed { i, n ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(n) })
                    }
                }
                when (tab) {
                    0 -> LazyVerticalGrid(
                        GridCells.Fixed(2), contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(lib.filter { it.tab == 0 }) { x ->
                            Column(Modifier.clickable { selected = x }) {
                                Cover(x.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), x.uri)
                                Text(x.title, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    1 -> LazyColumn {
                        item { Button(onClick = { treeMode = "series"; treePick.launch(null) }, modifier = Modifier.padding(12.dp)) { Text("Importar pasta inteira") } }
                        items(shows) { s ->
                            Row(Modifier.fillMaxWidth().clickable { showSel = s.name }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(s.cover, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(s.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${s.seasons.size} temporada(s)", style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { delShow = s }) { Text("Remover") }
                            }
                        }
                    }
                    else -> Ajustes(store, { exportPick.launch("meus-filmes-backup.json") }, { importPick.launch(arrayOf("*/*")) }, { autoAll() })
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
            val u = Uri.parse(uri)
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
            var n = 1
            while (minOf(o.outWidth, o.outHeight) / (n * 2) >= 800) n *= 2
            ctx.contentResolver.openInputStream(u)!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = n })
            }?.asImageBitmap()
        }.getOrNull()
    }
    if (bmp != null) Image(bmp, null, mod, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    else if (video.isNotEmpty()) Thumb(video, mod)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant))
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
        TextButton(onClick = onDel) { Text("Remover") }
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
    onCover: () -> Unit, onBio: (String) -> Unit, onAuto: () -> Unit, onBack: () -> Unit
) {
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Column {
                TextButton(onClick = onBack) { Text("Voltar") }
                Cover(sh.cover, Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)).clickable { onCover() })
                Spacer(Modifier.height(12.dp))
                Text(sh.name, style = MaterialTheme.typography.headlineSmall)
                Text(if (sh.bio.isEmpty()) "Sem descrição." else sh.bio, Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCover) { Text("Capa") }
                    OutlinedButton(onClick = { edit = true }) { Text("Descrição") }
                    OutlinedButton(onClick = onAuto) { Text("Buscar auto") }
                }
                Text("Temporadas", Modifier.padding(top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        items(sh.seasons) { s ->
            Row(Modifier.fillMaxWidth().clickable { onSeason(s) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s, Modifier.weight(1f))
                Text("${eps.count { it.season == s }} ep.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onDelSeason(s) }) { Text("Remover") }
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
            TextButton(onClick = onBack) { Text("Voltar para ${sh.name}") }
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
fun Detail(m: Item, onPlay: () -> Unit, onCover: () -> Unit, onSub: () -> Unit, onSave: (Item) -> Unit, onDel: () -> Unit, onAuto: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("Voltar") }
        if (m.tab == 1) Thumb(m.uri, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay() })
        else Cover(m.cover, Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay() }, m.uri)
        Spacer(Modifier.height(12.dp))
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(if (m.bio.isEmpty()) "Sem descrição. Toque em Editar para escrever." else m.bio, Modifier.padding(vertical = 12.dp))
        Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("Assistir") }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Transmitir para a TV", Modifier.weight(1f))
            AndroidView(factory = { c -> MediaRouteButton(c).also { b -> runCatching { CastButtonFactory.setUpMediaRouteButton(c, b) } } }, modifier = Modifier.size(48.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.tab == 0) OutlinedButton(onClick = onCover, modifier = Modifier.weight(1f)) { Text("Capa") }
            OutlinedButton(onClick = onSub, modifier = Modifier.weight(1f)) { Text(if (m.sub.isEmpty()) "Legenda" else "Legenda (ok)") }
            OutlinedButton(onClick = { edit = true }, modifier = Modifier.weight(1f)) { Text("Editar") }
        }
        if (m.tab == 0) OutlinedButton(onClick = onAuto, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Buscar capa e sinopse") }
        TextButton(onClick = onDel, modifier = Modifier.padding(top = 8.dp)) { Text("Remover da lista") }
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
    if (b != null) Image(b, null, mod, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant))
}

fun frameOf(c: Context, uri: String): Bitmap? {
    val f = File(c.cacheDir, "th2_${uri.hashCode()}.jpg")
    if (f.exists()) return BitmapFactory.decodeFile(f.path)
    return runCatching {
        val r = MediaMetadataRetriever()
        r.setDataSource(c, Uri.parse(uri))
        val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        val bm = r.getFrameAtTime(dur * 200, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        r.release()
        bm?.let {
            val sc = Bitmap.createScaledBitmap(it, 960, (960f * it.height / it.width).toInt(), true)
            f.outputStream().use { o -> sc.compress(Bitmap.CompressFormat.JPEG, 90, o) }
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
            Button(onClick = { client?.togglePlayback() }) { Text("Play/Pausa") }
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

data class F(val dir: String, val name: String, val uri: Uri, val mime: String)

// Lista todos os arquivos de uma pasta escolhida (até 4 níveis de subpastas)
fun scan(c: Context, tree: Uri): List<F> {
    val out = ArrayList<F>()
    fun walk(docId: String, dir: String, depth: Int) {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        c.contentResolver.query(kids, cols, null, null, null)?.use { q ->
            while (q.moveToNext()) {
                val id = q.getString(0)
                val n = q.getString(1)
                val m = q.getString(2) ?: ""
                if (m == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < 4) walk(id, if (dir.isEmpty()) n else "$dir/$n", depth + 1)
                } else out += F(dir, n, DocumentsContract.buildDocumentUriUsingTree(tree, id), m)
            }
        }
    }
    walk(DocumentsContract.getTreeDocumentId(tree), "", 0)
    return out
}

fun isVideo(f: F) = f.mime.startsWith("video/") || f.name.lowercase().let { it.endsWith(".mkv") || it.endsWith(".mp4") || it.endsWith(".avi") }

// A pasta vira a série, cada subpasta vira uma temporada e cada vídeo um episódio (com .srt de mesmo nome)
fun buildSeries(tree: Uri, files: List<F>): Pair<Show, List<Item>>? {
    val vids = files.filter { isVideo(it) }
    if (vids.isEmpty()) return null
    val name = DocumentsContract.getTreeDocumentId(tree).substringAfterLast('/').substringAfterLast(':').ifEmpty { "Série" }
    val subs = files.filter { it.name.lowercase().endsWith(".srt") }
    val items = vids.sortedWith(compareBy({ it.dir }, { it.name })).map { f ->
        val base = f.name.substringBeforeLast('.').lowercase()
        val sub = subs.firstOrNull { it.dir == f.dir && it.name.lowercase().startsWith(base) }
        Item(f.uri.toString(), f.name.substringBeforeLast('.'), 1, sub = sub?.uri?.toString() ?: "",
            show = name, season = f.dir.substringBefore('/').ifEmpty { "Temporada 1" })
    }
    val seasons = items.map { it.season }.distinct().sortedWith(compareBy({ n -> n.filter { it.isDigit() }.toIntOrNull() ?: 0 }, { it }))
    return Show(name, seasons = seasons) to items
}

fun coverToB64(c: Context, uri: String): String = if (uri.isEmpty()) "" else runCatching {
    c.contentResolver.openInputStream(Uri.parse(uri))!!.use { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }
}.getOrDefault("")

fun b64ToCover(c: Context, b: String): String {
    if (b.isEmpty()) return ""
    val f = File(c.filesDir, "cv_${System.nanoTime()}.jpg")
    f.writeBytes(Base64.decode(b, Base64.NO_WRAP))
    return Uri.fromFile(f).toString()
}

// Copia a capa escolhida para dentro do app, já em boa resolução
fun saveCover(c: Context, u: Uri): String = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
    var n = 1
    while (minOf(o.outWidth, o.outHeight) / (n * 2) >= 900) n *= 2
    val bm = c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = n }) }!!
    val f = File(c.filesDir, "cv_${System.nanoTime()}.jpg")
    f.outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    Uri.fromFile(f).toString()
}.getOrDefault(u.toString())

fun exportBackup(c: Context, store: Store): String {
    val a = JSONArray()
    store.load().forEach { x ->
        a.put(JSONObject().put("t", x.title).put("k", x.tab).put("b", x.bio).put("w", x.show).put("n", x.season)
            .put("f", runCatching { nameOf(c, Uri.parse(x.uri)) }.getOrDefault(x.title)).put("c", coverToB64(c, x.cover)))
    }
    val sh = JSONArray()
    store.loadShows().forEach { s ->
        sh.put(JSONObject().put("n", s.name).put("b", s.bio).put("s", JSONArray(s.seasons)).put("c", coverToB64(c, s.cover)))
    }
    return JSONObject().put("items", a).put("shows", sh).toString()
}

// Reencontra os vídeos pelo nome do arquivo dentro da pasta escolhida
fun buildRestore(c: Context, bk: JSONObject, files: List<F>): Triple<List<Item>, List<Show>, Int> {
    val byName = files.filter { isVideo(it) }.associateBy { it.name.substringBeforeLast('.').lowercase() }
    val items = ArrayList<Item>()
    var miss = 0
    val a = bk.getJSONArray("items")
    for (i in 0 until a.length()) {
        val o = a.getJSONObject(i)
        val f = byName[o.optString("f").lowercase()]
        if (f == null) { miss++; continue }
        items += Item(f.uri.toString(), o.getString("t"), o.getInt("k"), b64ToCover(c, o.optString("c")), o.optString("b"), "", o.optString("w"), o.optString("n"))
    }
    val shows = ArrayList<Show>()
    val sa = bk.optJSONArray("shows") ?: JSONArray()
    for (i in 0 until sa.length()) {
        val o = sa.getJSONObject(i)
        val ss = o.getJSONArray("s")
        shows += Show(o.getString("n"), b64ToCover(c, o.optString("c")), o.optString("b"), (0 until ss.length()).map { ss.getString(it) })
    }
    return Triple(items, shows, miss)
}

fun cleanTitle(raw: String): Pair<String, String> {
    val s = raw.replace(Regex("[._]"), " ")
    val y = Regex("\\b(19|20)\\d{2}\\b").find(s)
    val t = (if (y != null) s.substring(0, y.range.first) else s)
        .replace(Regex("(?i)\\b(480p|720p|1080p|2160p|4k|bluray|brrip|webrip|web dl|dublado|legendado|x264|x265)\\b.*"), "")
        .trim()
    return t to (y?.value ?: "")
}

fun getJson(url: String): JSONObject {
    val cn = URL(url).openConnection() as HttpURLConnection
    cn.connectTimeout = 10000
    cn.readTimeout = 10000
    val code = cn.responseCode
    val txt = (if (code in 200..299) cn.inputStream else cn.errorStream).bufferedReader().use { it.readText() }
    if (code !in 200..299) error("HTTP $code")
    return JSONObject(txt)
}

// Busca no TMDB: devolve (sinopse, capa salva dentro do app) ou null se não achar
fun tmdbFind(c: Context, key: String, raw: String, tv: Boolean): Pair<String, String>? {
    val (t, y) = cleanTitle(raw)
    if (t.isBlank()) return null
    val kind = if (tv) "tv" else "movie"
    val yp = if (y.isNotEmpty()) (if (tv) "&first_air_date_year=$y" else "&year=$y") else ""
    val r = getJson("https://api.themoviedb.org/3/search/$kind?api_key=$key&language=pt-BR&query=${URLEncoder.encode(t, "UTF-8")}$yp").getJSONArray("results")
    if (r.length() == 0) return null
    val o = r.getJSONObject(0)
    val pp = o.optString("poster_path")
    var cover = ""
    if (pp.isNotEmpty() && pp != "null") {
        val f = File(c.filesDir, "cv_${System.nanoTime()}.jpg")
        URL("https://image.tmdb.org/t/p/w780$pp").openStream().use { i -> f.outputStream().use { out -> i.copyTo(out) } }
        cover = Uri.fromFile(f).toString()
    }
    return o.optString("overview") to cover
}

@Composable
fun Ajustes(store: Store, onExport: () -> Unit, onImport: () -> Unit, onAll: () -> Unit) {
    var k by remember { mutableStateOf(store.tmdb) }
    LazyColumn(Modifier.padding(16.dp)) {
        item {
            Column {
                Text("Backup", style = MaterialTheme.typography.titleMedium)
                Text("Salva a lista, as capas e as descrições num arquivo. Ao importar, você escolhe a pasta dos vídeos e o app reencontra os arquivos pelo nome. Importar substitui a lista atual.",
                    Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExport) { Text("Exportar lista") }
                    OutlinedButton(onClick = onImport) { Text("Importar lista") }
                }
                Text("Capas e sinopses automáticas", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium)
                Text("Crie uma conta gratuita em themoviedb.org, abra Configurações, depois API, e cole aqui a Chave da API (API Key).",
                    Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(k, { k = it; store.tmdb = it }, singleLine = true, label = { Text("Chave do TMDB") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = onAll, modifier = Modifier.padding(top = 8.dp)) { Text("Buscar capas de tudo") }
                Text("Este produto usa a API do TMDB, mas não é endossado nem certificado pelo TMDB.",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                Text("Novidades", Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        items(releases) { r ->
            Column(Modifier.padding(bottom = 20.dp)) {
                Text(r.v, style = MaterialTheme.typography.titleMedium)
                r.entrou.forEach { Text("+  $it") }
                r.saiu.forEach { Text("−  $it", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
