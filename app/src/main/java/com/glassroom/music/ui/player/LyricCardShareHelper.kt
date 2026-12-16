package com.glassroom.music.ui.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.glassroom.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

/**
 * Generates an aesthetic 1080x1350 Liquid Glass Lyric Card PNG locally using Android Canvas
 * and shares it via FileProvider to Instagram Story, WhatsApp Status, or any app.
 */
object LyricCardShareHelper {

    suspend fun generateAndShareLyricCard(
        context: Context,
        track: Track,
        lyricLines: List<String>,
        accentColorInt: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanLines = lyricLines.map { it.trim() }.filter { it.isNotBlank() }.take(4)
            if (cleanLines.isEmpty()) {
                return@withContext Result.failure(Exception("Tidak ada baris lirik untuk dibagikan"))
            }

            val artworkBitmap = loadArtworkBitmap(track.thumbnail)
            val cardBitmap = renderCardBitmap(track, cleanLines, artworkBitmap, accentColorInt)
            artworkBitmap?.recycle()

            val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val outFile = File(dir, "veloura_lyric_card.png")
            FileOutputStream(outFile).use { fos ->
                cardBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                fos.flush()
            }
            cardBitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )

            withContext(Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "\"${cleanLines.first()}\" — ${track.title} (${track.artist}) • Veloura")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Bagikan Kartu Lirik Veloura").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun loadArtworkBitmap(url: String): Bitmap? {
        if (url.isBlank() || !url.startsWith("http")) return null
        return try {
            val conn = URL(url).openConnection().apply {
                connectTimeout = 5000
                readTimeout = 6000
            }
            conn.getInputStream().use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun renderCardBitmap(
        track: Track,
        lines: List<String>,
        artwork: Bitmap?,
        accentColorInt: Int
    ): Bitmap {
        val width = 1080
        val height = 1350
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val r = Color.red(accentColorInt)
        val g = Color.green(accentColorInt)
        val b = Color.blue(accentColorInt)
        val darkAccent = Color.rgb((r * 0.38f).toInt(), (g * 0.38f).toInt(), (b * 0.45f).toInt())
        val deepNavy = Color.rgb(11, 15, 25)

        // 1. Atmospheric background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(darkAccent, deepNavy, Color.rgb(18, 22, 36)),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Soft luminous accent orb
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, r, g, b)
        }
        canvas.drawCircle(width * 0.82f, height * 0.18f, 340f, orbPaint)
        orbPaint.color = Color.argb(42, r, g, b)
        canvas.drawCircle(width * 0.16f, height * 0.84f, 300f, orbPaint)

        // 3. Central Frosted Liquid Glass Card
        val cardRect = RectF(76f, 150f, width - 76f, height - 150f)
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                Color.argb(54, 255, 255, 255),
                Color.argb(24, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, 58f, 58f, cardFillPaint)

        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(96, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, 58f, 58f, cardBorderPaint)

        // 4. Header: Artwork + Title + Artist
        val artRect = RectF(cardRect.left + 64f, cardRect.top + 68f, cardRect.left + 214f, cardRect.top + 218f)
        if (artwork != null) {
            val saveCount = canvas.save()
            val clipPath = Path().apply { addRoundRect(artRect, 30f, 30f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(artwork, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(saveCount)
        } else {
            val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) }
            canvas.drawRoundRect(artRect, 30f, 30f, phPaint)
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(195, 255, 255, 255)
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val textLeft = artRect.right + 34f
        val maxHeaderW = (cardRect.right - 64f - textLeft).toInt().coerceAtLeast(100)
        val titleLayout = StaticLayout.Builder.obtain(track.title, 0, track.title.length, titlePaint, maxHeaderW)
            .setMaxLines(1)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(textLeft, artRect.top + 24f)
        titleLayout.draw(canvas)
        canvas.restore()

        val artistLayout = StaticLayout.Builder.obtain(track.artist, 0, track.artist.length, artistPaint, maxHeaderW)
            .setMaxLines(1)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(textLeft, artRect.top + 84f)
        artistLayout.draw(canvas)
        canvas.restore()

        // 5. Bold Editorial Lyrics Body
        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(16f, 0f, 0f, Color.argb(120, 255, 255, 255))
        }
        val lyricsBody = lines.joinToString("\n\n")
        val lyricWidth = (cardRect.width() - 128f).toInt()
        val lyricLayout = StaticLayout.Builder.obtain(lyricsBody, 0, lyricsBody.length, lyricPaint, lyricWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.08f)
            .build()

        val lyricAreaTop = artRect.bottom + 84f
        val lyricAreaBottom = cardRect.bottom - 140f
        val lyricStartY = (lyricAreaTop + ((lyricAreaBottom - lyricAreaTop - lyricLayout.height) / 2f))
            .coerceAtLeast(lyricAreaTop)

        canvas.save()
        canvas.translate(cardRect.left + 64f, lyricStartY)
        lyricLayout.draw(canvas)
        canvas.restore()

        // 6. Footer VELOURA Watermark
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 255, 255, 255)
            textSize = 28f
            letterSpacing = 0.28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("VELOURA", cardRect.left + 64f, cardRect.bottom - 58f, watermarkPaint)

        return bmp
    }
}
