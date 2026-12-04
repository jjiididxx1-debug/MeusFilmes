package com.example.filmespackage com.example.filmes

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
import android.net.wifi.WifiManager
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import kotlinx.coroutines.delay
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.ContextCompat
import androidx.media3.ui.AspectRatioFrameLayout
import android.content.ContentValues
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

// tab: 0 = Filme, 1 = Episódio (pertence a show + season)
data class Item(val uri: String, val title: String, val tab: Int, val cover: String = "", val bio: String = "", val sub: String = "", val show: String = "", val season: String = "")
data class Show(val name: String, val cover: String = "", val bio: String = "", val seasons: List<String> = emptyList())
data class Rel(val v: String, val entrou: List<String>, val saiu: List<String>)

// Para cada atualização nova, adicione uma entrada NO TOPO desta lista
val releases = listOf(
    Rel("Versão 14", listOf("Grade de filmes com busca e ordenação (A a Z, Z a A, mais recentes, mais antigos)", "Pôsteres com data de estreia no Brasil, para baixar e guardar em Pôsteres salvos"), listOf()),
    Rel("Versão 13", listOf("Player: cadeado que bloqueia o toque, velocidade, formato da tela e toque duplo para voltar ou avançar 10 s", "Transmissão para a TV com a tela do celular apagada", "Volume da TV pelo app", "Filmes em coleção: escolha entre as partes 1, 2, 3, 4 e 5"), listOf()),
    Rel("Versão 12", listOf(), listOf("Aba Descobrir e lista Quero ver")),
    Rel("Versão 11", listOf("Sinopses dos episódios das séries (TMDB)", "Aba Descobrir: pesquisar filmes e séries, lista Quero ver e onde assistir no Brasil"), listOf()),
    Rel("Versão 10", listOf("Transmissão para a TV por DLNA, como o BubbleUPnP", "Séries em grade com capas grandes", "Botão Ver capa na página do filme"), listOf("Transmissão por Chromecast")),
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
    var sort: Int
        get() = p.getInt("sort", 0)
        set(v) { p.edit().putInt("sort", v).apply() }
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
    var castDev by remember { mutableStateOf<Dev?>(null) }
    var groupSel by remember { mutableStateOf<String?>(null) }
    var pstr by remember { mutableStateOf<PosterTarget?>(null) }
    var sortMode by remember { mutableIntStateOf(store.sort) }
    var query by remember { mutableStateOf("") }
    val sortNames = listOf("A a Z", "Z a A", "Mais recentes", "Mais antigos")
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

    fun autoEpisodes(sh: Show) {
        if (store.tmdb.isEmpty()) { toast("Cole a chave do TMDB em Ajustes"); return }
        scope.launch {
            toast("Buscando sinopses...")
            val r = withContext(Dispatchers.IO) { runCatching { tmdbEpisodes(store.tmdb, sh, lib.filter { it.show == sh.name }) } }
            val m = r.getOrNull()
            if (m == null) toast("Erro de rede ou chave inválida")
            else {
                saveLib(lib.map { x -> if (x.show == sh.name && x.bio.isEmpty() && m.containsKey(x.uri)) x.copy(bio = m[x.uri] ?: "") else x })
                toast("Sinopses carregadas: ${m.size}")
            }
        }
    }

    // Pede permissão de notificação (Android 13+) para o aviso da transmissão
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    // Serviço em primeiro plano: mantém a transmissão com a tela apagada
    LaunchedEffect(castDev) {
        val d = castDev
        val si = Intent(ctx, CastService::class.java)
        if (d != null) ContextCompat.startForegroundService(ctx, si.putExtra("name", d.name).putExtra("ctl", d.ctl)) else ctx.stopService(si)
    }

    val cur = playing
    val pt = pstr
    val sel = selected
    val sh = shows.find { it.name == showSel }
    val gs = groupSel?.let { k -> groupMovies(lib.filter { it.tab == 0 }).firstOrNull { it.name.lowercase() == k } }
    val se = seasonSel
    when {
        cur != null -> Player(cur, store, act, castDev, { playing = null }, { castDev = null; playing = null })
        pt != null -> PostersScreen(store.tmdb, pt) { pstr = null }
        sel != null -> Detail(
            sel,
            onPlay = { playing = sel },
            onCover = { onCover = { c -> upd(sel, sel.copy(cover = c)) }; coverPick.launch(arrayOf("image/*")) },
            onSub = { subPick.launch(arrayOf("*/*")) },
            onSave = { upd(sel, it) },
            onAuto = { autoMovie(sel) },
            castName = castDev?.name,
            onPosters = { pstr = PosterTarget(sel.title, false, "m" + Math.abs(sel.uri.hashCode())) { c -> upd(sel, sel.copy(cover = c)) } },
            onCast = { if (castDev == null) { askNotif(); dialog = "cast" } else castDev = null },
            onDel = { saveLib(lib.filter { !(it.uri == sel.uri && it.show == sel.show && it.season == sel.season) }); selected = null },
            onBack = { selected = null }
        )
        gs != null -> GroupScreen(gs.name, gs.movies, { selected = it }, { groupSel = null })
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
            onEps = { autoEpisodes(sh) },
            onPosters = { pstr = PosterTarget(sh.name, true, "s" + Math.abs(sh.name.hashCode())) { c -> updShow(sh, sh.copy(cover = c)) } },
            onDel = { delShow = sh },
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
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Buscar filme") }, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { sortMode = (sortMode + 1) % sortNames.size; store.sort = sortMode }, modifier = Modifier.padding(start = 8.dp)) {
                                    Text(sortNames[sortMode])
                                }
                            }
                        }
                        items(sortGroups(groupMovies(lib.filter { it.tab == 0 && it.title.contains(query, true) }), lib, sortMode)) { g ->
                            val x = g.movies.first().second
                            Column(Modifier.clickable { if (g.movies.size > 1) groupSel = g.name.lowercase() else selected = x }) {
                                Cover(x.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), x.uri)
                                Text(if (g.movies.size > 1) g.name else x.title, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (g.movies.size > 1) Text("${g.movies.size} filmes", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    1 -> LazyVerticalGrid(
                        GridCells.Fixed(2), contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Button(onClick = { treeMode = "series"; treePick.launch(null) }) { Text("Importar pasta inteira") }
                        }
                        items(shows.sortedBy { it.name.lowercase() }) { sw ->
                            Column(Modifier.clickable { showSel = sw.name }) {
                                Cover(sw.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), lib.firstOrNull { it.show == sw.name }?.uri ?: "")
                                Text(sw.name, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${sw.seasons.size} temporada(s)", style = MaterialTheme.typography.bodySmall)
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
    if (dialog == "cast") DevicePicker({ castDev = it; dialog = ""; playing = selected }, { dialog = "" })
    delShow?.let { d ->
        AlertDialog(
            onDismissRequest = { delShow = null },
            confirmButton = { TextButton(onClick = { saveShows(shows - d); saveLib(lib.filter { it.show != d.name }); delShow = null; showSel = null; seasonSel = null }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { delShow = null }) { Text("Cancelar") } },
            title = { Text("Remover ${d.name}?") },
            text = { Text("Remove a série e as temporadas do app. Os arquivos continuam no celular.") }
        )
    }
}

@Composable
fun Cover(uri: String, mod: Modifier, video: String = "", fit: Boolean = false) {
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
    if (bmp != null) Image(bmp, null, mod, contentScale = if (fit) ContentScale.Fit else ContentScale.Crop, filterQuality = FilterQuality.High)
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
    onCover: () -> Unit, onBio: (String) -> Unit, onAuto: () -> Unit, onEps: () -> Unit, onPosters: () -> Unit, onDel: () -> Unit, onBack: () -> Unit
) {
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Column {
                TextButton(onClick = onBack) { Text("Voltar") }
                Cover(sh.cover, Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(12.dp)).clickable { onCover() })
                Spacer(Modifier.height(12.dp))
                Text(sh.name, style = MaterialTheme.typography.headlineSmall)
                Text(if (sh.bio.isEmpty()) "Sem descrição." else sh.bio, Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCover) { Text("Capa") }
                    OutlinedButton(onClick = { edit = true }) { Text("Descrição") }
                    OutlinedButton(onClick = onAuto) { Text("Buscar auto") }
                }
                OutlinedButton(onClick = onEps, modifier = Modifier.padding(top = 8.dp)) { Text("Sinopses dos episódios") }
                OutlinedButton(onClick = onPosters, modifier = Modifier.padding(top = 8.dp)) { Text("Pôsteres e estreia") }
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
        item { TextButton(onClick = onDel, modifier = Modifier.padding(top = 8.dp)) { Text("Remover série") } }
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
fun Detail(m: Item, onPlay: () -> Unit, onCover: () -> Unit, onSub: () -> Unit, onSave: (Item) -> Unit, onDel: () -> Unit, onAuto: () -> Unit, castName: String?, onCast: () -> Unit, onPosters: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("Voltar") }
        if (m.tab == 1) Thumb(m.uri, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay() })
        else Cover(m.cover, Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay() }, m.uri)
        Spacer(Modifier.height(12.dp))
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(if (m.bio.isEmpty()) "Sem descrição. Toque em Editar para escrever." else m.bio, Modifier.padding(vertical = 12.dp))
        Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("Assistir") }
        OutlinedButton(onClick = onCast, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (castName == null) "Transmitir para a TV" else "Transmitindo para $castName (toque para parar)")
        }
        if (m.tab == 0) OutlinedButton(onClick = { view = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Ver capa") }
        if (m.tab == 0) OutlinedButton(onClick = onPosters, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Pôsteres e estreia no Brasil") }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.tab == 0) OutlinedButton(onClick = onCover, modifier = Modifier.weight(1f)) { Text("Capa") }
            OutlinedButton(onClick = onSub, modifier = Modifier.weight(1f)) { Text(if (m.sub.isEmpty()) "Legenda" else "Legenda (ok)") }
            OutlinedButton(onClick = { edit = true }, modifier = Modifier.weight(1f)) { Text("Editar") }
        }
        if (m.tab == 0) OutlinedButton(onClick = onAuto, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Buscar capa e sinopse") }
        TextButton(onClick = onDel, modifier = Modifier.padding(top = 8.dp)) { Text("Remover da lista") }
    }
    if (view) CoverViewer(m) { view = false }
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
    var locked by remember { mutableStateOf(false) }
    var showUnlock by remember { mutableStateOf(false) }
    var ctrl by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1f) }
    var mode by remember { mutableIntStateOf(0) }
    var pv by remember { mutableStateOf<PlayerView?>(null) }
    val modes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajustar",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Preencher",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Esticar"
    )
    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    LaunchedEffect(showUnlock) { if (showUnlock) { delay(3000); showUnlock = false } }
    BackHandler(locked) { showUnlock = true }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    player = exo
                    keepScreenOn = true
                    setShowSubtitleButton(true)
                    setShowRewindButton(true)
                    setShowFastForwardButton(true)
                    setControllerShowTimeoutMs(3000)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> ctrl = v == android.view.View.VISIBLE })
                    pv = this
                }
            },
            update = { it.useController = !locked; it.resizeMode = modes[mode].first },
            modifier = Modifier.fillMaxSize()
        )
        if (!locked) {
            // Toque duplo nas laterais: voltar ou avançar 10 s. Toque simples mostra ou esconde os controles.
            Row(Modifier.fillMaxSize().padding(top = 64.dp, bottom = 110.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { exo.seekTo(maxOf(0L, exo.currentPosition - 10_000)) },
                        onTap = { pv?.let { v -> if (v.isControllerFullyVisible) v.hideController() else v.showController() } }
                    )
                })
                Spacer(Modifier.weight(1.2f))
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { exo.seekTo(exo.currentPosition + 10_000) },
                        onTap = { pv?.let { v -> if (v.isControllerFullyVisible) v.hideController() else v.showController() } }
                    )
                })
            }
            if (ctrl) Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayBtn("Bloquear") { locked = true; pv?.hideController() }
                OverlayBtn("Velocidade ${speed}x") {
                    speed = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                    exo.setPlaybackSpeed(speed)
                }
                OverlayBtn("Tela: ${modes[mode].second}") { mode = (mode + 1) % modes.size }
            }
        } else {
            // Bloqueado: o toque não faz nada. Toque na tela para mostrar o botão de desbloquear.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { showUnlock = true }) }, contentAlignment = Alignment.Center) {
                if (showUnlock) Button(onClick = { locked = false; showUnlock = false; pv?.showController() }) { Text("Desbloquear") }
            }
        }
    }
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
fun Player(m: Item, store: Store, act: FragmentActivity, dev: Dev?, onBack: () -> Unit, onStop: () -> Unit) {
    if (dev != null) CastRemote(m, store, dev, onBack, onStop) else LocalPlayer(m, store, act, onBack)
}

