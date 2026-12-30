package com.awd.store

/**
 * Katalog aplikasi Awd Store.
 *
 * Sumber kebenaran versi terbaru adalah GitHub Releases di repo
 * masing-masing (akun [GITHUB_OWNER]). Katalog ini hanya memuat
 * identitas aplikasi: nama, repo, package name, dan deskripsi.
 * Menambah aplikasi baru cukup menambah satu entri di [CATALOG]
 * (dan satu baris <package> di AndroidManifest <queries>).
 */
const val GITHUB_OWNER = "putuwahyu29"
const val DEVELOPER_NAME = "I Putu Agus Wahyu Dupayana"

data class CatalogApp(
    val name: String,
    val repo: String,
    val packageName: String,
    val category: String,
    val tagline: String,
    val description: String,
    /** Warna aksen kartu (ARGB) bila ikon aplikasi belum terpasang. */
    val accent: Long,
    /** Homepage resmi aplikasi, null bila belum ada. */
    val categoryEn: String? = null,
    val taglineEn: String? = null,
    val descriptionEn: String? = null,
    val homepage: String? = null,
    /** Tangkapan layar versi Android dari homepage resmi. */
    val screenshots: List<String> = emptyList(),
    /** Logo asli aplikasi (https atau data:image), null bila belum ada. */
    val icon: String? = null,
    val isSelf: Boolean = false,
) {
    val repoUrl: String get() = "https://github.com/$GITHUB_OWNER/$repo"
}

/**
 * Katalog bawaan: hanya Awd Store sendiri.
 * Aplikasi lain datang dari catalog.json di GitHub (lihat RemoteCatalog),
 * jadi menambah aplikasi tidak perlu build ulang.
 */
val CATALOG: List<CatalogApp> = listOf(
    CatalogApp(
        name = "Awd Store",
        repo = "awd-store",
        packageName = "com.awd.store",
        category = "Sistem",
        tagline = "Toko aplikasi resmi",
        description = "Semua aplikasi dalam satu tempat: cek pembaruan, " +
            "unduh, pasang, perbarui, dan hapus langsung dari rilis GitHub " +
            "resmi tanpa perlu membuka browser.",
        accent = 0xFF0B3D91,
        categoryEn = "System",
        taglineEn = "The official app store",
        descriptionEn = "All apps in one place: check for updates, " +
            "download, install, update, and uninstall straight from " +
            "official GitHub releases without opening a browser.",
        isSelf = true,
    ),
)

/** Satu file APK pada rilis GitHub. */
data class ReleaseAsset(
    val name: String,
    val sizeBytes: Long,
    val downloadCount: Long,
    val downloadUrl: String,
    /** "sha256:..." bila GitHub menyediakannya, null bila tidak. */
    val digest: String? = null,
)

/** Rilis terbaru satu repo menurut GitHub Releases. */
data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val assets: List<ReleaseAsset>,
) {
    /** Versi bersih dari tag, mis. "v1.0.5" -> "1.0.5". */
    val version: String get() = normalizeVersion(tag)
}

/** Keadaan aplikasi di perangkat ini. */
data class InstalledInfo(
    val versionName: String,
    val versionCode: Long,
)

fun normalizeVersion(raw: String): String =
    raw.trim().removePrefix("v").removePrefix("V").trim()

/**
 * Bandingkan dua versi "1.0.5" gaya semver longgar.
 * Bagian non-angka diabaikan, segmen yang hilang dianggap 0.
 * Return >0 bila [a] lebih baru dari [b], <0 bila lebih lama, 0 bila sama.
 */
fun compareVersions(a: String, b: String): Int {
    fun parts(v: String): List<Int> =
        normalizeVersion(v).split('.', '-', '_', '+')
            .map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val pa = parts(a)
    val pb = parts(b)
    val n = maxOf(pa.size, pb.size)
    for (i in 0 until n) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

fun isUpdateAvailable(installedVersion: String?, latestVersion: String?): Boolean {
    if (installedVersion.isNullOrBlank() || latestVersion.isNullOrBlank()) return false
    return compareVersions(latestVersion, installedVersion) > 0
}

/**
 * Pilih asset APK terbaik untuk perangkat ini dari sebuah rilis.
 *
 * Aturan: hanya .apk; hindari debug, wear/watch/hap, dan arsitektur yang
 * tidak cocok; utamakan universal, lalu ABI utama perangkat.
 */
fun pickApkAsset(assets: List<ReleaseAsset>, supportedAbis: List<String>): ReleaseAsset? {
    val apks = assets.filter { it.name.lowercase().endsWith(".apk") }
    if (apks.isEmpty()) return null

    fun score(asset: ReleaseAsset): Int {
        val n = asset.name.lowercase()
        var s = 0
        if ("debug" in n) s -= 100
        if ("wear" in n || "watch" in n || n.endsWith(".hap")) s -= 100
        if ("unsigned" in n) s -= 50
        if ("universal" in n) s += 40
        // Kesesuaian ABI
        val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        val namedAbi = knownAbis.firstOrNull { it in n }
        if (namedAbi != null) {
            val idx = supportedAbis.indexOf(namedAbi)
            if (idx >= 0) s += 30 - idx * 5 else s -= 100
        }
        if ("release" in n) s += 10
        return s
    }

    return apks.maxWithOrNull(compareBy<ReleaseAsset> { score(it) }.thenBy { it.sizeBytes })
        ?.takeIf { score(it) > -100 }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "-"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "$bytes B" else String.format("%.1f %s", value, units[unit])
}

fun formatCount(count: Long, english: Boolean = false): String = when {
    count >= 1_000_000 ->
        String.format("%.1f %s", count / 1_000_000.0, if (english) "M" else "jt")
    count >= 1_000 ->
        String.format("%.1f %s", count / 1_000.0, if (english) "K" else "rb")
    else -> count.toString()
}

/** "2026-12-30T04:15:00Z" -> "30 Des 2026". Gagal parse: kembalikan apa adanya. */
fun formatReleaseDate(iso: String, english: Boolean = false): String {
    if (iso.length < 10) return iso
    val months = if (english) arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    ) else arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )
    return try {
        val year = iso.substring(0, 4)
        val month = iso.substring(5, 7).toInt()
        val day = iso.substring(8, 10).toInt()
        "$day ${months[month - 1]} $year"
    } catch (e: Exception) {
        iso.take(10)
    }
}

/** Bersihkan markdown ringan pada catatan rilis agar enak dibaca. */
fun cleanReleaseNotes(raw: String): String {
    if (raw.isBlank()) return ""
    return raw.lines()
        .map { line ->
            var l = line.trim()
            l = l.removePrefix("### ").removePrefix("## ").removePrefix("# ")
            l = l.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            l = l.replace(Regex("\\[(.+?)]\\(.+?\\)"), "$1")
            l = l.replace("`", "")
            if (l.startsWith("- ") || l.startsWith("* ")) l = "• " + l.drop(2)
            l
        }
        .filter { it.isNotBlank() && !it.startsWith("Full Changelog", ignoreCase = true) }
        .joinToString("\n")
        .trim()
}

fun CatalogApp.taglineFor(language: AppLanguage): String =
    if (language == AppLanguage.ENGLISH)
        taglineEn ?: tagline
    else tagline

fun CatalogApp.descriptionFor(language: AppLanguage): String =
    if (language == AppLanguage.ENGLISH)
        descriptionEn ?: description
    else description

fun CatalogApp.categoryFor(language: AppLanguage, strings: UiStrings): String =
    if (language == AppLanguage.ENGLISH)
        categoryEn ?: strings.categoryName(category)
    else category
