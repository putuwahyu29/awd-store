package com.awd.store

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------
// Keadaan per aplikasi
// ---------------------------------------------------------------------------

data class AppState(
    val app: CatalogApp,
    val release: ReleaseInfo? = null,
    val installed: InstalledInfo? = null,
    val checking: Boolean = false,
    val noRelease: Boolean = false,
    val error: String? = null,
    /** null = tidak sedang mengunduh; -1f = ukuran tak diketahui. */
    val downloadProgress: Float? = null,
    /** Total unduhan APK dari semua versi rilis. */
    val totalDownloads: Long? = null,
) {
    val asset: ReleaseAsset?
        get() = release?.let { pickApkAsset(it.assets, Build.SUPPORTED_ABIS.toList()) }
    val latestVersion: String? get() = release?.version?.takeIf { it.isNotBlank() }
    val updateAvailable: Boolean
        get() = isUpdateAvailable(installed?.versionName, latestVersion) && asset != null
    val isInstalled: Boolean get() = installed != null
}

// ---------------------------------------------------------------------------
// Pengendali toko: cek rilis, unduh, pasang, perbarui semua
// ---------------------------------------------------------------------------

class StoreController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    val states = mutableStateListOf<AppState>()
    var checkingAll by mutableStateOf(false)
        private set
    var lastCheckedAt by mutableStateOf<Long?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var strings: UiStrings = IndonesianStrings

    private val prefs = context.getSharedPreferences("awd_store", Context.MODE_PRIVATE)
    private val updateQueue = mutableStateListOf<String>()
    private var awaitingInstallerReturn = false
    var isForeground = true

    val updateCount: Int get() = states.count { it.updateAvailable }
    val installedCount: Int get() = states.count { it.isInstalled }

    init {
        lastCheckedAt = prefs.getLong("last_checked", 0L).takeIf { it > 0 }
        // Katalog dinamis terakhir yang berhasil diambil, bila ada.
        val cachedCatalog = prefs.getString("remote_catalog", null)
            ?.let { RemoteCatalog.parse(it) }
            ?.let { RemoteCatalog.merge(it) }
        (cachedCatalog ?: CATALOG).forEach { app ->
            val cached = prefs.getString("release_${app.repo}", null)
                ?.let { GitHubClient.parseRelease(it) }
            states += AppState(
                app = app,
                totalDownloads = prefs.getLong("total_downloads_${app.repo}", -1L)
                    .takeIf { it >= 0 },
                release = cached,
                installed = DeviceApps.installedInfo(context, app.packageName),
                checking = cached == null,
            )
        }
    }

    private fun updateState(packageName: String, transform: (AppState) -> AppState) {
        val idx = states.indexOfFirst { it.app.packageName == packageName }
        if (idx >= 0) states[idx] = transform(states[idx])
    }

    /** Terapkan katalog baru, pertahankan keadaan tiap aplikasi. */
    private fun applyCatalog(apps: List<CatalogApp>) {
        val old = states.associateBy { it.app.packageName }
        val merged = apps.map { app ->
            val prev = old[app.packageName]
            if (prev != null && prev.app.repo == app.repo) {
                prev.copy(app = app)
            } else {
                AppState(
                    app = app,
                    totalDownloads = prefs
                        .getLong("total_downloads_${app.repo}", -1L)
                        .takeIf { it >= 0 },
                    release = prefs.getString("release_${app.repo}", null)
                        ?.let { GitHubClient.parseRelease(it) },
                    installed = DeviceApps.installedInfo(context, app.packageName),
                    checking = true,
                )
            }
        }
        states.clear()
        states.addAll(merged)
    }

    fun stateOf(packageName: String): AppState? =
        states.firstOrNull { it.app.packageName == packageName }

    fun refreshInstalled() {
        states.forEach { state ->
            val now = DeviceApps.installedInfo(context, state.app.packageName)
            if (now != state.installed) {
                updateState(state.app.packageName) { it.copy(installed = now) }
            }
        }
    }

    /** Cek rilis terbaru semua aplikasi ke GitHub. */
    fun checkForUpdates() {
        if (checkingAll) return
        checkingAll = true
        states.forEach { updateState(it.app.packageName) { s -> s.copy(checking = true) } }
        scope.launch {
            // Katalog dinamis dulu: tambah/ubah/hapus aplikasi dan
            // deskripsi dua bahasa berlaku tanpa build ulang.
            val remote = withContext(Dispatchers.IO) { RemoteCatalog.fetch() }
            if (remote != null) {
                prefs.edit().putString("remote_catalog", remote.second).apply()
                applyCatalog(RemoteCatalog.merge(remote.first))
            }
            val apps = states.map { it.app }
            val results = withContext(Dispatchers.IO) {
                apps.map { app ->
                    async {
                        Triple(
                            app,
                            GitHubClient.fetchLatestRelease(app.repo),
                            GitHubClient.fetchTotalDownloads(app.repo)
                        )
                    }
                }.awaitAll()
            }
            var anyError = false
            results.forEach { (app, result, totalDownloads) ->
                if (totalDownloads != null) {
                    prefs.edit()
                        .putLong("total_downloads_${app.repo}", totalDownloads)
                        .apply()
                    updateState(app.packageName) {
                        it.copy(totalDownloads = totalDownloads)
                    }
                }
                when (result) {
                    is GitHubClient.FetchResult.Ok -> {
                        prefs.edit().putString("release_${app.repo}", result.rawJson).apply()
                        updateState(app.packageName) {
                            it.copy(release = result.release, checking = false,
                                noRelease = false, error = null)
                        }
                    }
                    GitHubClient.FetchResult.NoRelease -> updateState(app.packageName) {
                        it.copy(checking = false, noRelease = true, error = null)
                    }
                    is GitHubClient.FetchResult.Error -> {
                        anyError = true
                        updateState(app.packageName) {
                            it.copy(checking = false, error = result.message)
                        }
                    }
                }
            }
            refreshInstalled()
            lastCheckedAt = System.currentTimeMillis()
            prefs.edit().putLong("last_checked", lastCheckedAt ?: 0L).apply()
            checkingAll = false
            message = when {
                anyError && states.all { it.release == null } ->
                    strings.githubUnreachable
                updateCount > 0 -> strings.updatesAvailableMsg(updateCount)
                else -> strings.allLatestMsg
            }
        }
    }

    /**
     * Unduh lalu serahkan ke installer sistem.
     * Pemanggil wajib memastikan izin instal sudah diberikan.
     */
    fun downloadAndInstall(state: AppState) {
        val asset = state.asset ?: run {
            message = strings.noApkInRelease(state.app.name)
            return
        }
        if (state.downloadProgress != null) return
        updateState(state.app.packageName) { it.copy(downloadProgress = 0f, error = null) }
        // Unduhan jalan di foreground service: tetap berlanjut di latar
        // belakang dengan notifikasi progres dan notifikasi selesai.
        DownloadEvents.listener = { packageName, progress, error ->
            var handled = false
            scope.launch(Dispatchers.Main) {
                val current = stateOf(packageName)
                when {
                    error != null -> {
                        updateState(packageName) { it.copy(downloadProgress = null) }
                        if (current != null) {
                            message = strings.downloadFailed(current.app.name, error)
                        }
                    }
                    progress != null ->
                        updateState(packageName) { it.copy(downloadProgress = progress) }
                    else -> {
                        updateState(packageName) { it.copy(downloadProgress = null) }
                        val file = current?.asset?.let { a ->
                            java.io.File(
                                java.io.File(context.cacheDir, "apks"),
                                a.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                            )
                        }
                        if (isForeground && file != null && file.exists()) {
                            awaitingInstallerReturn = true
                            DeviceApps.launchInstaller(context, file)
                        }
                    }
                }
            }
            handled = isForeground
            handled
        }
        DownloadService.start(
            context, state.app, asset,
            english = strings === EnglishStrings,
        )
    }

    /** Perbarui semua aplikasi yang punya pembaruan, satu per satu. */
    fun updateAll() {
        val pending = states.filter { it.updateAvailable }.map { it.app.packageName }
        if (pending.isEmpty()) {
            message = strings.noUpdatesMsg
            return
        }
        updateQueue.clear()
        updateQueue.addAll(pending)
        processNextInQueue()
    }

    private fun processNextInQueue() {
        val next = updateQueue.firstOrNull() ?: return
        val state = stateOf(next)
        if (state == null || !state.updateAvailable) {
            updateQueue.remove(next)
            processNextInQueue()
            return
        }
        updateQueue.remove(next)
        downloadAndInstall(state)
    }

    /** Dipanggil tiap aplikasi kembali ke depan (sesudah installer/hapus). */
    fun onResume() {
        refreshInstalled()
        if (awaitingInstallerReturn) {
            awaitingInstallerReturn = false
            if (updateQueue.isNotEmpty()) {
                // Beri jeda singkat agar status terpasang terbaca segar.
                scope.launch {
                    kotlinx.coroutines.delay(600)
                    refreshInstalled()
                    processNextInQueue()
                }
            }
        }
    }

    fun uninstall(state: AppState) {
        awaitingInstallerReturn = true
        DeviceApps.launchUninstall(context, state.app.packageName)
    }
}