data class Dev(val name: String, val ctl: String, val rc: String = "")

fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
fun hms(s: Long): String = "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
fun parseHms(t: String?): Long {
    val p = (t ?: "").split(":")
    return if (p.size == 3) (p[0].toLongOrNull() ?: 0L) * 3600 + (p[1].toLongOrNull() ?: 0L) * 60 + (p[2].substringBefore('.').toLongOrNull() ?: 0L) else 0L
}
fun mimeFor(n: String) = when (n.substringAfterLast('.').lowercase()) {
    "mp4", "m4v" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "avi" -> "video/x-msvideo"
    "mov" -> "video/quicktime"
    else -> "video/mp4"
}
fun rawName(c: Context, u: Uri): String =
    c.contentResolver.query(u, null, null, null, null)?.use {
        if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
    } ?: (u.lastPathSegment ?: "video.mp4")

fun didl(title: String, url: String, type: String) =
    "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
    "<item id=\"0\" parentID=\"-1\" restricted=\"1\"><dc:title>${esc(title)}</dc:title><upnp:class>object.item.videoItem</upnp:class>" +
    "<res protocolInfo=\"http-get:*:$type:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\">${esc(url)}</res></item></DIDL-Lite>"

// Controle da TV por UPnP/DLNA (AVTransport), como o BubbleUPnP
fun dlnaSoap(ctl: String, action: String, args: String, svc: String = "AVTransport"): String {
    val body = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
        "<s:Body><u:$action xmlns:u=\"urn:schemas-upnp-org:service:$svc:1\"><InstanceID>0</InstanceID>$args</u:$action></s:Body></s:Envelope>"
    val cn = URL(ctl).openConnection() as HttpURLConnection
    cn.requestMethod = "POST"
    cn.doOutput = true
    cn.connectTimeout = 5000
    cn.readTimeout = 8000
    cn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
    cn.setRequestProperty("SOAPAction", "\"urn:schemas-upnp-org:service:$svc:1#$action\"")
    cn.outputStream.use { it.write(body.toByteArray()) }
    val code = cn.responseCode
    val txt = (if (code in 200..299) cn.inputStream else cn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    if (code !in 200..299) error("HTTP $code")
    return txt
}

// Procura TVs e caixas de som na rede (SSDP)
fun discover(c: Context): List<Dev> {
    val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wm.createMulticastLock("dlna")
    lock.setReferenceCounted(false)
    lock.acquire()
    val locs = LinkedHashSet<String>()
    try {
        val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n".toByteArray()
        val grp = InetAddress.getByName("239.255.255.250")
        val sk = DatagramSocket()
        sk.soTimeout = 500
        val end = System.currentTimeMillis() + 4000
        var last = 0L
        val buf = ByteArray(4096)
        while (System.currentTimeMillis() < end) {
            if (System.currentTimeMillis() - last > 1500) {
                sk.send(DatagramPacket(msg, msg.size, grp, 1900))
                last = System.currentTimeMillis()
            }
            try {
                val p = DatagramPacket(buf, buf.size)
                sk.receive(p)
                Regex("(?i)location:\\s*(\\S+)").find(String(p.data, 0, p.length, Charsets.UTF_8))?.groupValues?.get(1)?.let { locs.add(it) }
            } catch (e: SocketTimeoutException) { }
        }
        sk.close()
    } finally { lock.release() }
    val out = ArrayList<Dev>()
    for (l in locs) {
        runCatching {
            val cn = URL(l).openConnection() as HttpURLConnection
            cn.connectTimeout = 3000
            cn.readTimeout = 3000
            val xml = cn.inputStream.bufferedReader().use { it.readText() }
            val ctl = Regex("<service>.*?AVTransport.*?<controlURL>(.*?)</controlURL>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
            val name = Regex("<friendlyName>(.*?)</friendlyName>").find(xml)?.groupValues?.get(1) ?: "TV"
            if (ctl != null) {
                val full = URL(URL(l), ctl).toString()
                val rcRel = Regex("<service>.*?RenderingControl.*?<controlURL>(.*?)</controlURL>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
                val rc = if (rcRel != null) URL(URL(l), rcRel).toString() else ""
                if (out.none { it.ctl == full }) out += Dev(name, full, rc)
            }
        }
    }
    return out
}

@Composable
fun DevicePicker(onPick: (Dev) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var devs by remember { mutableStateOf<List<Dev>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        devs = withContext(Dispatchers.IO) { runCatching { discover(ctx) }.getOrDefault(emptyList()) }
        busy = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        title = { Text("Transmitir para") },
        text = {
            Column {
                if (busy) Text("Procurando TVs na rede...")
                else if (devs.isEmpty()) Text("Nenhuma TV encontrada. Confira se o celular e a TV estão no mesmo Wi-Fi e se a TV está ligada.")
                devs.forEach { d -> TextButton(onClick = { onPick(d) }) { Text(d.name) } }
            }
        }
    )
}

@Composable
fun CastRemote(m: Item, store: Store, dev: Dev, onBack: () -> Unit, onStop: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("Conectando à TV...") }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var isPlay by remember { mutableStateOf(true) }
    var vol by remember { mutableStateOf(30) }
    var muted by remember { mutableStateOf(false) }
    BackHandler { onBack() }

    fun send(action: String, args: String) {
        scope.launch(Dispatchers.IO) { runCatching { dlnaSoap(dev.ctl, action, args) } }
    }
    fun seek(t: Long) = send("Seek", "<Unit>REL_TIME</Unit><Target>${hms(t)}</Target>")
    fun setVol(v: Int) {
        val x = v.coerceIn(0, 100)
        vol = x
        if (dev.rc.isNotEmpty()) scope.launch(Dispatchers.IO) {
            runCatching { dlnaSoap(dev.rc, "SetVolume", "<Channel>Master</Channel><DesiredVolume>$x</DesiredVolume>", "RenderingControl") }
        }
    }
    fun toggleMute() {
        muted = !muted
        if (dev.rc.isNotEmpty()) scope.launch(Dispatchers.IO) {
            runCatching { dlnaSoap(dev.rc, "SetMute", "<Channel>Master</Channel><DesiredMute>${if (muted) 1 else 0}</DesiredMute>", "RenderingControl") }
        }
    }
    LaunchedEffect(dev.rc) {
        if (dev.rc.isNotEmpty()) {
            val r = withContext(Dispatchers.IO) { runCatching { dlnaSoap(dev.rc, "GetVolume", "<Channel>Master</Channel>", "RenderingControl") }.getOrNull() }
            Regex("<CurrentVolume>(\\d+)</CurrentVolume>").find(r ?: "")?.groupValues?.get(1)?.toIntOrNull()?.let { vol = it }
        }
    }

    LaunchedEffect(m.uri) {
        val u = Uri.parse(m.uri)
        val name = withContext(Dispatchers.IO) { runCatching { rawName(ctx, u) }.getOrDefault("video.mp4") }
        val url = withContext(Dispatchers.IO) { FileServer.url(ctx, u, name.substringAfterLast('.', "mp4")) }
        if (url == null) { msg = "Sem Wi-Fi. Conecte o celular na mesma rede da TV."; return@LaunchedEffect }
        val r = withContext(Dispatchers.IO) {
            runCatching {
                dlnaSoap(dev.ctl, "SetAVTransportURI", "<CurrentURI>${esc(url)}</CurrentURI><CurrentURIMetaData>${esc(didl(m.title, url, mimeFor(name)))}</CurrentURIMetaData>")
                Thread.sleep(600)
                dlnaSoap(dev.ctl, "Play", "<Speed>1</Speed>")
            }
        }
        if (r.isFailure) { msg = "A TV recusou o vídeo (${r.exceptionOrNull()?.message})"; return@LaunchedEffect }
        msg = "Transmitindo para ${dev.name}"
        val start = store.pos(m.uri) / 1000
        if (start > 5) {
            delay(2500)
            withContext(Dispatchers.IO) { runCatching { dlnaSoap(dev.ctl, "Seek", "<Unit>REL_TIME</Unit><Target>${hms(start)}</Target>") } }
        }
        while (true) {
            delay(1500)
            val info = withContext(Dispatchers.IO) { runCatching { dlnaSoap(dev.ctl, "GetPositionInfo", "") }.getOrNull() } ?: continue
            pos = parseHms(Regex("<RelTime>(.*?)</RelTime>").find(info)?.groupValues?.get(1))
            dur = parseHms(Regex("<TrackDuration>(.*?)</TrackDuration>").find(info)?.groupValues?.get(1))
            if (pos > 0) store.setPos(m.uri, pos * 1000)
        }
    }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(msg, Modifier.padding(vertical = 12.dp))
        Slider(value = pos.toFloat(), onValueChange = { pos = it.toLong() }, onValueChangeFinished = { seek(pos) }, valueRange = 0f..maxOf(dur, 1L).toFloat())
        Text("${hms(pos)} / ${hms(dur)}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            OutlinedButton(onClick = { seek(maxOf(0L, pos - 10)) }) { Text("-10 s") }
            Button(onClick = {
                isPlay = !isPlay
                if (isPlay) send("Play", "<Speed>1</Speed>") else send("Pause", "")
            }) { Text(if (isPlay) "Pausar" else "Continuar") }
            OutlinedButton(onClick = { seek(pos + 10) }) { Text("+10 s") }
        }
        if (dev.rc.isNotEmpty()) {
            Text("Volume da TV: $vol", Modifier.padding(top = 16.dp))
            Slider(value = vol.toFloat(), onValueChange = { vol = it.toInt() }, onValueChangeFinished = { setVol(vol) }, valueRange = 0f..100f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { setVol(vol - 5) }) { Text("Volume -") }
                OutlinedButton(onClick = { toggleMute() }) { Text(if (muted) "Tirar mudo" else "Mudo") }
                OutlinedButton(onClick = { setVol(vol + 5) }) { Text("Volume +") }
            }
        } else Text("Esta TV não permite controlar o volume pelo app.", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { Thread { runCatching { dlnaSoap(dev.ctl, "Stop", "") } }.start(); onStop() }) { Text("Parar transmissão") }
        TextButton(onClick = onBack) { Text("Voltar (a transmissão continua)") }
    }
}

