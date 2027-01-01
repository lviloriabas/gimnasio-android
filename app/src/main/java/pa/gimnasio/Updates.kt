package pa.gimnasio

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.HttpURLConnection
import java.net.URL

private const val REPO = "lviloriabas/gimnasio-android"
private const val APK = "gym-tracker.apk"
private const val APK_TYPE = "application/vnd.android.package-archive"

@Serializable
private data class Release(
    @SerialName("tag_name") val tag: String,
    val prerelease: Boolean,
    val draft: Boolean,
    val assets: List<Asset>
)

@Serializable
private data class Asset(val name: String, val state: String, val size: Long)

internal data class Update(val version: String) {
    val url get() = "https://github.com/$REPO/releases/download/v$version/$APK"
}

private fun parts(version: String): List<Int> {
    require(Regex("""\d+\.\d+\.\d+""").matches(version))
    return version.split('.').map(String::toInt)
}

internal fun availableUpdate(body: String, installed: String): Update? {
    val release = codec.decodeFromString<Release>(body)
    if (release.draft || release.prerelease) return null
    require(release.tag.startsWith("v"))
    val version = release.tag.drop(1)
    val change = parts(version).zip(parts(installed)).firstOrNull { (a,b) -> a != b } ?: return null
    if (change.first < change.second) return null
    require(release.assets.any { it.name == APK && it.state == "uploaded" && it.size > 0 })
    return Update(version)
}

private fun latest(): Update? {
    val connection = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "GymTracker/" + BuildConfig.VERSION_NAME)
        if (connection.responseCode == 404) return null // No stable release yet.
        check(connection.responseCode == 200)
        availableUpdate(connection.inputStream.bufferedReader().use { it.readText() }, BuildConfig.VERSION_NAME)
    } finally {
        connection.disconnect()
    }
}

private fun download(context: Context, update: Update): Long {
    // DownloadManager's cache works without storage permissions, including on Android 9.
    val request = DownloadManager.Request(update.url.toUri())
        .setTitle("Gym Tracker " + update.version)
        .setMimeType(APK_TYPE)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
    return context.getSystemService(DownloadManager::class.java).enqueue(request)
}

internal suspend fun awaitSuccessfulDownload(changes: ReceiveChannel<Unit>, status: () -> Int?) {
    // Check immediately, including when the app returns after the download finished.
    while (true) {
        when (status()) {
            DownloadManager.STATUS_SUCCESSFUL -> return
            DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED ->
                changes.receive()
            else -> error("Download failed or was removed")
        }
    }
}

private suspend fun awaitApk(context: Context, id: Long): Uri = withContext(Dispatchers.IO) {
    val manager = context.getSystemService(DownloadManager::class.java)
    val changes = Channel<Unit>(Channel.CONFLATED)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) == id) changes.trySend(Unit)
        }
    }
    // The system downloader runs under a different UID. Only trust the result of our own query.
    ContextCompat.registerReceiver(context, receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
        ContextCompat.RECEIVER_EXPORTED)
    try {
        awaitSuccessfulDownload(changes) {
            manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                if (cursor != null && cursor.moveToFirst())
                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                else null
            }
        }
        checkNotNull(manager.getUriForDownloadedFile(id))
    } finally {
        context.unregisterReceiver(receiver)
    }
}

@Composable
internal fun rememberUpdateCheck(idle: Boolean): (() -> Unit)? {
    val context = LocalContext.current
    val ui = LocalUi.current
    var manual by remember { mutableStateOf(false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var offered by rememberSaveable { mutableStateOf<String?>(null) }
    val prefs = remember { context.getSharedPreferences("updates", Context.MODE_PRIVATE) }
    var pending by remember {
        mutableStateOf(prefs.getLong("download", -1).takeIf {
            it >= 0 && prefs.getInt("installed", -1) == BuildConfig.VERSION_CODE
        })
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    LaunchedEffect(pending, lifecycle) {
        val id = pending ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (pending != id) return@repeatOnLifecycle
            try {
                val apk = awaitApk(context, id)
                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(apk, APK_TYPE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notify(ui("No se pudo abrir la actualización. Vuelve a intentarlo desde Ajustes.",
                    "Could not open the update. Try again from Settings."))
            }
            prefs.edit { remove("download").remove("installed") }
            pending = null
        }
    }

    LaunchedEffect(manual, idle && !manual) {
        if (pending != null) return@LaunchedEffect
        if (!manual && (!idle || checked || System.currentTimeMillis() - prefs.getLong("last",0) in 0L until 86_400_000L))
            return@LaunchedEffect
        try {
            val update = withContext(Dispatchers.IO) { latest() }
            prefs.edit { putLong("last", System.currentTimeMillis()) }
            offered = update?.version
            if (manual && update == null) notify(ui("No hay actualizaciones disponibles.","No updates available."))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (manual) notify(ui("No se pudo consultar GitHub. Inténtalo más tarde.",
                "Could not reach GitHub. Try again later."))
        }
        checked = true
        manual = false
    }
    offered?.let { version ->
        val installed = BuildConfig.VERSION_NAME
        Confirm(ui("Actualización disponible","Update available"),
            ui("Versión instalada: $installed\nÚltima versión: $version\n\nAl terminar la descarga, Android te pedirá que confirmes la instalación.",
               "Installed version: $installed\nLatest version: $version\n\nWhen the download finishes, Android will ask you to confirm the installation."),
            ui("Descargar APK","Download APK"), { offered = null }, ui("Más tarde","Later")) {
            try {
                val id = download(context, Update(version))
                prefs.edit {
                    putLong("download", id)
                    putInt("installed", BuildConfig.VERSION_CODE)
                }
                pending = id
                notify(ui("Descargando la actualización…","Downloading update…"))
            } catch (_: Exception) {
                notify(ui("No se pudo iniciar la descarga. Vuelve a intentarlo desde Ajustes.",
                    "Could not start the download. Try again from Settings."))
            }
        }
    }
    return if (manual) null else ({
        if (pending == null) manual = true
        else notify(ui("La actualización se está descargando.","The update is downloading."))
    })
}
