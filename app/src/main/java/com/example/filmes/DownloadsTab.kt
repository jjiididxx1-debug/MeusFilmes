package com.example.filmes

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ---------------------------------------------------------------------------
// Aba Downloads: vídeos do Internet Archive (domínio público e Creative Commons)
// Tudo da aba está neste arquivo: dados, download, busca, estado e tela.
// ---------------------------------------------------------------------------

// status: "run" (baixando), "pause", "done" (concluído), "error"
data class Dl(
    val id: String, val title: String, val name: String, val url: String, val total: Long,
    val done: Long = 0L, val speed: Long = 0L, val status: String = "pause"
)

// ---------- Armazenamento ----------

private fun loadDlList(c: Context): List<Dl> = runCatching {
    val a = JSONArray(c.getSharedPreferences("lib", 0).getString("dls", "[]"))
    (0 until a.length()).map {
        val o = a.getJSONObject(it)
        Dl(o.getString("i"), o.getString("t"), o.getString("n"), o.getString("u"), o.getLong("s"), 0L, 0L, o.getString("st"))
    }
}.getOrDefault(emptyList())

private fun saveDlList(c: Context, l: List<Dl>) {
    val a = JSONArray()
    l.forEach { a.put(JSONObject().put("i", it.id).put("t", it.title).put("n", it.name).put("u", it.url).put("s", it.total).put("st", it.status)) }
    c.getSharedPreferences("lib", 0).edit().putString("dls", a.toString()).apply()
}

fun dlFile(c: Context, d: Dl): File {
    val dir = c.getExternalFilesDir("Movies") ?: c.filesDir
    dir.mkdirs()
    return File(dir, d.id + "_" + d.name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
}

fun fmtSize(b: Long): String = when {
    b >= (1L shl 30) -> "%.2f GB".format(b / 1073741824.0)
    b >= (1L shl 20) -> "%.1f MB".format(b / 1048576.0)
    else -> "%d KB".format(b / 1024)
}

// ---------- Download ----------

// Baixa o arquivo e continua de onde parou (Range). Devolve true se completou.
suspend fun runDownload(c: Context, d: Dl, onTick: suspend (Long, Long) -> Unit): Boolean = withContext(Dispatchers.IO) {
    val f = dlFile(c, d)
    val have = if (f.exists()) f.length() else 0L
    val cn = URL(d.url).openConnection() as HttpURLConnection
    cn.connectTimeout = 15000
    cn.readTimeout = 15000
    if (have > 0) cn.setRequestProperty("Range", "bytes=$have-")
    val code = cn.responseCode
    if (code !in 200..299) error("HTTP $code")
    val append = code == 206
    if (!append && f.exists()) f.delete()
    var done = if (append) have else 0L
    val total = if (append) have + cn.contentLengthLong else cn.contentLengthLong
    val buf = ByteArray(65536)
    var lastT = System.currentTimeMillis()
    var lastB = done
    cn.inputStream.use { ins ->
        FileOutputStream(f, append).use { out ->
            while (true) {
                ensureActive()
                val n = ins.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                done += n
                val now = System.currentTimeMillis()
                if (now - lastT >= 700) {
                    onTick(done, (done - lastB) * 1000 / (now - lastT))
                    lastT = now
                    lastB = done
                }
            }
        }
    }
    onTick(done, 0L)
    total <= 0 || done >= total
}

// ---------- Internet Archive ----------

// Lê a página do item e escolhe o maior vídeo (mp4, depois mkv, avi, webm)
fun archiveInfo(id: String): Dl? {
    val j = getJson("https://archive.org/metadata/$id")
    val files = j.optJSONArray("files") ?: return null
    var best: JSONObject? = null
    for (ext in listOf(".mp4", ".mkv", ".avi", ".webm")) {
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            if (!f.optString("name").lowercase().endsWith(ext)) continue
            val sz = f.optString("size").toLongOrNull() ?: 0L
            val cur = best
            if (cur == null || sz > (cur.optString("size").toLongOrNull() ?: 0L)) best = f
        }
        if (best != null) break
    }
    val b = best ?: return null
    val name = b.getString("name")
    val title = j.optJSONObject("metadata")?.optString("title")?.ifEmpty { id } ?: id
    val url = "https://archive.org/download/$id/" + name.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    return Dl(id, title, name.substringAfterLast('/'), url, b.optString("size").toLongOrNull() ?: 0L)
}

// Pesquisa só itens marcados como Creative Commons ou domínio público
fun archiveSearch(q: String): List<Pair<String, String>> {
    val w = q.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim()
    if (w.isEmpty()) return emptyList()
    val query = "(title:($w) OR subject:($w)) AND mediatype:movies AND (licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"
    val docs = getJson("https://archive.org/advancedsearch.php?q=${URLEncoder.encode(query, "UTF-8")}&fl%5B%5D=identifier&fl%5B%5D=title&rows=25&output=json")
        .getJSONObject("response").getJSONArray("docs")
    return (0 until docs.length()).map { i -> docs.getJSONObject(i).let { it.getString("identifier") to it.optString("title") } }
}

// ---------- Estado da aba ----------