@Composable
fun CoverViewer(m: Item, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { onClose() }) {
            Cover(m.cover, Modifier.fillMaxSize(), m.uri, true)
        }
    }
}

// Servidor local: a TV busca o vídeo no celular pelo Wi-Fi (com avançar/voltar)
object FileServer {
    private var ss: ServerSocket? = null
    private var cr: android.content.ContentResolver? = null
    private var cur: Uri? = null

    fun url(ctx: Context, u: Uri, ext: String): String? {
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
        return "http://$ip:${ss!!.localPort}/video.$ext"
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
        val type = mimeFor(req.split(" ").getOrNull(1) ?: "")
        val head = "HTTP/1.1 " + (if (m != null) "206 Partial Content" else "200 OK") + "\r\n" +
            "Content-Type: $type\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\n" +
            (if (m != null) "Content-Range: bytes $start-$end/$size\r\n" else "") +
            "transferMode.dlna.org: Streaming\r\ncontentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n" +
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

fun numIn(s: String): Int? = (Regex("(?i)s\\d{1,2}[ ._-]?e(\\d{1,3})").find(s)?.groupValues?.get(1)
    ?: Regex("(?i)\\be(\\d{1,3})\\b").find(s)?.groupValues?.get(1)
    ?: Regex("(?i)\\d{1,2}x(\\d{1,3})").find(s)?.groupValues?.get(1)
    ?: Regex("^\\s*(\\d{1,3})\\b").find(s)?.groupValues?.get(1))?.toIntOrNull()

// Sinopses dos episódios: devolve mapa (uri do episódio -> sinopse)
fun tmdbEpisodes(key: String, show: Show, eps: List<Item>): Map<String, String> {
    val r = getJson("https://api.themoviedb.org/3/search/tv?api_key=$key&language=pt-BR&query=${URLEncoder.encode(cleanTitle(show.name).first, "UTF-8")}").getJSONArray("results")
    if (r.length() == 0) return emptyMap()
    val id = r.getJSONObject(0).getInt("id")
    val out = HashMap<String, String>()
    for (season in show.seasons) {
        val sn = (Regex("(?i)(?:temporada|season|s)\\s*0*(\\d{1,2})").find(season)?.groupValues?.get(1)
            ?: Regex("(\\d{1,2})").find(season)?.groupValues?.get(1))?.toIntOrNull() ?: continue
        val js = runCatching { getJson("https://api.themoviedb.org/3/tv/$id/season/$sn?api_key=$key&language=pt-BR").getJSONArray("episodes") }.getOrNull() ?: continue
        val byNum = HashMap<Int, String>()
        for (i in 0 until js.length()) {
            val e = js.getJSONObject(i)
            byNum[e.getInt("episode_number")] = e.optString("overview")
        }
        eps.filter { it.season == season }.sortedBy { it.title }.forEachIndexed { idx, x ->
            val txt = byNum[numIn(x.title) ?: (idx + 1)]
            if (!txt.isNullOrEmpty()) out[x.uri] = txt
        }
    }
    return out
}

@Composable
fun OverlayBtn(t: String, onClick: () -> Unit) {
    Text(
        t,
        Modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
        color = Color.White
    )
}

// ---------- Coleções: Toy Story 1, 2, 3, 4, 5 ----------

data class Grp(val name: String, val movies: List<Pair<Int, Item>>)

fun romanToInt(r: String): Int {
    val v = mapOf('I' to 1, 'V' to 5, 'X' to 10)
    var t = 0
    for (i in r.indices) {
        val c = v[r[i]] ?: 0
        val nx = if (i + 1 < r.length) (v[r[i + 1]] ?: 0) else 0
        t += if (c < nx) -c else c
    }
    return t
}

// "Toy Story 2" vira ("Toy Story", 2); sem número vale 1
fun movieBase(t: String): Pair<String, Int> {
    val s = t.trim()
    val m = Regex("^(.+?)[\\s:._-]+(\\d{1,2}|[IVX]{1,4})$").find(s) ?: return s to 1
    val n = m.groupValues[2].toIntOrNull() ?: romanToInt(m.groupValues[2])
    return m.groupValues[1].trim() to n
}

// Filmes com o mesmo nome base viram uma coleção
fun groupMovies(movies: List<Item>): List<Grp> {
    val g = LinkedHashMap<String, MutableList<Pair<Int, Item>>>()
    val names = HashMap<String, String>()
    for (x in movies) {
        val (b, n) = movieBase(x.title)
        val k = b.lowercase()
        names.putIfAbsent(k, b)
        g.getOrPut(k) { ArrayList() }.add(n to x)
    }
    return g.map { (k, v) -> Grp(names[k] ?: k, v.sortedBy { it.first }) }
}

@Composable
fun GroupScreen(name: String, movies: List<Pair<Int, Item>>, onOpen: (Item) -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        TextButton(onClick = onBack) { Text("Voltar") }
        Text(name, style = MaterialTheme.typography.headlineSmall)
        Text("Escolha o filme", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            movies.forEach { (n, x) -> OutlinedButton(onClick = { onOpen(x) }) { Text("$n") } }
        }
        LazyVerticalGrid(
            GridCells.Fixed(2), modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movies) { (n, x) ->
                Column(Modifier.clickable { onOpen(x) }) {
                    Cover(x.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), x.uri)
                    Text("$n. ${x.title}", Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------- Transmissão com a tela apagada ----------

class CastService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val ctl = i?.getStringExtra("ctl") ?: ""
        if (i?.action == "STOP") {
            if (ctl.isNotEmpty()) Thread { runCatching { dlnaSoap(ctl, "Stop", "") } }.start()
            stopSelf()
            return START_NOT_STICKY
        }
        val name = i?.getStringExtra("name") ?: "TV"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("cast", "Transmissão", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CastService::class.java).setAction("STOP").putExtra("ctl", ctl),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "cast")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Transmitindo para $name")
            .setContentText("Você pode apagar a tela do celular.")
            .setContentIntent(open)
            .addAction(0, "Parar", stop)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(7, n)
        if (wake == null) {
            wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "filmes:cast").also { it.acquire() }
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifi = wm.createWifiLock(
                if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "filmes:cast"
            ).also { it.acquire() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { wake?.release() }
        runCatching { wifi?.release() }
        super.onDestroy()
    }
}

// ---------- Ordenação da grade de filmes ----------

fun sortGroups(g: List<Grp>, lib: List<Item>, mode: Int): List<Grp> {
    val col = java.text.Collator.getInstance(java.util.Locale("pt", "BR"))
    fun last(x: Grp) = x.movies.maxOf { lib.indexOf(it.second) }
    fun first(x: Grp) = x.movies.minOf { lib.indexOf(it.second) }
    return when (mode) {
        0 -> g.sortedWith { a, b -> col.compare(a.name, b.name) }
        1 -> g.sortedWith { a, b -> col.compare(b.name, a.name) }
        2 -> g.sortedByDescending { last(it) }
        else -> g.sortedBy { first(it) }
    }
}

// ---------- Pôsteres e data de estreia no Brasil (TMDB) ----------

data class Poster(val path: String, val lang: String)
data class PosterTarget(val title: String, val tv: Boolean, val fileKey: String, val onCover: (String) -> Unit)

fun langName(l: String) = when (l) { "pt" -> "Português"; "en" -> "Inglês"; "" -> "Sem texto"; else -> l }
fun brDate(d: String) = d.take(10).split("-").let { if (it.size == 3) "${it[2]}/${it[1]}/${it[0]}" else d }

fun tmdbId(key: String, raw: String, tv: Boolean): Int? {
    val (t, y) = cleanTitle(raw)
    if (t.isBlank()) return null
    val yp = if (y.isNotEmpty()) (if (tv) "&first_air_date_year=$y" else "&year=$y") else ""
    val r = getJson("https://api.themoviedb.org/3/search/${if (tv) "tv" else "movie"}?api_key=$key&language=pt-BR&query=${URLEncoder.encode(t, "UTF-8")}$yp").getJSONArray("results")
    return if (r.length() == 0) null else r.getJSONObject(0).getInt("id")
}

fun tmdbBrInfo(key: String, id: Int, tv: Boolean): String {
    val none = "Sem data de estreia no Brasil no TMDB."
    if (tv) {
        val d = getJson("https://api.themoviedb.org/3/tv/$id?api_key=$key&language=pt-BR").optString("first_air_date")
        val cr = runCatching { getJson("https://api.themoviedb.org/3/tv/$id/content_ratings?api_key=$key").getJSONArray("results") }.getOrNull()
        var rating = ""
        if (cr != null) for (i in 0 until cr.length()) if (cr.getJSONObject(i).optString("iso_3166_1") == "BR") rating = cr.getJSONObject(i).optString("rating")
        if (d.isEmpty()) return none
        return "Estreia da série: ${brDate(d)}" + (if (rating.isNotEmpty()) "  |  Classificação: $rating" else "")
    }
    val r = getJson("https://api.themoviedb.org/3/movie/$id/release_dates?api_key=$key").getJSONArray("results")
    for (i in 0 until r.length()) {
        val c = r.getJSONObject(i)
        if (c.optString("iso_3166_1") != "BR") continue
        val rd = c.getJSONArray("release_dates")
        var best: JSONObject? = null
        for (k in 0 until rd.length()) {
            val o = rd.getJSONObject(k)
            val b = best
            if (b == null || (o.optInt("type") == 3 && b.optInt("type") != 3)) best = o
        }
        val b = best ?: continue
        val cert = (0 until rd.length()).map { rd.getJSONObject(it).optString("certification") }.firstOrNull { it.isNotEmpty() } ?: ""
        return "Estreia no Brasil: ${brDate(b.optString("release_date"))}" + (if (cert.isNotEmpty()) "  |  Classificação: $cert" else "")
    }
    return none
}

// Pôsteres do título: os em português vêm primeiro
fun tmdbImages(key: String, id: Int, tv: Boolean): List<Poster> {
    val j = getJson("https://api.themoviedb.org/3/${if (tv) "tv" else "movie"}/$id/images?api_key=$key&include_image_language=pt,en,null")
    val a = j.optJSONArray("posters") ?: return emptyList()
    val l = (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Poster(o.getString("file_path"), o.optString("iso_639_1").let { x -> if (x == "null") "" else x })
    }
    return l.sortedBy { when (it.lang) { "pt" -> 0; "en" -> 1; else -> 2 } }
}

fun downloadPoster(c: Context, fileKey: String, path: String): File {
    val dir = File(c.filesDir, "posters")
    dir.mkdirs()
    val f = File(dir, "${fileKey}_${System.nanoTime()}.jpg")
    URL("https://image.tmdb.org/t/p/original$path").openStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
    return f
}

fun savedPosters(c: Context, fileKey: String): List<File> =
    File(c.filesDir, "posters").listFiles { f -> f.name.startsWith(fileKey + "_") }?.sortedBy { it.name } ?: emptyList()

fun saveToGallery(c: Context, f: File): Boolean = runCatching {
    val v = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Meus Filmes")
    }
    val u = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
    c.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
    true
}.getOrDefault(false)

@Composable
fun UrlThumb(url: String, mod: Modifier) {
    var bmp by remember(url) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isNotEmpty()) bmp = withContext(Dispatchers.IO) {
            runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) Image(b, null, mod, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
fun PostersScreen(key: String, t: PosterTarget, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(if (key.isEmpty()) "Cole a chave do TMDB na aba Ajustes." else "Buscando...") }
    var posters by remember { mutableStateOf<List<Poster>>(emptyList()) }
    var saved by remember { mutableStateOf(savedPosters(ctx, t.fileKey)) }
    var pick by remember { mutableStateOf<Poster?>(null) }
    var pickSaved by remember { mutableStateOf<File?>(null) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()
    BackHandler { onBack() }
    LaunchedEffect(key) {
        if (key.isEmpty()) return@LaunchedEffect
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val id = tmdbId(key, t.title, t.tv) ?: error("sem resultado")
                Pair(tmdbBrInfo(key, id, t.tv), tmdbImages(key, id, t.tv))
            }
        }
        r.onSuccess { info = it.first; posters = it.second }
        r.onFailure { info = "Não encontrei esse título no TMDB, ou a chave está inválida. Corrija o título em Editar e tente de novo." }
    }
    val full = GridItemSpan(1)
    LazyVerticalGrid(
        GridCells.Fixed(2), contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                TextButton(onClick = onBack) { Text("Voltar") }
                Text(t.title, style = MaterialTheme.typography.headlineSmall)
                Text(info, Modifier.padding(vertical = 8.dp))
            }
        }
        if (saved.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Pôsteres salvos", style = MaterialTheme.typography.titleMedium) }
        items(saved) { f ->
            Cover(Uri.fromFile(f).toString(), Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).clickable { pickSaved = f })
        }
        if (posters.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Pôsteres disponíveis (português primeiro)", style = MaterialTheme.typography.titleMedium) }
        items(posters) { p ->
            Column(Modifier.clickable { pick = p }) {
                UrlThumb("https://image.tmdb.org/t/p/w342${p.path}", Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)))
                Text(langName(p.lang), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    pick?.let { p ->
        AlertDialog(
            onDismissRequest = { pick = null },
            confirmButton = {
                TextButton(onClick = {
                    pick = null
                    scope.launch {
                        toast("Baixando...")
                        val r = withContext(Dispatchers.IO) { runCatching { downloadPoster(ctx, t.fileKey, p.path) } }
                        if (r.isSuccess) { saved = savedPosters(ctx, t.fileKey); toast("Pôster salvo em Pôsteres salvos") } else toast("Erro ao baixar")
                    }
                }) { Text("Baixar") }
            },
            dismissButton = { TextButton(onClick = { pick = null }) { Text("Cancelar") } },
            title = { Text("Pôster (${langName(p.lang)})") },
            text = { UrlThumb("https://image.tmdb.org/t/p/w500${p.path}", Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(12.dp))) }
        )
    }
    pickSaved?.let { f ->
        AlertDialog(
            onDismissRequest = { pickSaved = null },
            confirmButton = { TextButton(onClick = { pickSaved = null }) { Text("Fechar") } },
            title = { Text("Pôster salvo") },
            text = {
                Column {
                    Cover(Uri.fromFile(f).toString(), Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp)))
                    TextButton(onClick = {
                        val nf = File(ctx.filesDir, "cv_${System.nanoTime()}.jpg")
                        f.copyTo(nf)
                        t.onCover(Uri.fromFile(nf).toString())
                        pickSaved = null
                        toast("Capa trocada")
                    }) { Text("Usar como capa") }
                    TextButton(onClick = {
                        toast(if (saveToGallery(ctx, f)) "Salvo na galeria (Pictures/Meus Filmes)" else "Não consegui salvar na galeria")
                    }) { Text("Salvar na galeria") }
                    TextButton(onClick = {
                        f.delete()
                        saved = savedPosters(ctx, t.fileKey)
                        pickSaved = null
                    }) { Text("Remover") }
                }
            }
        )
    }
}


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
import android.net.wifi.WifiManager
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import kotlinx.coroutines.delay
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.ContextCompat
import androidx.media3.ui.AspectRatioFrameLayout
import android.content.ContentValues
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

