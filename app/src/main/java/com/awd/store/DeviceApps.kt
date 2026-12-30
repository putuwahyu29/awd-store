package com.awd.store

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/**
 * Urusan perangkat: status terpasang, ikon, buka aplikasi,
 * pasang/perbarui APK, dan hapus aplikasi.
 *
 * Pemasangan & penghapusan selalu lewat dialog sistem Android —
 * Awd Store tidak pernah memasang diam-diam.
 */
object DeviceApps {

    fun installedInfo(context: Context, packageName: String): InstalledInfo? = try {
        val info = context.packageManager.getPackageInfo(packageName, 0)
        InstalledInfo(
            versionName = info.versionName ?: "",
            versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong(),
        )
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Ikon asli aplikasi bila sudah terpasang, null bila belum. */
    fun appIcon(context: Context, packageName: String): Bitmap? = try {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        drawableToBitmap(drawable, 144)
    } catch (e: Exception) {
        null
    }

    private fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    fun openApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    /** Apakah pengguna sudah mengizinkan Awd Store memasang aplikasi? */
    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    sealed class VerifyResult {
        object Ok : VerifyResult()
        data class Rejected(val reason: String) : VerifyResult()
    }

    /**
     * Periksa APK hasil unduhan sebelum diserahkan ke installer:
     * package name harus sama dengan katalog, dan bila aplikasi sudah
     * terpasang, sertifikat penandatangan harus sama (mencegah APK
     * palsu menimpa aplikasi asli).
     */
    fun verifyApk(context: Context, file: File, expectedPackage: String): VerifyResult {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        }
        val archive: PackageInfo = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: return VerifyResult.Rejected("File APK tidak terbaca / rusak")

        if (archive.packageName != expectedPackage) {
            return VerifyResult.Rejected(
                "Package APK (${archive.packageName}) tidak cocok dengan katalog " +
                    "($expectedPackage), pemasangan dibatalkan"
            )
        }

        val installed = try {
            pm.getPackageInfo(expectedPackage, flags)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        if (installed != null) {
            val archiveCerts = certFingerprints(archive)
            val installedCerts = certFingerprints(installed)
            if (archiveCerts.isNotEmpty() && installedCerts.isNotEmpty() &&
                archiveCerts.intersect(installedCerts).isEmpty()
            ) {
                return VerifyResult.Rejected(
                    "Sertifikat penandatangan APK berbeda dari aplikasi yang " +
                        "terpasang. Hapus aplikasi lama dulu bila memang ingin " +
                        "menggantinya, atau unduh dari rilis resmi."
                )
            }
        }
        return VerifyResult.Ok
    }

    private fun certFingerprints(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION") info.signatures ?: emptyArray()
        }
        return signatures.map { sig ->
            val digest = MessageDigest.getInstance("SHA-256")
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Serahkan APK ke installer sistem (dialog Instal/Perbarui). */
    fun launchInstaller(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Dialog sistem untuk menghapus aplikasi. */
    fun launchUninstall(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openUrl(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            // Tidak ada browser; abaikan dengan tenang.
        }
    }
}