class DownloadsState(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val finished: State<(Item) -> Unit>
) {
    var dls by mutableStateOf(loadDlList(ctx).map { if (it.status == "run") it.copy(status = "pause") else it })
        private set
    var input by mutableStateOf("")
    var msg by mutableStateOf("")
    var results by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    private val jobs = HashMap<String, Job>()

    val running: Boolean get() = dls.any { it.status == "run" }

    private fun setDl(id: String, persist: Boolean, f: (Dl) -> Dl) {
        dls = dls.map { if (it.id == id) f(it) else it }
        if (persist) saveDlList(ctx, dls)
    }

    private fun start(d: Dl) {
        jobs[d.id]?.cancel()
        setDl(d.id, true) { it.copy(status = "run", speed = 0L) }
        jobs[d.id] = scope.launch {
            val r = runCatching {
                runDownload(ctx, d) { done, sp -> withContext(Dispatchers.Main) { setDl(d.id, false) { x -> x.copy(done = done, speed = sp) } } }
            }
            if (r.isSuccess) {
                if (r.getOrNull() == true) {
                    val f = dlFile(ctx, d)
                    setDl(d.id, true) { x -> x.copy(status = "done", speed = 0L, done = f.length(), total = f.length()) }
                    finished.value.invoke(Item(Uri.fromFile(f).toString(), d.title, 0))
                } else setDl(d.id, true) { x -> x.copy(status = "error", speed = 0L) }
            } else if (r.exceptionOrNull() !is CancellationException) {
                setDl(d.id, true) { x -> x.copy(status = "error", speed = 0L) }
            }
        }
    }

    fun addArchive(id: String) {
        msg = "Lendo a página..."
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { archiveInfo(id) } }
            val d = r.getOrNull()
            if (d == null) msg = "Não achei um vídeo (mp4, mkv, avi ou webm) nesse item."
            else if (dls.any { it.id == d.id }) msg = "Esse item já está na lista."
            else {
                dls = dls + d
                saveDlList(ctx, dls)
                msg = ""
                results = emptyList()
                input = ""
                start(d)
            }
        }
    }

    // Botão Adicionar: link do Internet Archive baixa direto; texto pesquisa
    fun add() {
        val t = input.trim()
        if (t.isEmpty()) return
        val id = Regex("archive\\.org/(?:details|download)/([^/?#\\s]+)").find(t)?.groupValues?.get(1)
        if (id != null) { addArchive(id); return }
        msg = "Buscando..."
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { archiveSearch(t) } }
            r.onSuccess {
                results = it
                msg = if (it.isEmpty()) "Nada encontrado entre os itens com licença livre. Para outro item do Internet Archive, cole o link da página." else ""
            }
            r.onFailure { msg = "Erro de rede." }
        }
    }

    fun toggle(d: Dl) {
        if (d.status == "run") {
            jobs[d.id]?.cancel()
            setDl(d.id, true) { it.copy(status = "pause", speed = 0L) }
        } else start(d)
    }

    fun remove(d: Dl) {
        jobs[d.id]?.cancel()
        if (d.status != "done") runCatching { dlFile(ctx, d).delete() }
        dls = dls.filter { it.id != d.id }
        saveDlList(ctx, dls)
    }
}

// Cria o estado uma vez no App: os downloads continuam ao trocar de aba.
// onFinished recebe o filme pronto, para entrar na lista de Filmes.
@Composable
fun rememberDownloads(onFinished: (Item) -> Unit): DownloadsState {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val cb = rememberUpdatedState(onFinished)
    return remember { DownloadsState(ctx, scope, cb) }
}

// ---------- Tela ----------

@Composable
fun DlRow(d: Dl, onToggle: () -> Unit, onRemove: () -> Unit) {
    val frac = if (d.total > 0) (d.done.toFloat() / d.total).coerceIn(0f, 1f) else 0f
    val state = when (d.status) { "run" -> "Baixando"; "pause" -> "Pausado"; "done" -> "Concluído"; else -> "Erro" }
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Text(
            "${(frac * 100).toInt()}%  |  ${if (d.status == "run") fmtSize(d.speed) + "/s" else state}  |  ${fmtSize(d.done)} de ${fmtSize(d.total)}",
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (d.status != "done") TextButton(onClick = onToggle) {
                Text(if (d.status == "run") "Pausar" else if (d.status == "pause") "Continuar" else "Tentar de novo")
            }
            TextButton(onClick = onRemove) { Text("Remover") }
        }
    }
}

@Composable
fun DownloadsTab(st: DownloadsState) {
    LazyColumn {
        item {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "Vídeos em domínio público e Creative Commons do Internet Archive. Cole o link da página ou pesquise pelo nome.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(st.input, { st.input = it }, singleLine = true, label = { Text("Link ou nome") }, modifier = Modifier.weight(1f))
                    Button(onClick = { st.add() }, modifier = Modifier.padding(start = 8.dp)) { Text("Adicionar") }
                }
                if (st.msg.isNotEmpty()) Text(st.msg, Modifier.padding(top = 8.dp))
            }
        }
        items(st.results) { r ->
            Text(
                r.second.ifEmpty { r.first },
                Modifier.fillMaxWidth().clickable { st.addArchive(r.first) }.padding(12.dp),
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        if (st.dls.isNotEmpty()) item { Text("Transferências", Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium) }
        items(st.dls) { d -> DlRow(d, { st.toggle(d) }) { st.remove(d) } }
    }
}
