package com.example.filmes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

// tab: 0 = Filmes, 1 = Séries, 2 = Secretas
data class Item(val uri: String, val title: String, val tab: Int)

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("lib", 0)
    fun load(): List<Item> {
        val a = JSONArray(p.getString("items", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Item(o.getString("u"), o.getString("t"), o.getInt("k"))
        }
    }
    fun save(l: List<Item>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("u", it.uri).put("t", it.title).put("k", it.tab)) }
        p.edit().putString("items", a.toString()).apply()
    }
    fun pos(u: String): Long = p.getLong("p_$u", 0L)
    fun setPos(u: String, v: Long) = p.edit().putLong("p_$u", v).apply()
    var pin: String?
        get() = p.getString("pin", null)
        set(v) { p.edit().putString("pin", v).apply() }
}

fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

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
    var playing by remember { mutableStateOf<Item?>(null) }
    val names = listOf("Filmes", "Séries", "Secretas")

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        picking = false
        val add = uris.map { u ->
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            Item(u.toString(), nameOf(ctx, u), tab)
        }
        lib = lib + add
        store.save(lib)
    }

    // Trava a aba secreta quando o app vai para segundo plano
    DisposableEffect(Unit) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP && !picking) unlocked = false }
        act.lifecycle.addObserver(o)
        onDispose { act.lifecycle.removeObserver(o) }
    }

    val current = playing
    if (current != null) {
        Player(current, store) { playing = null }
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
                            Row(Modifier.fillMaxWidth().clickable { playing = x }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(x.title, Modifier.weight(1f))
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
fun Player(item: Item, store: Store, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(item.uri)))
            seekTo(store.pos(item.uri))
            prepare()
            playWhenReady = true
        }
    }
    BackHandler { onBack() }
    DisposableEffect(Unit) {
        onDispose { store.setPos(item.uri, player.currentPosition); player.release() }
    }
    AndroidView(factory = { PlayerView(it).apply { this.player = player } }, modifier = Modifier.fillMaxSize())
}
