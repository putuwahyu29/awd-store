package com.awd.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {

    @Test
    fun `katalog bawaan hanya Awd Store`() {
        assertEquals(1, CATALOG.size)
        assertEquals("com.awd.store", CATALOG.single().packageName)
        assertTrue(CATALOG.single().isSelf)
    }

    @Test
    fun `banding versi`() {
        assertTrue(compareVersions("1.0.5", "1.0.3") > 0)
        assertTrue(compareVersions("v1.1.0", "1.0.9") > 0)
        assertTrue(compareVersions("1.0", "1.0.0") == 0)
        assertTrue(compareVersions("2.0.0", "10.0.0") < 0)
        assertTrue(isUpdateAvailable("1.0.3", "1.0.5"))
        assertFalse(isUpdateAvailable("1.0.5", "1.0.5"))
        assertFalse(isUpdateAvailable(null, "1.0.5"))
        assertFalse(isUpdateAvailable("1.0.5", null))
    }

    private fun asset(name: String, size: Long = 1_000_000) =
        ReleaseAsset(name, size, 0, "https://example.com/$name")

    @Test
    fun `pilih apk universal di atas abi dan debug diabaikan`() {
        val assets = listOf(
            asset("app-arm64-v8a-release.apk"),
            asset("app-universal-release.apk"),
            asset("app-debug.apk"),
            asset("notes.txt"),
        )
        val picked = pickApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("app-universal-release.apk", picked?.name)
    }

    @Test
    fun `pilih abi yang cocok dan tolak abi asing`() {
        val assets = listOf(
            asset("app-x86_64-release.apk"),
            asset("app-arm64-v8a-release.apk"),
        )
        val picked = pickApkAsset(assets, listOf("arm64-v8a"))
        assertEquals("app-arm64-v8a-release.apk", picked?.name)
        assertNull(pickApkAsset(listOf(asset("app-x86_64.apk")), listOf("arm64-v8a")))
        assertNull(pickApkAsset(listOf(asset("app-wear.apk")), listOf("arm64-v8a")))
        assertNull(pickApkAsset(emptyList(), listOf("arm64-v8a")))
    }

    @Test
    fun `parse rilis github`() {
        val json = """
            {
              "tag_name": "v1.0.5",
              "name": "HuaFace Studio v1.0.5",
              "body": "## Yang baru\n- **Perbaikan** koneksi",
              "published_at": "2026-12-30T04:15:00Z",
              "html_url": "https://github.com/putuwahyu29/huaface/releases/tag/v1.0.5",
              "assets": [
                {"name":"HuaFace-v1.0.5.apk","size":5242880,"download_count":123,
                 "browser_download_url":"https://example.com/a.apk",
                 "digest":"sha256:abc"}
              ]
            }
        """.trimIndent()
        val release = GitHubClient.parseRelease(json)!!
        assertEquals("1.0.5", release.version)
        assertEquals(1, release.assets.size)
        assertEquals(123L, release.assets[0].downloadCount)
        assertEquals("30 Des 2026", formatReleaseDate(release.publishedAt))
        assertTrue(cleanReleaseNotes(release.notes).contains("Perbaikan koneksi"))
    }

    @Test
    fun totalDownloadsSumsAllReleasesApkOnly() {
        val json = """
            [
              {"assets":[
                {"name":"app-v2.apk","download_count":10},
                {"name":"app-v2-debug.apk","download_count":99},
                {"name":"notes.txt","download_count":50}]},
              {"assets":[{"name":"app-v1.apk","download_count":7}]}
            ]
        """.trimIndent()
        assertEquals(17L, GitHubClient.parseTotalDownloads(json))
    }

    @Test
    fun remoteCatalogParsesBilingualAndMerges() {
        val json = """
            {"apps":[
              {"name":"Baru","repo":"baru-android","package":"com.awd.baru",
               "category":"Sistem","categoryEn":"System",
               "tagline":"Aplikasi baru","taglineEn":"New app",
               "description":"Deskripsi","descriptionEn":"Description",
               "accent":"#123456","homepage":"https://example.com",
               "screenshots":["https://example.com/a.jpg","http://x/b.jpg"],
               "icon":"https://example.com/logo.png"},
              {"name":"Rusak","repo":"../jahat","package":"bukan package"}
            ]}
        """.trimIndent()
        val apps = RemoteCatalog.parse(json)!!
        assertEquals(1, apps.size)
        assertEquals("New app", apps[0].taglineFor(AppLanguage.ENGLISH))
        assertEquals("Aplikasi baru", apps[0].taglineFor(AppLanguage.INDONESIAN))
        assertEquals(1, apps[0].screenshots.size)
        assertEquals("https://example.com/logo.png", apps[0].icon)
        // entri Awd Store sendiri selalu dipertahankan
        val merged = RemoteCatalog.merge(apps)
        assertEquals(2, merged.size)
        assertEquals("com.awd.store", merged.last().packageName)
    }
}
