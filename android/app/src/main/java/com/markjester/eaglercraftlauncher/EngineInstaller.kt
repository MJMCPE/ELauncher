package com.markjester.eaglercraftlauncher

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object EngineInstaller {
    data class Progress(
        val downloaded: Long,
        val total: Long,
        val bytesPerSecond: Long,
        val secondsRemaining: Long
    )

    private const val RELEASE_API =
        "https://api.github.com/repos/MJMCPE/ELauncher/releases/latest"
    private const val ASSET_NAME = "engine-android-arm64.zip"
    private const val LIBRARY_NAME = "libeaglercraft_android_native.so"

    // Returns the newest published engine version after confirming the ZIP asset exists.
    fun latestVersion(): String {
        val releaseConnection = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "ELauncher-Android")
        }
        val releaseText = try {
            if (releaseConnection.responseCode !in 200..299) {
                throw IllegalStateException("GitHub update check returned HTTP ${releaseConnection.responseCode}")
            }
            releaseConnection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            releaseConnection.disconnect()
        }
        val release = JSONObject(releaseText)
        val assets = release.getJSONArray("assets")
        var hasEngine = false
        for (i in 0 until assets.length()) {
            if (assets.getJSONObject(i).optString("name") == ASSET_NAME) {
                hasEngine = true
                break
            }
        }
        if (!hasEngine) throw IllegalStateException("Latest release has no engine ZIP")
        return normalizeVersion(release.optString("tag_name", "unknown"))
    }

    fun install(
        context: Context,
        onProgress: (Progress) -> Unit,
        onStage: (String) -> Unit,
        onSuccess: (File, String) -> Unit,
        onError: (String) -> Unit
    ) {
        var connection: HttpURLConnection? = null
        try {
            onStage("Checking latest GitHub release...")
            val releaseConnection = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ELauncher-Android")
            }
            val releaseText = try {
                if (releaseConnection.responseCode !in 200..299) {
                    throw IllegalStateException("GitHub API returned HTTP ${releaseConnection.responseCode}")
                }
                releaseConnection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                releaseConnection.disconnect()
            }

            val release = JSONObject(releaseText)
            val version = normalizeVersion(release.optString("tag_name", "unknown"))
            val assets = release.getJSONArray("assets")
            var assetUrl: String? = null
            var expectedZipHash = ""
            var expectedSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") == ASSET_NAME) {
                    assetUrl = asset.optString("browser_download_url")
                    expectedZipHash = asset.optString("digest").removePrefix("sha256:")
                    expectedSize = asset.optLong("size", 0L)
                    break
                }
            }
            val downloadUrl = assetUrl ?: throw IllegalStateException(
                "The latest release does not contain $ASSET_NAME"
            )
            if (!downloadUrl.startsWith("https://github.com/")) {
                throw IllegalStateException("Unexpected engine download URL")
            }

            onStage("Downloading $ASSET_NAME...")
            val zipFile = File(context.cacheDir, "engine-download.tmp")
            connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ELauncher-Android")
            }
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Engine download failed: HTTP ${connection.responseCode}")
            }
            val total = connection.contentLengthLong.takeIf { it > 0L } ?: expectedSize
            val started = System.currentTimeMillis()
            var downloaded = 0L
            var lastReport = started
            zipFile.outputStream().buffered().use { output ->
                BufferedInputStream(connection.inputStream).use { input ->
                    val buffer = ByteArray(32768)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 350L || (total > 0L && downloaded >= total)) {
                            val elapsed = ((now - started).coerceAtLeast(1L)) / 1000.0
                            val speed = (downloaded / elapsed).toLong()
                            val remaining = if (total > downloaded && speed > 0L) {
                                (total - downloaded + speed - 1L) / speed
                            } else 0L
                            onProgress(Progress(downloaded, total, speed, remaining))
                            lastReport = now
                        }
                    }
                }
            }
            connection.disconnect()
            connection = null

            if (expectedSize > 0L && zipFile.length() != expectedSize) {
                throw IllegalStateException("Downloaded ZIP size does not match GitHub release")
            }
            if (expectedZipHash.isNotBlank() &&
                !sha256(zipFile).equals(expectedZipHash, ignoreCase = true)) {
                throw IllegalStateException("Engine ZIP SHA-256 verification failed")
            }

            onStage("Verifying and extracting engine...")
            val tempDir = File(context.filesDir, "engine-install.tmp")
            deleteRecursively(tempDir)
            if (!tempDir.mkdirs() && !tempDir.isDirectory) {
                throw IllegalStateException("Could not create engine install directory")
            }

            var libraryFile: File? = null
            var checksumText = ""
            var versionText = ""
            ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val name = entry.name.substringAfterLast('/')
                        when (name) {
                            LIBRARY_NAME -> {
                                val out = File(tempDir, LIBRARY_NAME)
                                FileOutputStream(out).use { output -> zip.copyTo(output) }
                                libraryFile = out
                            }
                            "SHA256SUMS.txt" -> checksumText = zip.readBytes().toString(Charsets.UTF_8)
                            "version.json" -> versionText = zip.readBytes().toString(Charsets.UTF_8)
                        }
                    }
                    zip.closeEntry()
                }
            }
            val library = libraryFile ?: throw IllegalStateException("Engine ZIP is missing $LIBRARY_NAME")
            if (checksumText.isBlank()) throw IllegalStateException("Engine ZIP is missing SHA256SUMS.txt")
            val expectedLibraryHash = checksumText.trim().split(Regex("\\s+")).firstOrNull()
                ?: throw IllegalStateException("Invalid engine checksum file")
            if (!sha256(library).equals(expectedLibraryHash, ignoreCase = true)) {
                throw IllegalStateException("Native library SHA-256 verification failed")
            }
            val packageVersion = if (versionText.isNotBlank()) {
                normalizeVersion(JSONObject(versionText).optString("version", version))
            } else version
            // Persist the metadata that startup uses to compare installed vs latest.
            File(tempDir, "version.json").writeText(
                JSONObject().put("version", packageVersion).put("platform", "android")
                    .put("abi", "arm64-v8a").toString()
            )
            File(tempDir, "installed-version.txt").writeText(packageVersion)

            // Android 14+ requires dynamically loaded code files to be read-only.
            if (!library.setReadOnly()) {
                throw IllegalStateException("Could not mark native engine read-only")
            }

            onStage("Installing verified engine...")
            val installDir = File(context.filesDir, "engine/current")
            val parent = installDir.parentFile ?: throw IllegalStateException("Invalid install path")
            if (!parent.exists() && !parent.mkdirs()) {
                throw IllegalStateException("Could not create engine storage")
            }
            val backupDir = File(context.filesDir, "engine/previous")
            deleteRecursively(backupDir)
            if (installDir.exists() && !installDir.renameTo(backupDir)) {
                throw IllegalStateException("Could not prepare previous engine")
            }
            if (!tempDir.renameTo(installDir)) {
                if (backupDir.exists()) backupDir.renameTo(installDir)
                throw IllegalStateException("Could not activate downloaded engine")
            }
            deleteRecursively(backupDir)
            zipFile.delete()
            onSuccess(File(installDir, LIBRARY_NAME), packageVersion)
        } catch (error: Exception) {
            onError(error.message ?: "Engine installation failed")
        } finally {
            connection?.disconnect()
        }
    }

    private fun normalizeVersion(value: String): String =
        value.trim().removePrefix("engine-").removePrefix("v")

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(32768)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun deleteRecursively(file: File) {
        if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
        file.delete()
    }
}
