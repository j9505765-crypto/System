package com.system.habits.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

// Share intents are started from the application context (see SystemViewModel),
// so every chooser needs FLAG_ACTIVITY_NEW_TASK or Android rejects startActivity
// from a non-activity context. File writes are guarded so a failed share can
// never crash the app.

fun shareText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(intent, title).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(chooser) }
}

fun shareFile(context: Context, fileName: String, content: String, mime: String = "text/plain") {
    try {
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { it.write(content.toByteArray(Charsets.UTF_8)) }
        val uri = FileProvider.getUriForFile(context, "com.system.habits.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $fileName").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(chooser)
    } catch (_: Exception) {
    }
}

fun shareProgressImage(context: Context, headline: String, lines: List<String>) {
    try {
        val bitmap = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bg = Paint().apply { color = android.graphics.Color.rgb(18, 18, 18) }
        canvas.drawRect(0f, 0f, 1080f, 1080f, bg)
        val accent = Paint().apply { color = android.graphics.Color.rgb(45, 212, 191); textSize = 110f; isAntiAlias = true; isFakeBoldText = true }
        canvas.drawText("LevelUp", 80f, 200f, accent)
        val head = Paint().apply { color = android.graphics.Color.WHITE; textSize = 84f; isAntiAlias = true; isFakeBoldText = true }
        canvas.drawText(headline.take(28), 80f, 340f, head)
        val body = Paint().apply { color = android.graphics.Color.rgb(220, 220, 220); textSize = 52f; isAntiAlias = true }
        var y = 470f
        lines.take(10).forEach { line -> canvas.drawText(line.take(42), 80f, y, body); y += 70f }
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val file = File(dir, "system-progress.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "com.system.habits.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, headline)
            putExtra(Intent.EXTRA_TEXT, headline + "\n" + lines.joinToString("\n"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share progress").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(chooser)
    } catch (_: Exception) {
    }
}

fun csvEscape(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""
