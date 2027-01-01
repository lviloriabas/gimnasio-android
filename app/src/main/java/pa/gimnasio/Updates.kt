package pa.gimnasio

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import kotlinx.coroutines.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.HttpURLConnection
import java.net.URL

private const val REPO = "lviloriabas/gimnasio-android"
private const val APK = "gym-tracker.apk"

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

private fun download(context: Context, update: Update, ui: Ui) {
    val uri = update.url.toUri()
    // Android 9 requires broad storage access to write directly into Downloads.
    if (Build.VERSION.SDK_INT < 29) {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        return
    }
    val request = DownloadManager.Request(uri)
        .setTitle("Gym Tracker " + update.version)
        .setMimeType("application/vnd.android.package-archive")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "gym-tracker-${update.version}.apk")
    context.getSystemService(DownloadManager::class.java).enqueue(request)
    Toast.makeText(context, ui("Descarga iniciada. Abre la APK en Descargas.",
        "Download started. Open the APK in Downloads."), Toast.LENGTH_LONG).show()
}

@Composable
internal fun rememberUpdateCheck(idle: Boolean): (() -> Unit)? {
    val context = LocalContext.current
    val ui = LocalUi.current
    var manual by remember { mutableStateOf(false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var offered by rememberSaveable { mutableStateOf<String?>(null) }
    val prefs = remember { context.getSharedPreferences("updates", Context.MODE_PRIVATE) }

    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    LaunchedEffect(manual, idle && !manual) {
        if (!manual && (!idle || checked || System.currentTimeMillis() - prefs.getLong("last",0) in 0L until 86_400_000L))
            return@LaunchedEffect
        try {
            val update = withContext(Dispatchers.IO) { latest() }
            prefs.edit().putLong("last", System.currentTimeMillis()).apply()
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
            ui("Versión instalada: $installed\nÚltima versión: $version\n\nDescarga la APK de GitHub y ábrela para instalar la actualización.",
               "Installed version: $installed\nLatest version: $version\n\nDownload the APK from GitHub and open it to install the update."),
            ui("Descargar APK","Download APK"), { offered = null }, ui("Más tarde","Later")) {
            try {
                download(context, Update(version), ui)
            } catch (_: Exception) {
                notify(ui("No se pudo iniciar la descarga. Vuelve a intentarlo desde Ajustes.",
                    "Could not start the download. Try again from Settings."))
            }
        }
    }
    return if (manual) null else ({ manual = true })
}
