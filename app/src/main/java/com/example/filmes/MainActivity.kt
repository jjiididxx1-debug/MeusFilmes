package com.example.filmes

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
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
import java.security.MessageDigest

// tab: 0 = Filmes, 1 = Séries, 2 = Secretas
data class Item(val uri: String, val title: String, val tab: Int, val cover: String = "", val bio: String = "", val sub: String = "")

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("lib", 0)
    fun load(): List<Item> {
        val a = JSONArray(p.getString("items", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Item(o.getString("u"), o.getString("t"), o.getInt("k"), o.optString("c"), o.optString("b"), o.optString("s"))
        }
    }
    fun save(l: List<Item>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("u", it.uri).put("t", it.title).put("k", it.tab).put("c", it.cover).put("b", it.bio).put("s", it.sub)) }
        p.edit().putString("items", a.toString()).apply()
    }
    fun pos(u: String): Long = p.getLong("p_$u", 0L)
    fun setPos(u: String, v: Long) = p.edit().putLong("p_$u", v).apply()
    var pin: String?
        get() = p.getString("pin", null)
        set(v) { p.edit().putString("pin", v).apply() }
}

fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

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
    var tab by remember { mutableIntStateOf(0) }
    var unlocked by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Item?>(null) }
    var playing by remember { mutableStateOf<Item?>(null) }
    val names = listOf("Filmes", "Séries", "Secretas")

    fun upd(old: Item, new: Item) {
        lib = lib.map { if (it.uri == old.uri) new else it }
        store.save(lib)
        selected = new
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        picking = false
        val add = uris.map { u -> keep(ctx, u); Item(u.toString(), nameOf(ctx, u), tab) }
        lib = lib + add
        store.save(lib)
    }
    val coverPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        picking = false
        val s = selected
        if (u != null && s != null) { keep(ctx, u); upd(s, s.copy(cover = u.toString())) }
    }
    val subPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        picking = false
        val s = selected
        if (u != null && s != null) { keep(ctx, u); upd(s, s.copy(sub = u.toString())) }
    }

    // Trava a aba secreta quando o app vai para segundo plano
    DisposableEffect(Unit) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && !picking) {
                unlocked = false
                if (selected?.tab == 2) selected = null
            }
        }
        act.lifecycle.addObserver(o)
        onDispose { act.lifecycle.removeObserver(o) }
    }

    val cur = playing
    val sel = selected
    if (cur != null) {
        Player(cur, store, act) { playing = null }
    } else if (sel != null) {
        Detail(
            sel,
            onPlay = { playing = sel },
            onCover = { picking = true; coverPick.launch(arrayOf("image/*")) },
            onSub = { picking = true; subPick.launch(arrayOf("*/*")) },
            onSave = { upd(sel, it) },
            onBack = { selected = null }
        )
    } else {
        Scaffold(floatingActionButton = {
            if (tab != 2 || unlocked) FloatingActionButton(onClick = { picking = true; picker.launch(arrayOf("video/*")) }) { Text("+") }
        }) { pad ->
            Column(Modifier.padding(pad)) {
                TabRow(selectedTabIndex = tab) {
                    names.forEachIndexed { i, n -> Tab(selected = tab == i, onClick = { tab = i; unlocked = false }, text = { Text(n) }) }
                }
                if (tab == 2 && !unlocked) {
                    Lock(store, act) { unlocked = true }
                } else {
                    LazyColumn {
                        items(lib.filter { it.tab == tab }) { x ->
                            Row(Modifier.fillMaxWidth().clickable { selected = x }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(x.cover, Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(x.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (x.bio.isNotEmpty()) Text(x.bio, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { lib = lib - x; store.save(lib) }) { Text("✕") }
                            }
                        }
                    }
                }
            }
        }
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
fun Detail(m: Item, onPlay: () -> Unit, onCover: () -> Unit, onSub: () -> Unit, onSave: (Item) -> Unit, onBack: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("← Voltar") }
        Cover(m.cover, Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.height(12.dp))
        Text(m.title, style = MaterialTheme.typography.headlineSmall)
        Text(if (m.bio.isEmpty()) "Sem descrição. Toque em Editar para escrever." else m.bio, Modifier.padding(vertical = 12.dp))
        Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("▶ Assistir") }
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
fun Lock(store: Store, act: FragmentActivity, onOk: () -> Unit) {
    var txt by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val has = store.pin != null
    val canBio = has && BiometricManager.from(act)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    fun bio() {
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Aba secreta")
            .setNegativeButtonText("Usar senha")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
        }).authenticate(info)
    }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (has) "Digite a senha" else "Crie uma senha (mínimo 4 caracteres)")
        OutlinedTextField(txt, { txt = it }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            if (!has) {
                if (txt.length >= 4) { store.pin = hash(txt); onOk() } else err = "Senha muito curta"
            } else if (hash(txt) == store.pin) onOk() else err = "Senha errada"
        }) { Text(if (has) "Entrar" else "Salvar senha") }
        if (canBio) TextButton(onClick = { bio() }) { Text("Usar digital") }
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
        // Tela cheia, deitado, e pausa ao sair do app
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
