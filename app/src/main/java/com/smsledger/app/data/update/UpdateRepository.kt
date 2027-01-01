package com.smsledger.app.data.update

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import com.smsledger.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** An APK published on GitHub. [sha256] is null if GitHub did not give a checksum. */
data class AppRelease(val version: String, val apkUrl: String, val sizeBytes: Long, val sha256: String?)

/**
 * Finds and downloads new versions from the project's GitHub releases. Runs only when the user asks.
 * Nothing about the user is sent. Android itself refuses an APK that is not signed with the installed app's key.
 */
@Singleton
class UpdateRepository @Inject constructor(@ApplicationContext private val context: Context) {

    /** The latest release if it is newer than this app, else null. */
    suspend fun check(): AppRelease? = withContext(Dispatchers.IO) {
        val connection = open(LATEST_RELEASE)
        val body = try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val release = parseRelease(body) ?: throw IOException("No APK in the latest release")
        release.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
    }

    /** Downloads and checks the APK. Throws if it is incomplete, altered or not an update for this app. */
    suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, DIR).apply { deleteRecursively(); mkdirs() }
        val file = File(dir, "Ledger-${release.version}.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = open(release.apkUrl)
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        if (release.sizeBytes > 0) onProgress((done.toFloat() / release.sizeBytes).coerceAtMost(1f))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && !release.sha256.equals(actual, ignoreCase = true)) {
            file.delete()
            throw IOException("Checksum mismatch")
        }
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
        if (info?.packageName != context.packageName || PackageInfoCompat.getLongVersionCode(info) <= BuildConfig.VERSION_CODE) {
            file.delete()
            throw IOException("Not an update for this app")
        }
        file
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        // Android's default User-Agent names the phone model; send a generic one instead.
        connection.setRequestProperty("User-Agent", "Ledger-app")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException("HTTP $code")
        }
        return connection
    }

    companion object {
        private const val REPO = "k-m-abrar-ahsan/Ledger"
        private const val LATEST_RELEASE = "https://api.github.com/repos/$REPO/releases/latest"
        private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"
        private const val TIMEOUT_MILLIS = 20_000

        /** Cache folder shared with the system installer; must match res/xml/file_paths.xml. */
        private const val DIR = "updates"

        /** Reads the version from the release title, e.g. "Latest build (v0.2.7)" as written by build.yml. */
        fun parseRelease(json: String): AppRelease? {
            val release = JSONObject(json)
            val version = Regex("""v(\d+(?:\.\d+)*)""").find(release.optString("name"))?.groupValues?.get(1) ?: return null
            val assets = release.optJSONArray("assets") ?: return null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull {
                it.optString("name").endsWith(".apk") && it.optString("browser_download_url").startsWith(DOWNLOAD_PREFIX)
            } ?: return null
            return AppRelease(
                version = version,
                apkUrl = apk.getString("browser_download_url"),
                sizeBytes = apk.optLong("size"),
                sha256 = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            )
        }

        /** Compares dotted versions number by number, so 0.10.0 is newer than 0.9.1. */
        fun isNewer(candidate: String, current: String): Boolean {
            val a = candidate.split('.').map { it.toIntOrNull() ?: 0 }
            val b = current.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(a.size, b.size)) {
                val diff = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
                if (diff != 0) return diff > 0
            }
            return false
        }
    }
}
