package com.awd.store

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.unit.dp

/**
 * Ikon vektor buatan sendiri (gaya Material, grid 24dp).
 * Sengaja tidak memakai material-icons-extended agar APK tetap ramping.
 */
object StoreIcons {

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = PathData(block),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black)
        ).build()

    private fun PathBuilder.rect(x: Float, y: Float, w: Float, h: Float) {
        moveTo(x, y)
        horizontalLineTo(x + w)
        verticalLineTo(y + h)
        horizontalLineTo(x)
        close()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, true, true, cx - r, cy)
        arcTo(r, r, 0f, true, true, cx + r, cy)
        close()
    }

    private fun PathBuilder.ellipse(cx: Float, cy: Float, rx: Float, ry: Float) {
        moveTo(cx + rx, cy)
        arcTo(rx, ry, 0f, true, true, cx - rx, cy)
        arcTo(rx, ry, 0f, true, true, cx + rx, cy)
        close()
    }

    val MapPin: ImageVector = icon("MapPin") {
        // Pin lokasi dengan lubang tengah
        moveTo(12f, 2f)
        curveTo(8.13f, 2f, 5f, 5.13f, 5f, 9f)
        curveTo(5f, 14.25f, 12f, 22f, 12f, 22f)
        curveTo(12f, 22f, 19f, 14.25f, 19f, 9f)
        curveTo(19f, 5.13f, 15.87f, 2f, 12f, 2f)
        close()
        circle(12f, 9f, 2.6f)
    }

    val Camera: ImageVector = icon("Camera") {
        // Tonjolan atas + badan kamera + lensa
        moveTo(8.5f, 4f)
        horizontalLineTo(15.5f)
        lineTo(17f, 7f)
        horizontalLineTo(20f)
        curveTo(21.1f, 7f, 22f, 7.9f, 22f, 9f)
        verticalLineTo(18f)
        curveTo(22f, 19.1f, 21.1f, 20f, 20f, 20f)
        horizontalLineTo(4f)
        curveTo(2.9f, 20f, 2f, 19.1f, 2f, 18f)
        verticalLineTo(9f)
        curveTo(2f, 7.9f, 2.9f, 7f, 4f, 7f)
        horizontalLineTo(7f)
        close()
        circle(12f, 13.5f, 3.6f)
        circle(18.6f, 10f, 0.9f)
    }

    val Watch: ImageVector = icon("Watch") {
        rect(9f, 1f, 6f, 4.5f)          // tali atas
        rect(9f, 18.5f, 6f, 4.5f)       // tali bawah
        rect(6f, 5f, 12f, 14f)          // badan jam
        rect(8.2f, 7.2f, 7.6f, 9.6f)    // layar (lubang)
        rect(11.2f, 9f, 1.6f, 4f)       // jarum jam
        rect(11.2f, 11.4f, 3.4f, 1.6f)  // jarum menit
    }

    val Cloud: ImageVector = icon("Cloud") {
        circle(7.5f, 16.5f, 3.8f)
        circle(12.5f, 12f, 5.2f)
        circle(17f, 16.5f, 3.4f)
        rect(7.5f, 13f, 9.5f, 7.2f)
    }

    val Photo: ImageVector = icon("Photo") {
        rect(3f, 4f, 18f, 16f)          // bingkai
        rect(5f, 6f, 14f, 12f)          // lubang dalam
        circle(9f, 9.5f, 1.6f)          // matahari
        moveTo(5f, 18f)                 // gunung
        lineTo(10.5f, 11.5f)
        lineTo(13.5f, 15f)
        lineTo(15.8f, 12.6f)
        lineTo(19f, 18f)
        close()
    }

    val Folder: ImageVector = icon("Folder") {
        moveTo(3f, 5f)
        horizontalLineTo(10f)
        lineTo(12f, 7.5f)
        horizontalLineTo(20f)
        curveTo(21.1f, 7.5f, 22f, 8.4f, 22f, 9.5f)
        verticalLineTo(18f)
        curveTo(22f, 19.1f, 21.1f, 20f, 20f, 20f)
        horizontalLineTo(4f)
        curveTo(2.9f, 20f, 2f, 19.1f, 2f, 18f)
        verticalLineTo(7f)
        curveTo(2f, 5.9f, 2.9f, 5f, 4f, 5f)
        close()
    }

    val Storage: ImageVector = icon("Storage") {
        rect(4f, 5f, 16f, 14f)          // badan database
        ellipse(12f, 5f, 8f, 3f)        // tutup atas
        ellipse(12f, 19f, 8f, 3f)       // dasar
        rect(4f, 11.2f, 16f, 1.6f)      // garis pemisah (lubang)
    }

    val Store: ImageVector = icon("Store") {
        // Atap toko
        moveTo(4f, 4f)
        horizontalLineTo(20f)
        lineTo(21.5f, 9f)
        curveTo(21.5f, 10.4f, 20.4f, 11.5f, 19f, 11.5f)
        curveTo(17.9f, 11.5f, 17f, 10.9f, 16.6f, 10f)
        curveTo(16.2f, 10.9f, 15.2f, 11.5f, 14f, 11.5f)
        curveTo(12.9f, 11.5f, 12f, 10.9f, 11.6f, 10f)
        curveTo(11.2f, 10.9f, 10.2f, 11.5f, 9f, 11.5f)
        curveTo(7.9f, 11.5f, 7f, 10.9f, 6.6f, 10f)
        curveTo(6.2f, 10.9f, 5.2f, 11.5f, 4f, 11.5f)
        curveTo(2.6f, 11.5f, 1.5f, 10.4f, 1.5f, 9f)
        close()
        // Badan toko + pintu
        rect(4.5f, 13f, 15f, 8f)
        rect(10f, 15.5f, 4.5f, 5.5f)
    }

    val Download: ImageVector = icon("Download") {
        moveTo(10.8f, 3f)
        horizontalLineTo(13.2f)
        verticalLineTo(10.2f)
        lineTo(16.6f, 6.8f)
        lineTo(18.3f, 8.5f)
        lineTo(12f, 14.8f)
        lineTo(5.7f, 8.5f)
        lineTo(7.4f, 6.8f)
        lineTo(10.8f, 10.2f)
        close()
        rect(4f, 17f, 16f, 2.6f)
    }

    val OpenInNew: ImageVector = icon("OpenInNew") {
        // Kotak terbuka
        moveTo(5f, 5f)
        horizontalLineTo(11f)
        verticalLineTo(7.4f)
        horizontalLineTo(7.4f)
        verticalLineTo(16.6f)
        horizontalLineTo(16.6f)
        verticalLineTo(13f)
        horizontalLineTo(19f)
        verticalLineTo(19f)
        horizontalLineTo(5f)
        close()
        // Panah keluar
        moveTo(13f, 4f)
        horizontalLineTo(20f)
        verticalLineTo(11f)
        horizontalLineTo(17.6f)
        verticalLineTo(8.4f)
        lineTo(10.8f, 13.2f)
        lineTo(9.1f, 14.9f)
        lineTo(15.6f, 6.4f)
        horizontalLineTo(13f)
        close()
    }

    val Code: ImageVector = icon("Code") {
        moveTo(8.7f, 6.3f)
        lineTo(10.4f, 8f)
        lineTo(6.4f, 12f)
        lineTo(10.4f, 16f)
        lineTo(8.7f, 17.7f)
        lineTo(3f, 12f)
        close()
        moveTo(15.3f, 6.3f)
        lineTo(21f, 12f)
        lineTo(15.3f, 17.7f)
        lineTo(13.6f, 16f)
        lineTo(17.6f, 12f)
        lineTo(13.6f, 8f)
        close()
        moveTo(13.8f, 4f)
        horizontalLineTo(16f)
        lineTo(10.2f, 20f)
        horizontalLineTo(8f)
        close()
    }

    val Apps: ImageVector = icon("Apps") {
        rect(4f, 4f, 7f, 7f)
        rect(13f, 4f, 7f, 7f)
        rect(4f, 13f, 7f, 7f)
        rect(13f, 13f, 7f, 7f)
    }

    val Globe: ImageVector = icon("Globe") {
        // Bola dunia: lingkaran luar, meridian, dan garis ekuator
        circle(12f, 12f, 10f)
        ellipse(12f, 12f, 4.5f, 8.2f)
        rect(3.2f, 11.1f, 17.6f, 1.8f)
    }
}
