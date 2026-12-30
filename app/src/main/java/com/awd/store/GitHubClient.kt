package com.awd.store

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Klien GitHub Releases publik (tanpa token).
 *
 * Hanya membaca rilis repo milik [GITHUB_OWNER] dan mengunduh asset APK
 * dari URL unduhan resmi yang dikembalikan API GitHub.
 */
object GitHubClient {

    private const val API_BASE = "https://api.github.com"
    private const val USER_AGENT = "AwdStore/1.0.0 (Android)"

    sealed class FetchResult {
        data class Ok(val release: ReleaseInfo, val rawJson: String) : FetchResult()
        /** Repo belum punya rilis (404) — bukan error jaringan. */
        object NoRelease : FetchResult()
        data class Error(val message: String) : FetchResult()
    }

    fun fetchLatestRelease(repo: String): FetchResult {
        val url = URL("$API_BASE/repos/$GITHUB_OWNER/$repo/releases/latest")
        var conn: HttpURLConnection? = null
        return try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            when (conn.responseCode) {
                200 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val release = parseRelease(body)
                    if (release != null) FetchResult.Ok(release, body)
                    else FetchResult.Error("Data rilis tidak terbaca")
                }
                404 -> FetchResult.NoRelease
                403, 429 -> FetchResult.Error("Batas permintaan GitHub tercapai, coba lagi nanti")
                else -> FetchResult.Error("GitHub menjawab ${conn.responseCode}")
            }
        } catch (e: Exception) {
            FetchResult.Error("Tidak bisa menghubungi GitHub (${e.message ?: "jaringan"})")
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Total unduhan APK dari SEMUA rilis repo (bukan hanya rilis terbaru).
     * Mengembalikan null bila gagal; pemanggil memakai angka lama/cache.
     */
    fun fetchTotalDownloads(repo: String): Long? {
        val url = URL("$API_BASE/repos/$GITHUB_OWNER/$repo/releases?per_page=100")
        var conn: HttpURLConnection? = null
        return try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            if (conn.responseCode == 200) {
                parseTotalDownloads(
                    conn.inputStream.bufferedReader().use { it.readText() }
                )
            } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Jumlah download_count semua asset APK di daftar rilis. */
    fun parseTotalDownloads(json: String): Long? = try {
        val releases = JSONArray(json)
        var total = 0L
        for (i in 0 until releases.length()) {
            val assets = releases.getJSONObject(i).optJSONArray("assets")
                ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                val name = a.optString("name").lowercase()
                if (name.endsWith(".apk") && "debug" !in name) {
                    total += a.optLong("download_count")
                }
            }
        }
        total
    } catch (e: Exception) {
        null
    }

    fun parseRelease(json: String): ReleaseInfo? = try {
        val obj = JSONObject(json)
        val assetsJson = obj.optJSONArray("assets")
        val assets = mutableListOf<ReleaseAsset>()
        if (assetsJson != null) {
            for (i in 0 until assetsJson.length()) {
                val a = assetsJson.getJSONObject(i)
                assets += ReleaseAsset(
                    name = a.optString("name"),
                    sizeBytes = a.optLong("size"),
                    downloadCount = a.optLong("download_count"),
                    downloadUrl = a.optString("browser_download_url"),
                    digest = a.optString("digest").takeIf { it.isNotBlank() },
                )
            }
        }
        fun text(key: String): String =
            if (obj.isNull(key)) "" else obj.optString(key)
        ReleaseInfo(
            tag = text("tag_name"),
            title = text("name"),
            notes = text("body"),
            publishedAt = text("published_at"),
            htmlUrl = text("html_url"),
            assets = assets,
        )
    } catch (e: Exception) {
        null
    }

    /**
     * Unduh [asset] ke cache internal aplikasi.
     * [onProgress] dipanggil dengan 0f..1f (atau -1f bila ukuran tak diketahui).
     * Mengembalikan file hasil unduhan; melempar Exception bila gagal atau
     * checksum SHA-256 dari GitHub tidak cocok.
     */
    fun downloadApk(
        context: Context,
        app: CatalogApp,
        asset: ReleaseAsset,
        onProgress: (Float) -> Unit,
    ): File {
        require(asset.downloadUrl.startsWith("https://")) { "URL unduhan tidak aman" }
        val dir = File(context.cacheDir, "apks").apply { mkdirs() }
        val target = File(dir, asset.name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        val tmp = File(dir, target.name + ".part")

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/octet-stream")
            }
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Unduhan gagal (HTTP ${conn.responseCode})")
            }
            val total = if (asset.sizeBytes > 0) asset.sizeBytes else conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val pct = (downloaded * 100 / total).toInt()
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct / 100f)
                            }
                        } else {
                            onProgress(-1f)
                        }
                    }
                }
            }

            // Verifikasi checksum bila GitHub menyediakannya.
            val expected = asset.digest
                ?.removePrefix("sha256:")
                ?.lowercase()
                ?.takeIf { it.length == 64 }
            if (expected != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (actual != expected) {
                    tmp.delete()
                    throw IllegalStateException(
                        "Checksum APK tidak cocok, unduhan dibatalkan demi keamanan"
                    )
                }
            }

            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            onProgress(1f)
            return target
        } catch (e: Exception) {
            tmp.delete()
            throw e
        } finally {
            conn?.disconnect()
        }
    }
}
