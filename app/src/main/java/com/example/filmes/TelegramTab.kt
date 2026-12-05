package com.example.filmes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// Aba Telegram: escolha filmes e séries do celular e envie para o Telegram
// (Mensagens Salvas, ou um canal ou grupo privado seu). O app abre o Telegram
// com os arquivos prontos, e o próprio Telegram faz o envio (até 2 GB por arquivo).
// Tudo da aba está neste arquivo.
// ---------------------------------------------------------------------------

private const val TG_LIMIT = 2L * 1024 * 1024 * 1024
private const val TG_MAX = 50 // arquivos por envio

private fun tgSize(b: Long): String = when {
    b >= (1L shl 30) -> "%.2f GB".format(b / 1073741824.0)
    b >= (1L shl 20) -> "%.1f MB".format(b / 1048576.0)
    else -> "%d KB".format(b / 1024)
}

private fun sizeOf(c: Context, u: Uri): Long = runCatching {
    c.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: 0L
}.getOrDefault(0L)

// Abre o Telegram com os vídeos escolhidos prontos para enviar
fun sendTelegram(c: Context, items: List<Item>) {
    if (items.isEmpty()) return
    val uris = ArrayList<Uri>(items.map { Uri.parse(it.uri) })
    val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = "video/*"
        if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0]) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    for (p in listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")) {
        if (runCatching { c.startActivity(Intent(i).setPackage(p)) }.isSuccess) return
    }
    runCatching { c.startActivity(Intent.createChooser(i, "Enviar para")) }
}

@Composable
private fun TgRow(title: String, size: Long, checked: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onToggle() }.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (size > 0) Text(
                tgSize(size) + (if (size > TG_LIMIT) "  |  maior que 2 GB: só com Telegram Premium" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = if (size > TG_LIMIT) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TelegramTab(lib: List<Item>, shows: List<Show>) {
    val ctx = LocalContext.current
    var sel by remember { mutableStateOf(setOf<String>()) }
    var sizes by remember { mutableStateOf(mapOf<String, Long>()) }
    LaunchedEffect(lib.size) {
        sizes = withContext(Dispatchers.IO) { lib.associate { it.uri to sizeOf(ctx, Uri.parse(it.uri)) } }
    }
    val chosen = lib.filter { it.uri in sel }
    val total = chosen.sumOf { sizes[it.uri] ?: 0L }
    val movies = lib.filter { it.tab == 0 }

    fun toggle(x: Item) { sel = if (x.uri in sel) sel - x.uri else sel + x.uri }
    fun toggleAll(l: List<Item>) {
        val ids = l.map { it.uri }
        sel = if (ids.all { it in sel }) sel - ids.toSet() else sel + ids
    }

    LazyColumn {
        item {
            Column(Modifier.padding(12.dp)) {
                Text("Salvar no Telegram", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Marque os vídeos e toque em Enviar. O app abre o Telegram com os arquivos prontos, e você escolhe Mensagens Salvas " +
                        "ou um canal ou grupo privado seu. O Telegram aceita até 2 GB por arquivo (4 GB no Premium) e o envio usa a internet, " +
                        "então prefira o Wi-Fi. Envie até $TG_MAX arquivos por vez.",
                    Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall
                )
                Text("${chosen.size} marcados  |  ${tgSize(total)}")
                if (chosen.size > TG_MAX) Text("Marque no máximo $TG_MAX por envio.", color = MaterialTheme.colorScheme.error)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = chosen.isNotEmpty() && chosen.size <= TG_MAX, onClick = { sendTelegram(ctx, chosen) }) { Text("Enviar para o Telegram") }
                    OutlinedButton(onClick = { sel = setOf() }) { Text("Limpar") }
                }
            }
        }
        if (movies.isNotEmpty()) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Filmes", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { toggleAll(movies) }) { Text("Marcar todos") }
            }
        }
        items(movies) { x -> TgRow(x.title, sizes[x.uri] ?: 0L, x.uri in sel) { toggle(x) } }
        shows.forEach { s ->
            val eps = lib.filter { it.show == s.name }
            if (eps.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { toggleAll(eps) }) { Text("Marcar todos") }
                    }
                }
                items(eps) { x -> TgRow(x.season + ": " + x.title, sizes[x.uri] ?: 0L, x.uri in sel) { toggle(x) } }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
