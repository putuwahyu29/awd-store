package com.awd.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Pemuatan tangkapan layar dari homepage resmi aplikasi.
 *
 * Mendukung JPG/PNG/WebP langsung dan SVG pembungkus gambar
 * (data:image/...;base64) seperti di huawrist.biz.id.
 * Hasilnya disimpan di cache disk agar tidak diunduh berulang.
 */
object ScreenshotLoader {
    private val memory = mutableMapOf<String, Bitmap>()

    suspend fun load(context: Context, url: String): Bitmap? {
        memory[url]?.let { return it }
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
            val name = MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray())
                .joinToString("") { "%02x".format(it) }
            val file = File(dir, name)
            val bytes = (if (url.startsWith("data:image/")) {
                try {
                    Base64.decode(url.substringAfter("base64,", ""), Base64.DEFAULT)
                } catch (e: Exception) {
                    null
                }
            } else if (file.exists() && file.length() > 0) {
                file.readBytes()
            } else {
                download(url)?.also { file.writeBytes(it) }
            }) ?: return@withContext null
            decode(bytes)?.also { memory[url] = it }
        }
    }

    private fun download(url: String): ByteArray? {
        if (!url.startsWith("https://")) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "AwdStore/1.0.0 (Android)")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { it.readBytes() }
            } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        var imageBytes = bytes
        // SVG pembungkus: ambil gambar base64 di dalamnya.
        val head = bytes.take(512).toByteArray().toString(Charsets.UTF_8)
        if (head.contains("<svg")) {
            val text = bytes.toString(Charsets.UTF_8)
            val match = Regex("data:image/[^;]+;base64,([A-Za-z0-9+/=\\s]+)")
                .find(text) ?: return null
            imageBytes = try {
                Base64.decode(match.groupValues[1], Base64.DEFAULT)
            } catch (e: Exception) {
                return null
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 1600) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, options)
    }
}

@Composable
fun ScreenshotImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, url) {
        value = ScreenshotLoader.load(context.applicationContext, url)
    }
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize()
            )
        } else {
            CircularProgressIndicator()
        }
    }
}