// tab: 0 = Filme, 1 = Episódio (pertence a show + season)
data class Item(val uri: String, val title: String, val tab: Int, val cover: String = "", val bio: String = "", val sub: String = "", val show: String = "", val season: String = "")
data class Show(val name: String, val cover: String = "", val bio: String = "", val seasons: List<String> = emptyList())
data class Rel(val v: String, val entrou: List<String>, val saiu: List<String>)

// Para cada atualização nova, adicione uma entrada NO TOPO desta lista
val releases = listOf(
    Rel("Versão 14", listOf("Grade de filmes com busca e ordenação (A a Z, Z a A, mais recentes, mais antigos)", "Pôsteres com data de estreia no Brasil, para baixar e guardar em Pôsteres salvos"), listOf()),
    Rel("Versão 13", listOf("Player: cadeado que bloqueia o toque, velocidade, formato da tela e toque duplo para voltar ou avançar 10 s", "Transmissão para a TV com a tela do celular apagada", "Volume da TV pelo app", "Filmes em coleção: escolha entre as partes 1, 2, 3, 4 e 5"), listOf()),
    Rel("Versão 12", listOf(), listOf("Aba Descobrir e lista Quero ver")),
    Rel("Versão 11", listOf("Sinopses dos episódios das séries (TMDB)", "Aba Descobrir: pesquisar filmes e séries, lista Quero ver e onde assistir no Brasil"), listOf()),
    Rel("Versão 10", listOf("Transmissão para a TV por DLNA, como o BubbleUPnP", "Séries em grade com capas grandes", "Botão Ver capa na página do filme"), listOf("Transmissão por Chromecast")),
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
    var sort: Int
        get() = p.getInt("sort", 0)
        set(v) { p.edit().putInt("sort", v).apply() }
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
    var castDev by remember { mutableStateOf<Dev?>(null) }
    var groupSel by remember { mutableStateOf<String?>(null) }
    var pstr by remember { mutableStateOf<PosterTarget?>(null) }
    var sortMode by remember { mutableIntStateOf(store.sort) }
    var query by remember { mutableStateOf("") }
    val sortNames = listOf("A a Z", "Z a A", "Mais recentes", "Mais antigos")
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

    fun autoEpisodes(sh: Show) {
        if (store.tmdb.isEmpty()) { toast("Cole a chave do TMDB em Ajustes"); return }
        scope.launch {
            toast("Buscando sinopses...")
            val r = withContext(Dispatchers.IO) { runCatching { tmdbEpisodes(store.tmdb, sh, lib.filter { it.show == sh.name }) } }
            val m = r.getOrNull()
            if (m == null) toast("Erro de rede ou chave inválida")
            else {
                saveLib(lib.map { x -> if (x.show == sh.name && x.bio.isEmpty() && m.containsKey(x.uri)) x.copy(bio = m[x.uri] ?: "") else x })
                toast("Sinopses carregadas: ${m.size}")
            }
        }
    }

    // Pede permissão de notificação (Android 13+) para o aviso da transmissão
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    // Serviço em primeiro plano: mantém a transmissão com a tela apagada
    LaunchedEffect(castDev) {
        val d = castDev
        val si = Intent(ctx, CastService::class.java)
        if (d != null) ContextCompat.startForegroundService(ctx, si.putExtra("name", d.name).putExtra("ctl", d.ctl)) else ctx.stopService(si)
    }

    val cur = playing
    val pt = pstr
    val sel = selected
    val sh = shows.find { it.name == showSel }
    val gs = groupSel?.let { k -> groupMovies(lib.filter { it.tab == 0 }).firstOrNull { it.name.lowercase() == k } }
    val se = seasonSel
    when {
        cur != null -> Player(cur, store, act, castDev, { playing = null }, { castDev = null; playing = null })
        pt != null -> PostersScreen(store.tmdb, pt) { pstr = null }
        sel != null -> Detail(
            sel,
            onPlay = { playing = sel },
            onCover = { onCover = { c -> upd(sel, sel.copy(cover = c)) }; coverPick.launch(arrayOf("image/*")) },
            onSub = { subPick.launch(arrayOf("*/*")) },
            onSave = { upd(sel, it) },
            onAuto = { autoMovie(sel) },
            castName = castDev?.name,
            onPosters = { pstr = PosterTarget(sel.title, false, "m" + Math.abs(sel.uri.hashCode())) { c -> upd(sel, sel.copy(cover = c)) } },
            onCast = { if (castDev == null) { askNotif(); dialog = "cast" } else castDev = null },
            onDel = { saveLib(lib.filter { !(it.uri == sel.uri && it.show == sel.show && it.season == sel.season) }); selected = null },
            onBack = { selected = null }
        )
        gs != null -> GroupScreen(gs.name, gs.movies, { selected = it }, { groupSel = null })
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
            onEps = { autoEpisodes(sh) },
            onPosters = { pstr = PosterTarget(sh.name, true, "s" + Math.abs(sh.name.hashCode())) { c -> updShow(sh, sh.copy(cover = c)) } },
            onDel = { delShow = sh },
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
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Buscar filme") }, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { sortMode = (sortMode + 1) % sortNames.size; store.sort = sortMode }, modifier = Modifier.padding(start = 8.dp)) {
                                    Text(sortNames[sortMode])
                                }
                            }
                        }
                        items(sortGroups(groupMovies(lib.filter { it.tab == 0 && it.title.contains(query, true) }), lib, sortMode)) { g ->
                            val x = g.movies.first().second
                            Column(Modifier.clickable { if (g.movies.size > 1) groupSel = g.name.lowercase() else selected = x }) {
                                Cover(x.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), x.uri)
                                Text(if (g.movies.size > 1) g.name else x.title, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (g.movies.size > 1) Text("${g.movies.size} filmes", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    1 -> LazyVerticalGrid(
                        GridCells.Fixed(2), contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Button(onClick = { treeMode = "series"; treePick.launch(null) }) { Text("Importar pasta inteira") }
                        }
                        items(shows.sortedBy { it.name.lowercase() }) { sw ->
                            Column(Modifier.clickable { showSel = sw.name }) {
                                Cover(sw.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), lib.firstOrNull { it.show == sw.name }?.uri ?: "")
                                Text(sw.name, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${sw.seasons.size} temporada(s)", style = MaterialTheme.typography.bodySmall)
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
    if (dialog == "cast") DevicePicker({ castDev = it; dialog = ""; playing = selected }, { dialog = "" })
    delShow?.let { d ->
        AlertDialog(
            onDismissRequest = { delShow = null },
            confirmButton = { TextButton(onClick = { saveShows(shows - d); saveLib(lib.filter { it.show != d.name }); delShow = null; showSel = null; seasonSel = null }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { delShow = null }) { Text("Cancelar") } },
            title = { Text("Remover ${d.name}?") },
            text = { Text("Remove a série e as temporadas do app. Os arquivos continuam no celular.") }
        )
    }
}

@Composable
fun Cover(uri: String, mod: Modifier, video: String = "", fit: Boolean = false) {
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
    if (bmp != null) Image(bmp, null, mod, contentScale = if (fit) ContentScale.Fit else ContentScale.Crop, filterQuality = FilterQuality.High)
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
    onCover: () -> Unit, onBio: (String) -> Unit, onAuto: () -> Unit, onEps: () -> Unit, onPosters: () -> Unit, onDel: () -> Unit, onBack: () -> Unit
) {
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Column {
                TextButton(onClick = onBack) { Text("Voltar") }
                Cover(sh.cover, Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(12.dp)).clickable { onCover() })
                Spacer(Modifier.height(12.dp))
                Text(sh.name, style = MaterialTheme.typography.headlineSmall)
                Text(if (sh.bio.isEmpty()) "Sem descrição." else sh.bio, Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCover) { Text("Capa") }
                    OutlinedButton(onClick = { edit = true }) { Text("Descrição") }
                    OutlinedButton(onClick = onAuto) { Text("Buscar auto") }
                }
                OutlinedButton(onClick = onEps, modifier = Modifier.padding(top = 8.dp)) { Text("Sinopses dos episódios") }
                OutlinedButton(onClick = onPosters, modifier = Modifier.padding(top = 8.dp)) { Text("Pôsteres e estreia") }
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
        item { TextButton(onClick = onDel, modifier = Modifier.padding(top = 8.dp)) { Text("Remover série") } }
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
fun Detail(m: Item, onPlay: () -> Unit, onCover: () -> Unit, onSub: () -> Unit, onSave: (Item) -> Unit, onDel: () -> Unit, onAuto: () -> Unit, castName: String?, onCast: () -> Unit, onPosters: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("Voltar") }
        if (m.tab == 1) Thumb(m.uri, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay() })
        else Cover(m.cover, Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay() }, m.uri)
        Spacer(Modifier.height(12.dp))
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(if (m.bio.isEmpty()) "Sem descrição. Toque em Editar para escrever." else m.bio, Modifier.padding(vertical = 12.dp))
        Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("Assistir") }
        OutlinedButton(onClick = onCast, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (castName == null) "Transmitir para a TV" else "Transmitindo para $castName (toque para parar)")
        }
        if (m.tab == 0) OutlinedButton(onClick = { view = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Ver capa") }
        if (m.tab == 0) OutlinedButton(onClick = onPosters, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Pôsteres e estreia no Brasil") }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.tab == 0) OutlinedButton(onClick = onCover, modifier = Modifier.weight(1f)) { Text("Capa") }
            OutlinedButton(onClick = onSub, modifier = Modifier.weight(1f)) { Text(if (m.sub.isEmpty()) "Legenda" else "Legenda (ok)") }
            OutlinedButton(onClick = { edit = true }, modifier = Modifier.weight(1f)) { Text("Editar") }
        }
        if (m.tab == 0) OutlinedButton(onClick = onAuto, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Buscar capa e sinopse") }
        TextButton(onClick = onDel, modifier = Modifier.padding(top = 8.dp)) { Text("Remover da lista") }
    }
    if (view) CoverViewer(m) { view = false }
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
    var locked by remember { mutableStateOf(false) }
    var showUnlock by remember { mutableStateOf(false) }
    var ctrl by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1f) }
    var mode by remember { mutableIntStateOf(0) }
    var pv by remember { mutableStateOf<PlayerView?>(null) }
    val modes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Ajustar",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Preencher",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Esticar"
    )
    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    LaunchedEffect(showUnlock) { if (showUnlock) { delay(3000); showUnlock = false } }
    BackHandler(locked) { showUnlock = true }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    player = exo
                    keepScreenOn = true
                    setShowSubtitleButton(true)
                    setShowRewindButton(true)
                    setShowFastForwardButton(true)
                    setControllerShowTimeoutMs(3000)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> ctrl = v == android.view.View.VISIBLE })
                    pv = this
                }
            },
            update = { it.useController = !locked; it.resizeMode = modes[mode].first },
            modifier = Modifier.fillMaxSize()
        )
        if (!locked) {
            // Toque duplo nas laterais: voltar ou avançar 10 s. Toque simples mostra ou esconde os controles.
            Row(Modifier.fillMaxSize().padding(top = 64.dp, bottom = 110.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { exo.seekTo(maxOf(0L, exo.currentPosition - 10_000)) },
                        onTap = { pv?.let { v -> if (v.isControllerFullyVisible) v.hideController() else v.showController() } }
                    )
                })
                Spacer(Modifier.weight(1.2f))
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { exo.seekTo(exo.currentPosition + 10_000) },
                        onTap = { pv?.let { v -> if (v.isControllerFullyVisible) v.hideController() else v.showController() } }
                    )
                })
            }
            if (ctrl) Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayBtn("Bloquear") { locked = true; pv?.hideController() }
                OverlayBtn("Velocidade ${speed}x") {
                    speed = speeds[(speeds.indexOf(speed) + 1) % speeds.size]
                    exo.setPlaybackSpeed(speed)
                }
                OverlayBtn("Tela: ${modes[mode].second}") { mode = (mode + 1) % modes.size }
            }
        } else {
            // Bloqueado: o toque não faz nada. Toque na tela para mostrar o botão de desbloquear.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { showUnlock = true }) }, contentAlignment = Alignment.Center) {
                if (showUnlock) Button(onClick = { locked = false; showUnlock = false; pv?.showController() }) { Text("Desbloquear") }
            }
        }
    }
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
fun Player(m: Item, store: Store, act: FragmentActivity, dev: Dev?, onBack: () -> Unit, onStop: () -> Unit) {
    if (dev != null) CastRemote(m, store, dev, onBack, onStop) else LocalPlayer(m, store, act, onBack)
}

