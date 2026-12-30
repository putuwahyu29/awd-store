package com.awd.store

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/** Peristiwa unduhan latar belakang untuk UI yang sedang terbuka. */
object DownloadEvents {
    /** (package, progres 0..1 atau null bila selesai, pesan error atau null).
     *  Mengembalikan true bila UI menangani selesai (installer dibuka). */
    var listener: ((String, Float?, String?) -> Boolean)? = null
}

/**
 * Mengunduh APK di latar belakang (foreground service) dengan
 * notifikasi progres, lalu notifikasi selesai yang bisa diketuk
 * untuk memasang. Unduhan tetap jalan walau aplikasi ditutup
 * dari layar / berpindah aplikasi.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var active = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val appName = intent?.getStringExtra(EXTRA_APP_NAME) ?: return stop(startId)
        val packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: return stop(startId)
        val repo = intent.getStringExtra(EXTRA_REPO) ?: ""
        val english = intent.getBooleanExtra(EXTRA_ENGLISH, false)
        val asset = ReleaseAsset(
            name = intent.getStringExtra(EXTRA_ASSET_NAME) ?: return stop(startId),
            sizeBytes = intent.getLongExtra(EXTRA_ASSET_SIZE, 0L),
            downloadCount = 0L,
            downloadUrl = intent.getStringExtra(EXTRA_ASSET_URL) ?: return stop(startId),
            digest = intent.getStringExtra(EXTRA_ASSET_DIGEST),
        )
        ensureChannel(english)
        active++
        startForegroundCompat(notification(appName, 0, english))
        scope.launch {
            try {
                val app = CatalogApp(
                    name = appName, repo = repo, packageName = packageName,
                    category = "", tagline = "", description = "", accent = 0L,
                )
                val file = GitHubClient.downloadApk(applicationContext, app, asset) { progress ->
                    val pct = if (progress < 0f) -1 else (progress * 100).toInt()
                    notify(notification(appName, pct, english))
                    DownloadEvents.listener?.invoke(packageName, progress, null)
                }
                when (val verify = DeviceApps.verifyApk(applicationContext, file, packageName)) {
                    DeviceApps.VerifyResult.Ok -> {
                        val handled = DownloadEvents.listener
                            ?.invoke(packageName, null, null) ?: false
                        if (!handled) notifyDone(appName, file, english)
                    }
                    is DeviceApps.VerifyResult.Rejected -> {
                        DownloadEvents.listener?.invoke(packageName, null, verify.reason)
                        notifyFailed(appName, verify.reason, english)
                    }
                }
            } catch (e: Exception) {
                val reason = e.message ?: "network"
                DownloadEvents.listener?.invoke(packageName, null, reason)
                notifyFailed(appName, reason, english)
            } finally {
                active--
                if (active <= 0) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun stop(startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun ensureChannel(english: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    if (english) "Downloads" else "Unduhan",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = if (english) {
                        "APK download progress"
                    } else {
                        "Progres unduhan APK"
                    }
                }
            )
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notification(appName: String, pct: Int, english: Boolean): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(
                if (english) "Downloading $appName" else "Mengunduh $appName"
            )
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (pct in 0..100) {
            builder.setContentText("$pct%")
                .setProgress(100, pct, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun notify(notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification)
    }

    private fun notifyDone(appName: String, file: File, english: Boolean) {
        val uri = FileProvider.getUriForFile(
            this, "com.awd.store.fileprovider", file
        )
        val install = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        val pending = PendingIntent.getActivity(
            this, file.name.hashCode(), install,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(
                if (english) "$appName downloaded" else "$appName selesai diunduh"
            )
            .setContentText(
                if (english) "Tap to install" else "Ketuk untuk memasang"
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_DONE_ID + (file.name.hashCode() and 0xFF), notification)
    }

    private fun notifyFailed(appName: String, reason: String, english: Boolean) {
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(
                if (english) "Failed to download $appName"
                else "Gagal mengunduh $appName"
            )
            .setContentText(reason)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_DONE_ID + 500, notification)
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIF_ID = 1001
        private const val NOTIF_DONE_ID = 2000
        private const val EXTRA_APP_NAME = "app_name"
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_REPO = "repo"
        private const val EXTRA_ENGLISH = "english"
        private const val EXTRA_ASSET_NAME = "asset_name"
        private const val EXTRA_ASSET_SIZE = "asset_size"
        private const val EXTRA_ASSET_URL = "asset_url"
        private const val EXTRA_ASSET_DIGEST = "asset_digest"

        fun start(context: Context, app: CatalogApp, asset: ReleaseAsset, english: Boolean) {
            val intent = Intent(context, DownloadService::class.java).apply {
                putExtra(EXTRA_APP_NAME, app.name)
                putExtra(EXTRA_PACKAGE, app.packageName)
                putExtra(EXTRA_REPO, app.repo)
                putExtra(EXTRA_ENGLISH, english)
                putExtra(EXTRA_ASSET_NAME, asset.name)
                putExtra(EXTRA_ASSET_SIZE, asset.sizeBytes)
                putExtra(EXTRA_ASSET_URL, asset.downloadUrl)
                putExtra(EXTRA_ASSET_DIGEST, asset.digest)
            }
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