// ---------------------------------------------------------------------------
// Activity & tema
// ---------------------------------------------------------------------------

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("awd_store", MODE_PRIVATE)
        setContent {
            var themeMode by remember {
                mutableStateOf(
                    runCatching {
                        ThemeMode.valueOf(prefs.getString("theme", "SYSTEM") ?: "SYSTEM")
                    }.getOrDefault(ThemeMode.SYSTEM)
                )
            }
            var language by remember {
                mutableStateOf(
                    runCatching {
                        AppLanguage.valueOf(
                            prefs.getString("language", "INDONESIAN") ?: "INDONESIAN"
                        )
                    }.getOrDefault(AppLanguage.INDONESIAN)
                )
            }
            AwdStoreTheme(themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CompositionLocalProvider(
                        LocalStrings provides stringsFor(language),
                        LocalLanguage provides language
                    ) {
                    StoreScreen(
                        themeMode = themeMode,
                        language = language,
                        onThemeChange = {
                            themeMode = it
                            prefs.edit().putString("theme", it.name).apply()
                        },
                        onLanguageChange = {
                            language = it
                            prefs.edit().putString("language", it.name).apply()
                        }
                    )
                    }
                }
            }
        }
    }
}

@Composable
fun AwdStoreTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) {
        darkColorScheme(
            primary = Color(0xFF8AB4F8),
            onPrimary = Color(0xFF0B2A5B),
            primaryContainer = Color(0xFF123A7A),
            onPrimaryContainer = Color(0xFFD3E3FD),
            secondary = Color(0xFF7FD4FF),
            background = Color(0xFF0B1220),
            surface = Color(0xFF131C2E),
            surfaceVariant = Color(0xFF1D2942),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0B3D91),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E3FD),
            onPrimaryContainer = Color(0xFF0B2A5B),
            secondary = Color(0xFF0277BD),
            background = Color(0xFFF4F7FC),
            surface = Color.White,
            surfaceVariant = Color(0xFFE8EEF7),
        )
    }
    // Ikon status bar & navigation bar mengikuti tema aplikasi,
    // bukan tema sistem: gelap di mode terang, terang di mode gelap.
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
            ?: return@SideEffect
        window.statusBarColor = colors.background.toArgb()
        window.navigationBarColor = colors.background.toArgb()
        @Suppress("DEPRECATION")
        var flags = view.systemUiVisibility
        flags = if (dark) {
            flags and android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        } else {
            flags or android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        @Suppress("DEPRECATION")
        view.systemUiVisibility = flags
    }
    MaterialTheme(colorScheme = colors, content = content)
}