data class Dev(val name: String, val ctl: String, val rc: String = "")

fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
fun hms(s: Long): String = "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
fun parseHms(t: String?): Long {
    val p = (t ?: "").split(":")
    return if (p.size == 3) (p[0].toLongOrNull() ?: 0L) * 3600 + (p[1].toLongOrNull() ?: 0L) * 60 + (p[2].substringBefore('.').toLongOrNull() ?: 0L) else 0L
}
fun mimeFor(n: String) = when (n.substringAfterLast('.').lowercase()) {
    "mp4", "m4v" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "avi" -> "video/x-msvideo"
    "mov" -> "video/quicktime"
    else -> "video/mp4"
}
fun rawName(c: Context, u: Uri): String =
    c.contentResolver.query(u, null, null, null, null)?.use {
        if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
    } ?: (u.lastPathSegment ?: "video.mp4")

fun didl(title: String, url: String, type: String) =
    "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
    "<item id=\"0\" parentID=\"-1\" restricted=\"1\"><dc:title>${esc(title)}</dc:title><upnp:class>object.item.videoItem</upnp:class>" +
    "<res protocolInfo=\"http-get:*:$type:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\">${esc(url)}</res></item></DIDL-Lite>"

// Controle da TV por UPnP/DLNA (AVTransport), como o BubbleUPnP
fun dlnaSoap(ctl: String, action: String, args: String, svc: String = "AVTransport"): String {
    val body = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
        "<s:Body><u:$action xmlns:u=\"urn:schemas-upnp-org:service:$svc:1\"><InstanceID>0</InstanceID>$args</u:$action></s:Body></s:Envelope>"
    val cn = URL(ctl).openConnection() as HttpURLConnection
    cn.requestMethod = "POST"
    cn.doOutput = true
    cn.connectTimeout = 5000
    cn.readTimeout = 8000
    cn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
    cn.setRequestProperty("SOAPAction", "\"urn:schemas-upnp-org:service:$svc:1#$action\"")
    cn.outputStream.use { it.write(body.toByteArray()) }
    val code = cn.responseCode
    val txt = (if (code in 200..299) cn.inputStream else cn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    if (code !in 200..299) error("HTTP $code")
    return txt
}

// Procura TVs e caixas de som na rede (SSDP)
fun discover(c: Context): List<Dev> {
    val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wm.createMulticastLock("dlna")
    lock.setReferenceCounted(false)
    lock.acquire()
    val locs = LinkedHashSet<String>()
    try {
        val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n".toByteArray()
        val grp = InetAddress.getByName("239.255.255.250")
        val sk = DatagramSocket()
        sk.soTimeout = 500
        val end = System.currentTimeMillis() + 4000
        var last = 0L
        val buf = ByteArray(4096)
        while (System.currentTimeMillis() < end) {
            if (System.currentTimeMillis() - last > 1500) {
                sk.send(DatagramPacket(msg, msg.size, grp, 1900))
                last = System.currentTimeMillis()
            }
            try {
                val p = DatagramPacket(buf, buf.size)
                sk.receive(p)
                Regex("(?i)location:\\s*(\\S+)").find(String(p.data, 0, p.length, Charsets.UTF_8))?.groupValues?.get(1)?.let { locs.add(it) }
            } catch (e: SocketTimeoutException) { }
        }
        sk.close()
    } finally { lock.release() }
    val out = ArrayList<Dev>()
    for (l in locs) {
        runCatching {
            val cn = URL(l).openConnection() as HttpURLConnection
            cn.connectTimeout = 3000
            cn.readTimeout = 3000
            val xml = cn.inputStream.bufferedReader().use { it.readText() }
            val ctl = Regex("<service>.*?AVTransport.*?<controlURL>(.*?)</controlURL>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
            val name = Regex("<friendlyName>(.*?)</friendlyName>").find(xml)?.groupValues?.get(1) ?: "TV"
            if (ctl != null) {
                val full = URL(URL(l), ctl).toString()
                val rcRel = Regex("<service>.*?RenderingControl.*?<controlURL>(.*?)</controlURL>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
                val rc = if (rcRel != null) URL(URL(l), rcRel).toString() else ""
                if (out.none { it.ctl == full }) out += Dev(name, full, rc)
            }
        }
    }
    return out
}

@Composable
fun DevicePicker(onPick: (Dev) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var devs by remember { mutableStateOf<List<Dev>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        devs = withContext(Dispatchers.IO) { runCatching { discover(ctx) }.getOrDefault(emptyList()) }
        busy = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        title = { Text("Transmitir para") },
        text = {
            Column {
                if (busy) Text("Procurando TVs na rede...")
                else if (devs.isEmpty()) Text("Nenhuma TV encontrada. Confira se o celular e a TV estão no mesmo Wi-Fi e se a TV está ligada.")
                devs.forEach { d -> TextButton(onClick = { onPick(d) }) { Text(d.name) } }
            }
        }
    )
}

@Composable
fun CastRemote(m: Item, store: Store, dev: Dev, onBack: () -> Unit, onStop: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("Conectando à TV...") }
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var isPlay by remember { mutableStateOf(true) }
    var vol by remember { mutableStateOf(30) }
    var muted by remember { mutableStateOf(false) }
    BackHandler { onBack() }

    fun send(action: String, args: String) {
        scope.launch(Dispatchers.IO) { runCatching { dlnaSoap(dev.ctl, action, args) } }
    }
    fun seek(t: Long) = send("Seek", "<Unit>REL_TIME</Unit><Target>${hms(t)}</Target>")
    fun setVol(v: Int) {
        val x = v.coerceIn(0, 100)
        vol = x
        if (dev.rc.isNotEmpty()) scope.launch(Dispatchers.IO) {
            runCatching { dlnaSoap(dev.rc, "SetVolume", "<Channel>Master</Channel><DesiredVolume>$x</DesiredVolume>", "RenderingControl") }
        }
    }
    fun toggleMute() {
        muted = !muted
        if (dev.rc.isNotEmpty()) scope.launch(Dispatchers.IO) {
            runCatching { dlnaSoap(dev.rc, "SetMute", "<Channel>Master</Channel><DesiredMute>${if (muted) 1 else 0}</DesiredMute>", "RenderingControl") }
        }
    }
    LaunchedEffect(dev.rc) {
        if (dev.rc.isNotEmpty()) {
            val r = withContext(Dispatchers.IO) { runCatching { dlnaSoap(dev.rc, "GetVolume", "<Channel>Master</Channel>", "RenderingControl") }.getOrNull() }
            Regex("<CurrentVolume>(\\d+)</CurrentVolume>").find(r ?: "")?.groupValues?.get(1)?.toIntOrNull()?.let { vol = it }
        }
    }

    LaunchedEffect(m.uri) {
        val u = Uri.parse(m.uri)
        val name = withContext(Dispatchers.IO) { runCatching { rawName(ctx, u) }.getOrDefault("video.mp4") }
        val url = withContext(Dispatchers.IO) { FileServer.url(ctx, u, name.substringAfterLast('.', "mp4")) }
        if (url == null) { msg = "Sem Wi-Fi. Conecte o celular na mesma rede da TV."; return@LaunchedEffect }
        val r = withContext(Dispatchers.IO) {
            runCatching {
                dlnaSoap(dev.ctl, "SetAVTransportURI", "<CurrentURI>${esc(url)}</CurrentURI><CurrentURIMetaData>${esc(didl(m.title, url, mimeFor(name)))}</CurrentURIMetaData>")
                Thread.sleep(600)
                dlnaSoap(dev.ctl, "Play", "<Speed>1</Speed>")
            }
        }
        if (r.isFailure) { msg = "A TV recusou o vídeo (${r.exceptionOrNull()?.message})"; return@LaunchedEffect }
        msg = "Transmitindo para ${dev.name}"
        val start = store.pos(m.uri) / 1000
        if (start > 5) {
            delay(2500)
            withContext(Dispatchers.IO) { runCatching { dlnaSoap(dev.ctl, "Seek", "<Unit>REL_TIME</Unit><Target>${hms(start)}</Target>") } }
        }
        while (true) {
            delay(1500)
            val info = withContext(Dispatchers.IO) { runCatching { dlnaSoap(dev.ctl, "GetPositionInfo", "") }.getOrNull() } ?: continue
            pos = parseHms(Regex("<RelTime>(.*?)</RelTime>").find(info)?.groupValues?.get(1))
            dur = parseHms(Regex("<TrackDuration>(.*?)</TrackDuration>").find(info)?.groupValues?.get(1))
            if (pos > 0) store.setPos(m.uri, pos * 1000)
        }
    }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(msg, Modifier.padding(vertical = 12.dp))
        Slider(value = pos.toFloat(), onValueChange = { pos = it.toLong() }, onValueChangeFinished = { seek(pos) }, valueRange = 0f..maxOf(dur, 1L).toFloat())
        Text("${hms(pos)} / ${hms(dur)}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            OutlinedButton(onClick = { seek(maxOf(0L, pos - 10)) }) { Text("-10 s") }
            Button(onClick = {
                isPlay = !isPlay
                if (isPlay) send("Play", "<Speed>1</Speed>") else send("Pause", "")
            }) { Text(if (isPlay) "Pausar" else "Continuar") }
            OutlinedButton(onClick = { seek(pos + 10) }) { Text("+10 s") }
        }
        if (dev.rc.isNotEmpty()) {
            Text("Volume da TV: $vol", Modifier.padding(top = 16.dp))
            Slider(value = vol.toFloat(), onValueChange = { vol = it.toInt() }, onValueChangeFinished = { setVol(vol) }, valueRange = 0f..100f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { setVol(vol - 5) }) { Text("Volume -") }
                OutlinedButton(onClick = { toggleMute() }) { Text(if (muted) "Tirar mudo" else "Mudo") }
                OutlinedButton(onClick = { setVol(vol + 5) }) { Text("Volume +") }
            }
        } else Text("Esta TV não permite controlar o volume pelo app.", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { Thread { runCatching { dlnaSoap(dev.ctl, "Stop", "") } }.start(); onStop() }) { Text("Parar transmissão") }
        TextButton(onClick = onBack) { Text("Voltar (a transmissão continua)") }
    }
}

