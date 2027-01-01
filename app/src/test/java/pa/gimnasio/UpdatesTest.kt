package pa.gimnasio

import android.app.DownloadManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class UpdatesTest {
    @Test fun opensCompletedDownloadOnResumeWithoutWaitingForAnotherBroadcast() = runBlocking {
        val signals = Channel<Unit>().apply { close() }
        awaitSuccessfulDownload(signals) { DownloadManager.STATUS_SUCCESSFUL }
    }

    @Test fun onlyAcceptsSuccessAfterRecheckingTheDownload() = runBlocking {
        val signals = Channel<Unit>(Channel.UNLIMITED)
        repeat(3) { signals.trySend(Unit) }
        signals.close()
        val states = listOf(DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING,
            DownloadManager.STATUS_PAUSED, DownloadManager.STATUS_SUCCESSFUL).iterator()
        awaitSuccessfulDownload(signals) { states.next() }
        assertFalse(states.hasNext())
    }

    @Test fun rejectsMissingAndFailedDownloads() {
        for (state in listOf(null, DownloadManager.STATUS_FAILED)) {
            val signals = Channel<Unit>().apply { close() }
            assertThrows(IllegalStateException::class.java) {
                runBlocking { awaitSuccessfulDownload(signals) { state } }
            }
        }
    }

    private fun release(tag: String) = """
        {"tag_name":"$tag","prerelease":false,"draft":false,"id":123,
         "assets":[{"name":"gym-tracker.apk","state":"uploaded","size":2048,
         "browser_download_url":"https://example.org/another.apk"}]}
    """.trimIndent()

    @Test fun comparesNumericComponentsAndPinsDownloadToTheRepository() {
        val update = requireNotNull(availableUpdate(release("v0.10.0"),"0.9.9"))
        assertEquals("0.10.0",update.version)
        assertEquals("https://github.com/lviloriabas/gimnasio-android/releases/download/v0.10.0/gym-tracker.apk",update.url)
        assertNotNull(availableUpdate(release("v1.0.0"),"0.9.9"))
        assertNotNull(availableUpdate(release("v0.5.11"),"0.5.9"))
        assertNull(availableUpdate(release("v0.5.4"),"0.5.4"))
        assertNull(availableUpdate(release("v0.5.9"),"0.5.10"))
    }

    @Test fun skipsDraftAndPreview() {
        for (key in listOf("draft","prerelease")) {
            assertNull(availableUpdate(release("v1.0.0").replace("\"$key\":false","\"$key\":true"),"0.5.4"))
        }
    }

    @Test fun rejectsWrongTagOrUnusableAsset() {
        val valid = release("v1.0.0")
        for (body in listOf(release("1.0.0"),release("v1.0.0/other"),release("v1.0.0-beta"),
            valid.replace("gym-tracker.apk","personal.apk"),valid.replace("uploaded","starter"),
            valid.replace("2048","0"),"{}")) {
            assertThrows(IllegalArgumentException::class.java) { availableUpdate(body,"0.5.4") }
        }
    }
}