fun iconFor(app: CatalogApp): ImageVector = when (app.packageName) {
    "com.awd.wristroute" -> StoreIcons.MapPin
    "com.awd.watchshutter" -> StoreIcons.Camera
    "com.awd.huaface" -> StoreIcons.Watch
    "com.awd.teledrive" -> StoreIcons.Cloud
    "com.awd.telephoto" -> StoreIcons.Photo
    "com.awd.driverouter" -> StoreIcons.Folder
    "com.awd.r2cloud" -> StoreIcons.Storage
    else -> StoreIcons.Store
}

enum class StoreTab { EXPLORE, INSTALLED, UPDATES }

fun StoreTab.label(strings: UiStrings): String = when (this) {
    StoreTab.EXPLORE -> strings.explore
    StoreTab.INSTALLED -> strings.installedTab
    StoreTab.UPDATES -> strings.updatesTab
}

// ---------------------------------------------------------------------------
// Layar utama
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StoreScreen(
    themeMode: ThemeMode,
    language: AppLanguage,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val strings = stringsFor(language)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { StoreController(context.applicationContext, scope) }
    val snackbar = remember { SnackbarHostState() }

    var tab by remember { mutableStateOf(StoreTab.EXPLORE) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingInstall by remember { mutableStateOf<AppState?>(null) }
    var pendingUninstall by remember { mutableStateOf<AppState?>(null) }
    var showInstallPermission by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                controller.isForeground = true
                controller.onResume()
            }
            if (event == Lifecycle.Event.ON_PAUSE) controller.isForeground = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(language) { controller.strings = strings }
    LaunchedEffect(Unit) { controller.checkForUpdates() }
    LaunchedEffect(controller.message) {
        controller.message?.let {
            snackbar.showSnackbar(it)
            controller.message = null
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    fun ensureNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun requestInstall(state: AppState) {
        ensureNotificationPermission()
        if (DeviceApps.canInstall(context)) {
            controller.downloadAndInstall(state)
        } else {
            pendingInstall = state
            showInstallPermission = true
        }
    }

    fun requestUpdateAll() {
        ensureNotificationPermission()
        if (DeviceApps.canInstall(context)) {
            controller.updateAll()
        } else {
            pendingInstall = null
            showInstallPermission = true
        }
    }

    val selected = selectedPackage?.let { controller.stateOf(it) }
    BackHandler(enabled = selected != null) { selectedPackage = null }

    Scaffold(
        topBar = {
            if (selected != null) {
                // Halaman detail: satu top bar saja, tombol kembali di sini
                TopAppBar(
                    title = {
                        Text(
                            selected.app.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { selectedPackage = null }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            DeviceApps.openUrl(context, selected.app.repoUrl)
                        }) {
                            Icon(StoreIcons.Code, contentDescription = strings.repoGithub)
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Awd Store",
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                            Text(
                                strings.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { controller.checkForUpdates() }) {
                            if (controller.checkingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = strings.checkUpdates
                                )
                            }
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = strings.settings
                            )
                        }
                    }
                )
            }
        },
        bottomBar = {
            // Navigasi bawah hanya di daftar, bukan di halaman detail
            if (selected == null) {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == StoreTab.EXPLORE,
                        onClick = { tab = StoreTab.EXPLORE },
                        icon = { Icon(StoreIcons.Store, contentDescription = null) },
                        label = { Text(StoreTab.EXPLORE.label(strings)) }
                    )
                    NavigationBarItem(
                        selected = tab == StoreTab.INSTALLED,
                        onClick = { tab = StoreTab.INSTALLED },
                        icon = { Icon(StoreIcons.Apps, contentDescription = null) },
                        label = { Text(StoreTab.INSTALLED.label(strings)) }
                    )
                    NavigationBarItem(
                        selected = tab == StoreTab.UPDATES,
                        onClick = { tab = StoreTab.UPDATES },
                        icon = {
                            BadgedBox(badge = {
                                if (controller.updateCount > 0) {
                                    Badge { Text(controller.updateCount.toString()) }
                                }
                            }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                            }
                        },
                        label = { Text(StoreTab.UPDATES.label(strings)) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        BoxWithConstraints(modifier = Modifier.padding(padding).fillMaxSize()) {
            val wide = maxWidth >= 760.dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = if (selected != null) 760.dp else 1040.dp)
                    .align(Alignment.TopCenter)
            ) {
            if (selected != null) {
                AppDetail(
                    state = selected,
                    onBack = { selectedPackage = null },
                    onInstall = { requestInstall(selected) },
                    onOpen = {
                        if (!DeviceApps.openApp(context, selected.app.packageName)) {
                            controller.message = strings.cannotOpen(selected.app.name)
                        }
                    },
                    onUninstall = { pendingUninstall = selected },
                    onOpenRepo = { DeviceApps.openUrl(context, selected.app.repoUrl) },
                )
            } else {
                val visible = controller.states.filter { state ->
                    val matchesTab = when (tab) {
                        StoreTab.EXPLORE -> true
                        StoreTab.INSTALLED -> state.isInstalled
                        StoreTab.UPDATES -> state.updateAvailable
                    }
                    // Filter pencarian/kategori hanya berlaku di Jelajahi,
                    // tidak boleh menyembunyikan aplikasi di tab lain.
                    val matchesCategory = tab != StoreTab.EXPLORE ||
                        category == null || state.app.category == category
                    val matchesQuery = tab != StoreTab.EXPLORE || query.isBlank() ||
                        state.app.name.contains(query, ignoreCase = true) ||
                        state.app.taglineFor(language)
                            .contains(query, ignoreCase = true) ||
                        state.app.descriptionFor(language)
                            .contains(query, ignoreCase = true)
                    matchesTab && matchesCategory && matchesQuery
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (tab == StoreTab.EXPLORE) {
                        item {
                            SummaryCard(
                                total = controller.states.size,
                                installed = controller.installedCount,
                                updates = controller.updateCount,
                                checking = controller.checkingAll,
                                lastCheckedAt = controller.lastCheckedAt,
                                onCheck = { controller.checkForUpdates() },
                                onUpdateAll = { requestUpdateAll() },
                            )
                        }
                        item {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(strings.searchHint) },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                        item {
                            val categories: List<String?> = listOf(null) +
                                controller.states.map { it.app.category }.distinct()
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(categories) { cat ->
                                    FilterChip(
                                        selected = category == cat,
                                        onClick = { category = cat },
                                        label = {
                                            Text(
                                                cat?.let { c ->
                                                    controller.states
                                                        .firstOrNull {
                                                            it.app.category == c
                                                        }?.app?.categoryFor(
                                                            language, strings
                                                        ) ?: c
                                                } ?: strings.allCategory
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (tab == StoreTab.UPDATES && controller.updateCount > 0) {
                        item {
                            Button(
                                onClick = { requestUpdateAll() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("${strings.updateAll} (${controller.updateCount})")
                            }
                        }
                    }

                    if (visible.isEmpty()) {
                        item {
                            EmptyState(
                                tab = tab,
                                checking = controller.checkingAll,
                                onCheck = { controller.checkForUpdates() }
                            )
                        }
                    }

                    val grouped: List<Pair<String?, List<AppState>>> =
                        if (tab == StoreTab.EXPLORE && query.isBlank() &&
                            category == null
                        ) {
                            visible.groupBy { it.app.category }
                                .map { it.key to it.value }
                        } else {
                            listOf(null to visible)
                        }
                    grouped.forEach { (groupName, groupApps) ->
                        if (groupName != null && groupApps.isNotEmpty()) {
                            item(key = "header-$groupName") {
                                Text(
                                    groupApps.first().app.categoryFor(language, strings),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                                )
                            }
                        }
                        val columns = if (wide) 2 else 1
                        items(
                            groupApps.chunked(columns),
                            key = { row -> row.joinToString { it.app.packageName } }
                        ) { rowApps ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowApps.forEach { state ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        AppRow(
                                            state = state,
                                            onClick = {
                                                selectedPackage =
                                                    state.app.packageName
                                            },
                                            onAction = {
                                                when {
                                                    state.updateAvailable ->
                                                        requestInstall(state)
                                                    !state.isInstalled ->
                                                        requestInstall(state)
                                                    else -> DeviceApps.openApp(
                                                        context,
                                                        state.app.packageName
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                                if (rowApps.size < columns) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            strings.footer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
            }
        }
    }

    if (showInstallPermission) {
        AlertDialog(
            onDismissRequest = { showInstallPermission = false },
            title = { Text(strings.installPermissionTitle) },
            text = { Text(strings.installPermissionBody) },
            confirmButton = {
                TextButton(onClick = {
                    showInstallPermission = false
                    DeviceApps.openInstallPermissionSettings(context)
                }) { Text(strings.openSettings) }
            },
            dismissButton = {
                TextButton(onClick = { showInstallPermission = false }) {
                    Text(strings.later)
                }
            }
        )
    }

    pendingUninstall?.let { state ->
        AlertDialog(
            onDismissRequest = { pendingUninstall = null },
            title = { Text(strings.uninstallTitle(state.app.name)) },
            text = { Text(strings.uninstallBody) },
            confirmButton = {
                TextButton(onClick = {
                    pendingUninstall = null
                    controller.uninstall(state)
                }) { Text(strings.uninstall) }
            },
            dismissButton = {
                TextButton(onClick = { pendingUninstall = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showSettings) {
        val self = controller.stateOf("com.awd.store")
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(strings.settings) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(strings.theme, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    listOf(
                        ThemeMode.SYSTEM to strings.themeSystem,
                        ThemeMode.LIGHT to strings.themeLight,
                        ThemeMode.DARK to strings.themeDark,
                    ).forEach { (mode, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onThemeChange(mode) }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = { onThemeChange(mode) }
                            )
                            Text(label)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(strings.language, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    listOf(
                        AppLanguage.INDONESIAN to "Bahasa Indonesia",
                        AppLanguage.ENGLISH to "English",
                    ).forEach { (lang, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onLanguageChange(lang) }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = language == lang,
                                onClick = { onLanguageChange(lang) }
                            )
                            Text(label)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(strings.about, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${strings.versionInstalledLabel}: " +
                            "${self?.installed?.versionName ?: "-"}\n" +
                            "${strings.developer}: $DEVELOPER_NAME\n" +
                            "${strings.appSourceLabel}: github.com/$GITHUB_OWNER\n\n" +
                            strings.aboutBody,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text(strings.close)
                }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Komponen tampilan
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummaryCard(
    total: Int,
    installed: Int,
    updates: Int,
    checking: Boolean,
    lastCheckedAt: Long?,
    onCheck: () -> Unit,
    onUpdateAll: () -> Unit,
) {
    val strings = LocalStrings.current
    val language = LocalLanguage.current
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        StoreIcons.Store,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            strings.summaryTitle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            "$total ${strings.appsWord} • " +
                                "$installed ${strings.installedWord}" +
                                if (updates > 0)
                                    " • $updates ${strings.updatesWord}"
                                else "",
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCheck,
                        enabled = !checking,
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.checking)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.checkUpdates)
                        }
                    }
                    if (updates > 0) {
                        OutlinedButton(
                            onClick = onUpdateAll,
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.updateAll)
                        }
                    }
                }
                lastCheckedAt?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        strings.lastChecked + " " + SimpleDateFormat(
                            "d MMM yyyy HH:mm",
                            if (language == AppLanguage.ENGLISH) Locale.ENGLISH
                            else Locale("id", "ID")
                        ).format(Date(it)),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
fun AppIcon(state: AppState, size: Int = 56) {
    val context = LocalContext.current
    val installedBitmap = remember(state.app.packageName, state.installed?.versionName) {
        if (state.isInstalled) DeviceApps.appIcon(context, state.app.packageName) else null
    }
    val catalogBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null, state.app.icon
    ) {
        value = state.app.icon?.let {
            ScreenshotLoader.load(context.applicationContext, it)
        }
    }
    val bitmap = installedBitmap ?: catalogBitmap
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.28f).dp))
            // Ikon asli tampil apa adanya; warna aksen hanya untuk
            // aplikasi yang belum terpasang (ikon generik).
            .background(
                if (bitmap != null) Color.Transparent
                else Color(state.app.accent)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = state.app.name,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                iconFor(state.app),
                contentDescription = state.app.name,
                tint = Color.White,
                modifier = Modifier.size((size * 0.52f).dp)
            )
        }
    }
}

fun versionLine(state: AppState, strings: UiStrings): String = when {
    state.checking && state.release == null -> strings.checkingLatest
    state.noRelease -> strings.noReleaseGithub
    state.error != null && state.release == null -> state.error
    state.isInstalled && state.latestVersion != null ->
        strings.installedLatest(
            state.installed?.versionName ?: "",
            state.latestVersion ?: ""
        )
    state.isInstalled -> strings.installedOnly(state.installed?.versionName ?: "")
    state.latestVersion != null -> strings.notInstalledLatest(state.latestVersion ?: "")
    else -> strings.notInstalled
}

@Composable
fun StatusPill(text: String, container: Color, content: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text,
            color = content,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AppRow(state: AppState, onClick: () -> Unit, onAction: () -> Unit) {
    val strings = LocalStrings.current
    val language = LocalLanguage.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(20.dp)
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(state)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            state.app.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (state.updateAvailable) {
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                strings.update,
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    // Deskripsi: teks biasa
                    Text(
                        state.app.taglineFor(language),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(Modifier.height(7.dp))
                    // Info versi: label pill berlatar + titik status,
                    // jelas terpisah dari deskripsi di atasnya
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (state.updateAvailable)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.updateAvailable ->
                                            MaterialTheme.colorScheme.primary
                                        state.isInstalled -> Color(0xFF2EAB66)
                                        else ->
                                            MaterialTheme.colorScheme
                                                .onSurfaceVariant
                                    }
                                )
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            versionLine(state, strings),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.updateAvailable)
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                ActionButton(state = state, onAction = onAction)
            }
            state.downloadProgress?.let { progress ->
                Spacer(Modifier.height(12.dp))
                if (progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "${strings.downloading} ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        "${strings.downloading}…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ActionButton(state: AppState, onAction: () -> Unit) {
    val strings = LocalStrings.current
    val downloading = state.downloadProgress != null
    when {
        downloading -> CircularProgressIndicator(modifier = Modifier.size(26.dp))
        state.updateAvailable -> Button(
            onClick = onAction,
            modifier = Modifier.widthIn(min = 88.dp)
        ) { Text(strings.update) }
        !state.isInstalled -> Button(
            onClick = onAction,
            enabled = state.asset != null,
            modifier = Modifier.widthIn(min = 88.dp)
        ) { Text(strings.install) }
        else -> FilledTonalButton(
            onClick = onAction,
            modifier = Modifier.widthIn(min = 88.dp)
        ) { Text(strings.open) }
    }
}

@Composable
fun EmptyState(tab: StoreTab, checking: Boolean, onCheck: () -> Unit) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(28.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                when (tab) {
                    StoreTab.UPDATES -> Icons.Filled.CheckCircle
                    StoreTab.INSTALLED -> StoreIcons.Apps
                    StoreTab.EXPLORE -> Icons.Filled.Search
                },
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when (tab) {
                    StoreTab.UPDATES -> strings.allUpToDateTitle
                    StoreTab.INSTALLED -> strings.noneInstalledTitle
                    StoreTab.EXPLORE -> strings.notFoundTitle
                },
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            Text(
                when (tab) {
                    StoreTab.UPDATES -> strings.allUpToDateBody
                    StoreTab.INSTALLED -> strings.noneInstalledBody
                    StoreTab.EXPLORE -> strings.notFoundBody
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (tab == StoreTab.UPDATES) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(onClick = onCheck, enabled = !checking) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (checking) strings.checking else strings.checkAgain)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Detail aplikasi
// ---------------------------------------------------------------------------

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun AppDetail(
    state: AppState,
    onBack: () -> Unit,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
    onUninstall: () -> Unit,
    onOpenRepo: () -> Unit,
) {
    val strings = LocalStrings.current
    val language = LocalLanguage.current
    val english = language == AppLanguage.ENGLISH
    var fullscreenShot by remember { mutableStateOf<Int?>(null) }
    val detailContext = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // --- Kepala: ikon, nama, pengembang, status ---
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(state, size = 80)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    state.app.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    maxLines = 2
                )
                Text(
                    DEVELOPER_NAME,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    state.app.taglineFor(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        state.app.categoryFor(language, strings),
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    when {
                        state.updateAvailable -> StatusPill(
                            strings.updatePill,
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.onPrimary
                        )
                        state.isInstalled -> StatusPill(
                            strings.installedPill,
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        else -> StatusPill(
                            strings.notInstalled,
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // --- Statistik rilis ---
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(20.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatItem(
                    strings.latestVersion,
                    state.latestVersion?.let { "v$it" } ?: "-",
                    Modifier.weight(1f)
                )
                StatItem(
                    strings.size,
                    state.asset?.let { formatBytes(it.sizeBytes) } ?: "-",
                    Modifier.weight(1f)
                )
                StatItem(
                    strings.downloads,
                    (state.totalDownloads ?: state.asset?.downloadCount)
                        ?.let { formatCount(it, english) } ?: "-",
                    Modifier.weight(1f)
                )
                StatItem(
                    strings.released,
                    state.release?.publishedAt
                        ?.takeIf { it.isNotBlank() }
                        ?.let { formatReleaseDate(it, english) } ?: "-",
                    Modifier.weight(1.15f)
                )
            }
        }

        // --- Progres unduhan ---
        state.downloadProgress?.let { progress ->
            Column {
                if (progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${strings.downloading} ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        strings.downloadingFromGithub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // --- Tombol utama ---
        when {
            state.updateAvailable -> Button(
                onClick = onInstall,
                enabled = state.downloadProgress == null,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("${strings.updateTo} v${state.latestVersion}", fontSize = 16.sp)
            }
            !state.isInstalled -> Button(
                onClick = onInstall,
                enabled = state.asset != null && state.downloadProgress == null,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(StoreIcons.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        state.noRelease -> strings.noReleaseYet
                        state.asset == null -> strings.apkNotAvailable
                        else -> strings.install
                    },
                    fontSize = 16.sp
                )
            }
            else -> Button(
                onClick = onOpen,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(StoreIcons.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.openApp, fontSize = 16.sp)
            }
        }

        // --- Tombol pendukung ---
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.isInstalled && state.updateAvailable) {
                OutlinedButton(
                    onClick = onOpen,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(StoreIcons.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.open)
                }
            }
            OutlinedButton(
                onClick = onOpenRepo,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(StoreIcons.Code, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.repoGithub)
            }
            if (state.isInstalled && !state.app.isSelf) {
                OutlinedButton(
                    onClick = onUninstall,
                    shape = RoundedCornerShape(14.dp),
                    colors = androidx.compose.material3.ButtonDefaults
                        .outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.uninstall)
                }
            }
        }

        state.app.homepage?.let { home ->
            OutlinedButton(
                onClick = { DeviceApps.openUrl(detailContext, home) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(StoreIcons.Globe, contentDescription = null,
                    modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.homepage)
            }
        }

        if (state.app.screenshots.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                strings.screenshots,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(2.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.app.screenshots.size) { index ->
                    val url = state.app.screenshots[index]
                    ScreenshotImage(
                        url = url,
                        contentDescription = state.app.name,
                        modifier = Modifier
                            .height(320.dp)
                            .width(160.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(16.dp)
                            ),
                        contentScale = ContentScale.Fit,
                        onClick = { fullscreenShot = index }
                    )
                }
            }
        }

        if (state.app.isSelf) {
            Text(
                strings.selfNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // --- Tentang ---
        SectionCard(strings.aboutApp) {
            Text(state.app.descriptionFor(language), style = MaterialTheme.typography.bodyMedium)
        }

        // --- Catatan rilis ---
        val notes = state.release?.notes?.let { cleanReleaseNotes(it) }.orEmpty()
        if (notes.isNotBlank()) {
            SectionCard("${strings.whatsNew} v${state.latestVersion ?: ""}") {
                Text(notes, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // --- Info teknis ---
        SectionCard(strings.info) {
            InfoRow(
                strings.installedVersion,
                state.installed?.versionName?.let { "v$it" } ?: strings.notInstalled
            )
            InfoRow(strings.latestVersion, state.latestVersion?.let { "v$it" } ?: "-")
            InfoRow(
                strings.downloadSize,
                state.asset?.let { formatBytes(it.sizeBytes) } ?: "-"
            )
            InfoRow("Package", state.app.packageName)
            InfoRow(strings.repository, "$GITHUB_OWNER/${state.app.repo}")
            state.app.homepage?.let { home ->
                InfoRow(strings.homepage, home.removePrefix("https://"))
            }
            InfoRow(strings.developer, DEVELOPER_NAME, divider = false)
        }
    }

    fullscreenShot?.let { startIndex ->
        val shots = state.app.screenshots
        val pagerState = rememberPagerState(
            initialPage = startIndex.coerceIn(0, shots.lastIndex),
            pageCount = { shots.size }
        )
        Dialog(
            onDismissRequest = { fullscreenShot = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ScreenshotImage(
                            url = shots[page],
                            contentDescription = state.app.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { fullscreenShot = null }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.close,
                            tint = Color.White
                        )
                    }
                    Text(
                        "${pagerState.currentPage + 1} / ${shots.size}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (shots.size > 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(shots.size) { i ->
                            Box(
                                modifier = Modifier
                                    .size(if (i == pagerState.currentPage) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (i == pagerState.currentPage) Color.White
                                        else Color.White.copy(alpha = 0.4f)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun InfoRow(label: String, value: String, divider: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.85f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(16.dp))
        Text(
            value.replace("/", "/\u200B"),
            modifier = Modifier.weight(1.15f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
    if (divider) {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}