@Composable
fun CoverViewer(m: Item, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { onClose() }) {
            Cover(m.cover, Modifier.fillMaxSize(), m.uri, true)
        }
    }
}

// Servidor local: a TV busca o vídeo no celular pelo Wi-Fi (com avançar/voltar)
object FileServer {
    private var ss: ServerSocket? = null
    private var cr: android.content.ContentResolver? = null
    private var cur: Uri? = null

    fun url(ctx: Context, u: Uri, ext: String): String? {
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
        return "http://$ip:${ss!!.localPort}/video.$ext"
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
        val type = mimeFor(req.split(" ").getOrNull(1) ?: "")
        val head = "HTTP/1.1 " + (if (m != null) "206 Partial Content" else "200 OK") + "\r\n" +
            "Content-Type: $type\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\n" +
            (if (m != null) "Content-Range: bytes $start-$end/$size\r\n" else "") +
            "transferMode.dlna.org: Streaming\r\ncontentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n" +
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

fun numIn(s: String): Int? = (Regex("(?i)s\\d{1,2}[ ._-]?e(\\d{1,3})").find(s)?.groupValues?.get(1)
    ?: Regex("(?i)\\be(\\d{1,3})\\b").find(s)?.groupValues?.get(1)
    ?: Regex("(?i)\\d{1,2}x(\\d{1,3})").find(s)?.groupValues?.get(1)
    ?: Regex("^\\s*(\\d{1,3})\\b").find(s)?.groupValues?.get(1))?.toIntOrNull()

// Sinopses dos episódios: devolve mapa (uri do episódio -> sinopse)
fun tmdbEpisodes(key: String, show: Show, eps: List<Item>): Map<String, String> {
    val r = getJson("https://api.themoviedb.org/3/search/tv?api_key=$key&language=pt-BR&query=${URLEncoder.encode(cleanTitle(show.name).first, "UTF-8")}").getJSONArray("results")
    if (r.length() == 0) return emptyMap()
    val id = r.getJSONObject(0).getInt("id")
    val out = HashMap<String, String>()
    for (season in show.seasons) {
        val sn = (Regex("(?i)(?:temporada|season|s)\\s*0*(\\d{1,2})").find(season)?.groupValues?.get(1)
            ?: Regex("(\\d{1,2})").find(season)?.groupValues?.get(1))?.toIntOrNull() ?: continue
        val js = runCatching { getJson("https://api.themoviedb.org/3/tv/$id/season/$sn?api_key=$key&language=pt-BR").getJSONArray("episodes") }.getOrNull() ?: continue
        val byNum = HashMap<Int, String>()
        for (i in 0 until js.length()) {
            val e = js.getJSONObject(i)
            byNum[e.getInt("episode_number")] = e.optString("overview")
        }
        eps.filter { it.season == season }.sortedBy { it.title }.forEachIndexed { idx, x ->
            val txt = byNum[numIn(x.title) ?: (idx + 1)]
            if (!txt.isNullOrEmpty()) out[x.uri] = txt
        }
    }
    return out
}

@Composable
fun OverlayBtn(t: String, onClick: () -> Unit) {
    Text(
        t,
        Modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
        color = Color.White
    )
}

// ---------- Coleções: Toy Story 1, 2, 3, 4, 5 ----------

data class Grp(val name: String, val movies: List<Pair<Int, Item>>)

fun romanToInt(r: String): Int {
    val v = mapOf('I' to 1, 'V' to 5, 'X' to 10)
    var t = 0
    for (i in r.indices) {
        val c = v[r[i]] ?: 0
        val nx = if (i + 1 < r.length) (v[r[i + 1]] ?: 0) else 0
        t += if (c < nx) -c else c
    }
    return t
}

// "Toy Story 2" vira ("Toy Story", 2); sem número vale 1
fun movieBase(t: String): Pair<String, Int> {
    val s = t.trim()
    val m = Regex("^(.+?)[\\s:._-]+(\\d{1,2}|[IVX]{1,4})$").find(s) ?: return s to 1
    val n = m.groupValues[2].toIntOrNull() ?: romanToInt(m.groupValues[2])
    return m.groupValues[1].trim() to n
}

// Filmes com o mesmo nome base viram uma coleção
fun groupMovies(movies: List<Item>): List<Grp> {
    val g = LinkedHashMap<String, MutableList<Pair<Int, Item>>>()
    val names = HashMap<String, String>()
    for (x in movies) {
        val (b, n) = movieBase(x.title)
        val k = b.lowercase()
        names.putIfAbsent(k, b)
        g.getOrPut(k) { ArrayList() }.add(n to x)
    }
    return g.map { (k, v) -> Grp(names[k] ?: k, v.sortedBy { it.first }) }
}

@Composable
fun GroupScreen(name: String, movies: List<Pair<Int, Item>>, onOpen: (Item) -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        TextButton(onClick = onBack) { Text("Voltar") }
        Text(name, style = MaterialTheme.typography.headlineSmall)
        Text("Escolha o filme", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            movies.forEach { (n, x) -> OutlinedButton(onClick = { onOpen(x) }) { Text("$n") } }
        }
        LazyVerticalGrid(
            GridCells.Fixed(2), modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movies) { (n, x) ->
                Column(Modifier.clickable { onOpen(x) }) {
                    Cover(x.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), x.uri)
                    Text("$n. ${x.title}", Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------- Transmissão com a tela apagada ----------

class CastService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val ctl = i?.getStringExtra("ctl") ?: ""
        if (i?.action == "STOP") {
            if (ctl.isNotEmpty()) Thread { runCatching { dlnaSoap(ctl, "Stop", "") } }.start()
            stopSelf()
            return START_NOT_STICKY
        }
        val name = i?.getStringExtra("name") ?: "TV"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("cast", "Transmissão", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CastService::class.java).setAction("STOP").putExtra("ctl", ctl),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "cast")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Transmitindo para $name")
            .setContentText("Você pode apagar a tela do celular.")
            .setContentIntent(open)
            .addAction(0, "Parar", stop)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(7, n)
        if (wake == null) {
            wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "filmes:cast").also { it.acquire() }
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifi = wm.createWifiLock(
                if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "filmes:cast"
            ).also { it.acquire() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { wake?.release() }
        runCatching { wifi?.release() }
        super.onDestroy()
    }
}

// ---------- Ordenação da grade de filmes ----------

fun sortGroups(g: List<Grp>, lib: List<Item>, mode: Int): List<Grp> {
    val col = java.text.Collator.getInstance(java.util.Locale("pt", "BR"))
    fun last(x: Grp) = x.movies.maxOf { lib.indexOf(it.second) }
    fun first(x: Grp) = x.movies.minOf { lib.indexOf(it.second) }
    return when (mode) {
        0 -> g.sortedWith { a, b -> col.compare(a.name, b.name) }
        1 -> g.sortedWith { a, b -> col.compare(b.name, a.name) }
        2 -> g.sortedByDescending { last(it) }
        else -> g.sortedBy { first(it) }
    }
}

// ---------- Pôsteres e data de estreia no Brasil (TMDB) ----------

data class Poster(val path: String, val lang: String)
data class PosterTarget(val title: String, val tv: Boolean, val fileKey: String, val onCover: (String) -> Unit)

fun langName(l: String) = when (l) { "pt" -> "Português"; "en" -> "Inglês"; "" -> "Sem texto"; else -> l }
fun brDate(d: String) = d.take(10).split("-").let { if (it.size == 3) "${it[2]}/${it[1]}/${it[0]}" else d }

fun tmdbId(key: String, raw: String, tv: Boolean): Int? {
    val (t, y) = cleanTitle(raw)
    if (t.isBlank()) return null
    val yp = if (y.isNotEmpty()) (if (tv) "&first_air_date_year=$y" else "&year=$y") else ""
    val r = getJson("https://api.themoviedb.org/3/search/${if (tv) "tv" else "movie"}?api_key=$key&language=pt-BR&query=${URLEncoder.encode(t, "UTF-8")}$yp").getJSONArray("results")
    return if (r.length() == 0) null else r.getJSONObject(0).getInt("id")
}

fun tmdbBrInfo(key: String, id: Int, tv: Boolean): String {
    val none = "Sem data de estreia no Brasil no TMDB."
    if (tv) {
        val d = getJson("https://api.themoviedb.org/3/tv/$id?api_key=$key&language=pt-BR").optString("first_air_date")
        val cr = runCatching { getJson("https://api.themoviedb.org/3/tv/$id/content_ratings?api_key=$key").getJSONArray("results") }.getOrNull()
        var rating = ""
        if (cr != null) for (i in 0 until cr.length()) if (cr.getJSONObject(i).optString("iso_3166_1") == "BR") rating = cr.getJSONObject(i).optString("rating")
        if (d.isEmpty()) return none
        return "Estreia da série: ${brDate(d)}" + (if (rating.isNotEmpty()) "  |  Classificação: $rating" else "")
    }
    val r = getJson("https://api.themoviedb.org/3/movie/$id/release_dates?api_key=$key").getJSONArray("results")
    for (i in 0 until r.length()) {
        val c = r.getJSONObject(i)
        if (c.optString("iso_3166_1") != "BR") continue
        val rd = c.getJSONArray("release_dates")
        var best: JSONObject? = null
        for (k in 0 until rd.length()) {
            val o = rd.getJSONObject(k)
            val b = best
            if (b == null || (o.optInt("type") == 3 && b.optInt("type") != 3)) best = o
        }
        val b = best ?: continue
        val cert = (0 until rd.length()).map { rd.getJSONObject(it).optString("certification") }.firstOrNull { it.isNotEmpty() } ?: ""
        return "Estreia no Brasil: ${brDate(b.optString("release_date"))}" + (if (cert.isNotEmpty()) "  |  Classificação: $cert" else "")
    }
    return none
}

// Pôsteres do título: os em português vêm primeiro
fun tmdbImages(key: String, id: Int, tv: Boolean): List<Poster> {
    val j = getJson("https://api.themoviedb.org/3/${if (tv) "tv" else "movie"}/$id/images?api_key=$key&include_image_language=pt,en,null")
    val a = j.optJSONArray("posters") ?: return emptyList()
    val l = (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Poster(o.getString("file_path"), o.optString("iso_639_1").let { x -> if (x == "null") "" else x })
    }
    return l.sortedBy { when (it.lang) { "pt" -> 0; "en" -> 1; else -> 2 } }
}

fun downloadPoster(c: Context, fileKey: String, path: String): File {
    val dir = File(c.filesDir, "posters")
    dir.mkdirs()
    val f = File(dir, "${fileKey}_${System.nanoTime()}.jpg")
    URL("https://image.tmdb.org/t/p/original$path").openStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
    return f
}

fun savedPosters(c: Context, fileKey: String): List<File> =
    File(c.filesDir, "posters").listFiles { f -> f.name.startsWith(fileKey + "_") }?.sortedBy { it.name } ?: emptyList()

fun saveToGallery(c: Context, f: File): Boolean = runCatching {
    val v = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Meus Filmes")
    }
    val u = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
    c.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
    true
}.getOrDefault(false)

@Composable
fun UrlThumb(url: String, mod: Modifier) {
    var bmp by remember(url) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isNotEmpty()) bmp = withContext(Dispatchers.IO) {
            runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) Image(b, null, mod, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    else Box(mod.background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
fun PostersScreen(key: String, t: PosterTarget, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(if (key.isEmpty()) "Cole a chave do TMDB na aba Ajustes." else "Buscando...") }
    var posters by remember { mutableStateOf<List<Poster>>(emptyList()) }
    var saved by remember { mutableStateOf(savedPosters(ctx, t.fileKey)) }
    var pick by remember { mutableStateOf<Poster?>(null) }
    var pickSaved by remember { mutableStateOf<File?>(null) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()
    BackHandler { onBack() }
    LaunchedEffect(key) {
        if (key.isEmpty()) return@LaunchedEffect
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val id = tmdbId(key, t.title, t.tv) ?: error("sem resultado")
                Pair(tmdbBrInfo(key, id, t.tv), tmdbImages(key, id, t.tv))
            }
        }
        r.onSuccess { info = it.first; posters = it.second }
        r.onFailure { info = "Não encontrei esse título no TMDB, ou a chave está inválida. Corrija o título em Editar e tente de novo." }
    }
    val full = GridItemSpan(1)
    LazyVerticalGrid(
        GridCells.Fixed(2), contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                TextButton(onClick = onBack) { Text("Voltar") }
                Text(t.title, style = MaterialTheme.typography.headlineSmall)
                Text(info, Modifier.padding(vertical = 8.dp))
            }
        }
        if (saved.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Pôsteres salvos", style = MaterialTheme.typography.titleMedium) }
        items(saved) { f ->
            Cover(Uri.fromFile(f).toString(), Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).clickable { pickSaved = f })
        }
        if (posters.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Pôsteres disponíveis (português primeiro)", style = MaterialTheme.typography.titleMedium) }
        items(posters) { p ->
            Column(Modifier.clickable { pick = p }) {
                UrlThumb("https://image.tmdb.org/t/p/w342${p.path}", Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)))
                Text(langName(p.lang), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    pick?.let { p ->
        AlertDialog(
            onDismissRequest = { pick = null },
            confirmButton = {
                TextButton(onClick = {
                    pick = null
                    scope.launch {
                        toast("Baixando...")
                        val r = withContext(Dispatchers.IO) { runCatching { downloadPoster(ctx, t.fileKey, p.path) } }
                        if (r.isSuccess) { saved = savedPosters(ctx, t.fileKey); toast("Pôster salvo em Pôsteres salvos") } else toast("Erro ao baixar")
                    }
                }) { Text("Baixar") }
            },
            dismissButton = { TextButton(onClick = { pick = null }) { Text("Cancelar") } },
            title = { Text("Pôster (${langName(p.lang)})") },
            text = { UrlThumb("https://image.tmdb.org/t/p/w500${p.path}", Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(12.dp))) }
        )
    }
    pickSaved?.let { f ->
        AlertDialog(
            onDismissRequest = { pickSaved = null },
            confirmButton = { TextButton(onClick = { pickSaved = null }) { Text("Fechar") } },
            title = { Text("Pôster salvo") },
            text = {
                Column {
                    Cover(Uri.fromFile(f).toString(), Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp)))
                    TextButton(onClick = {
                        val nf = File(ctx.filesDir, "cv_${System.nanoTime()}.jpg")
                        f.copyTo(nf)
                        t.onCover(Uri.fromFile(nf).toString())
                        pickSaved = null
                        toast("Capa trocada")
                    }) { Text("Usar como capa") }
                    TextButton(onClick = {
                        toast(if (saveToGallery(ctx, f)) "Salvo na galeria (Pictures/Meus Filmes)" else "Não consegui salvar na galeria")
                    }) { Text("Salvar na galeria") }
                    TextButton(onClick = {
                        f.delete()
                        saved = savedPosters(ctx, t.fileKey)
                        pickSaved = null
                    }) { Text("Remover") }
                }
            }
        )
    }
}
