package com.awd.store

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Katalog dinamis dari repo Awd Store sendiri.
 *
 * Tambah/ubah/hapus aplikasi cukup mengedit `catalog.json` di repo
 * `putuwahyu29/awd-store` — pengguna menerima perubahan itu tanpa
 * memasang ulang Awd Store. Deskripsi dua bahasa (Indonesia/Inggris)
 * mengikuti bahasa yang dipilih pengguna.
 *
 * Bila file belum ada / jaringan gagal, katalog bawaan [CATALOG]
 * tetap dipakai, jadi aplikasi selalu berfungsi offline.
 */
object RemoteCatalog {
    const val CATALOG_URL =
        "https://raw.githubusercontent.com/$GITHUB_OWNER/awd-store/main/catalog.json"

    /** Ambil catalog.json terbaru; null bila gagal (pakai cache/bawaan). */
    fun fetch(): Pair<List<CatalogApp>, String>? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(CATALOG_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "AwdStore/1.0.0 (Android)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val apps = parse(body)
            if (apps.isNullOrEmpty()) null else apps to body
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Parse catalog.json:
     * { "apps": [ { "name", "repo", "package", "category",
     *   "categoryEn", "tagline", "taglineEn", "description",
     *   "descriptionEn", "accent" (#RRGGBB), "homepage",
     *   "screenshots": [url...] } ] }
     * Entri tidak valid dilewati.
     */
    fun parse(json: String): List<CatalogApp>? = try {
        val root = JSONObject(json)
        val arr = root.optJSONArray("apps") ?: return null
        val apps = mutableListOf<CatalogApp>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            fun text(key: String): String =
                if (o.isNull(key)) "" else o.optString(key).trim()
            val name = text("name")
            val repo = text("repo")
            val pkg = text("package")
            if (name.isBlank()) continue
            if (!repo.matches(Regex("[A-Za-z0-9._-]+"))) continue
            if (!pkg.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+"))) {
                continue
            }
            val screenshots = mutableListOf<String>()
            o.optJSONArray("screenshots")?.let { shots ->
                for (j in 0 until shots.length()) {
                    val url = shots.optString(j).trim()
                    if (url.startsWith("https://")) screenshots += url
                }
            }
            val accent = text("accent").removePrefix("#")
                .toLongOrNull(16)?.let { 0xFF000000L or it } ?: 0xFF0B3D91L
            apps += CatalogApp(
                name = name,
                repo = repo,
                packageName = pkg,
                category = text("category").ifBlank { "Lainnya" },
                tagline = text("tagline"),
                description = text("description"),
                accent = accent,
                categoryEn = text("categoryEn").ifBlank { null },
                taglineEn = text("taglineEn").ifBlank { null },
                descriptionEn = text("descriptionEn").ifBlank { null },
                homepage = text("homepage")
                    .takeIf { it.startsWith("https://") },
                screenshots = screenshots,
                icon = text("icon")?.takeIf {
                    it.startsWith("https://") || it.startsWith("data:image/")
                },
                isSelf = pkg == "com.awd.store",
            )
        }
        apps.distinctBy { it.packageName }.ifEmpty { null }
    } catch (e: Exception) {
        null
    }

    /**
     * Katalog jarak jauh menggantikan bawaan (tambah/ubah/hapus
     * berlaku), tetapi entri Awd Store sendiri selalu dipertahankan
     * agar pembaruan dirinya tetap bisa dicek.
     */
    fun merge(remote: List<CatalogApp>): List<CatalogApp> {
        if (remote.any { it.packageName == "com.awd.store" }) return remote
        val self = CATALOG.first { it.packageName == "com.awd.store" }
        return remote + self
    }
}
