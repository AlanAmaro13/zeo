package dev.amarox.zeo.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Size
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import dev.amarox.zeo.R
import dev.amarox.zeo.Stats
import dev.amarox.zeo.formatTime
import java.io.File
import java.util.Locale

/**
 * The song playing as an Instagram Story (1080×1920 PNG) in the current design: blurred cover backdrop, the cover,
 * title, artist, progress and rating, signed "Zeo by AmaroX". Everything important stays inside Instagram's
 * safe area (about 250 px clear at the top and bottom, where its own buttons sit).
 */
internal object Story {
    const val W = 1080
    const val H = 1920
    private const val SIDE = 120f // left/right margin; the cover is W - 2*SIDE = 840 px
    private const val PX = 3f // story px per dp: a 360 dp phone is 1080 px wide, so radii match the app

    fun render(ctx: Context, item: MediaItem, positionMs: Long, durationMs: Long, c: Inox, d: Design, nowPlaying: String, locale: Locale): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val bg = c.bg.toArgb()
        val cover = loadCover(ctx, item)

        // Backdrop: the cover blown up from a few pixels (a cheap, smooth blur) under a wash of the theme background.
        cv.drawColor(bg)
        if (cover != null) {
            val tiny = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(cover, 48, 48, true), 8, 8, true)
            cv.drawBitmap(tiny, null, Rect((W - H) / 2, 0, (W + H) / 2, H), Paint(Paint.FILTER_BITMAP_FLAG))
            cv.drawColor(ColorUtils.setAlphaComponent(bg, 150))
        } else {
            val glow = Paint().apply { shader = RadialGradient(W / 2f, 600f, 900f, ColorUtils.setAlphaComponent(c.accent.toArgb(), 70), 0, Shader.TileMode.CLAMP) }
            cv.drawRect(0f, 0f, W.toFloat(), H.toFloat(), glow)
        }
        val fade = Paint().apply { shader = LinearGradient(0f, H * 0.45f, 0f, H.toFloat(), 0, ColorUtils.setAlphaComponent(bg, 235), Shader.TileMode.CLAMP) }
        cv.drawRect(0f, 0f, W.toFloat(), H.toFloat(), fade)

        val head = font(ctx, d, head = true)
        val mono = font(ctx, d, head = false)
        val text = c.text.toArgb()
        val muted = c.muted.toArgb()

        // "NOW PLAYING" label, and the rating as a pill on the same line
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = mono; textSize = 30f; letterSpacing = 0.16f; color = muted }
        cv.drawText(nowPlaying.uppercase(locale), SIDE, 300f, labelPaint)
        Stats.ratings[item.mediaId]?.let { r ->
            val pill = TextPaint(labelPaint).apply { color = text; letterSpacing = 0.04f; textSize = 34f }
            val s = Stats.format(r, locale) + "/10"
            val w = pill.measureText(s) + 48f
            val box = RectF(W - SIDE - w, 252f, W - SIDE, 316f)
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = c.steel.toArgb() }
            cv.drawRoundRect(box, 32f, 32f, stroke)
            cv.drawText(s, box.left + 24f, 297f, pill)
        }

        // Cover with a soft shadow, rounded like the design's own corners
        val art = RectF(SIDE, 350f, W - SIDE, 350f + (W - 2 * SIDE))
        val radius = d.radius.value * PX * 1.5f
        cv.drawRoundRect(art, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c.surface.toArgb(); setShadowLayer(60f, 0f, 28f, ColorUtils.setAlphaComponent(0xFF000000.toInt(), 110))
        })
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(art, radius, radius, Path.Direction.CW) })
        if (cover != null) {
            val side = minOf(cover.width, cover.height) // center crop
            val src = Rect((cover.width - side) / 2, (cover.height - side) / 2, (cover.width + side) / 2, (cover.height + side) / 2)
            cv.drawBitmap(cover, src, art, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        } else {
            cv.drawColor(c.raised.toArgb())
            ContextCompat.getDrawable(ctx, R.drawable.ic_note)?.mutate()?.run {
                setTint(muted)
                val n = (art.width() * 0.38f).toInt()
                setBounds((art.centerX() - n / 2).toInt(), (art.centerY() - n / 2).toInt(), (art.centerX() + n / 2).toInt(), (art.centerY() + n / 2).toInt())
                draw(cv)
            }
        }
        cv.restore()

        // Title (up to 2 lines), then artist · album
        var y = art.bottom + 70f
        val width = (W - 2 * SIDE).toInt()
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = head; textSize = 76f; color = text; letterSpacing = if (d == Design.CODE) 0f else -0.02f
            if (d != Design.RETRO) fontVariationSettings = "'wght' 600"
        }
        y += drawBlock(cv, item.mediaMetadata.title?.toString().orEmpty(), titlePaint, width, 2, y) + 14f
        val sub = listOfNotNull(item.mediaMetadata.artist, item.mediaMetadata.albumTitle).joinToString(" · ")
        if (sub.isNotEmpty()) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font(ctx, d, head = false, body = true); textSize = 42f; color = muted }
            drawBlock(cv, sub, subPaint, width, 1, y)
        }

        // Progress bar and times, at a fixed height so every story lines up the same
        val barY = 1600f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.line.toArgb() }
        cv.drawRoundRect(RectF(SIDE, barY, W - SIDE, barY + 10f), 5f, 5f, track)
        val f = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        cv.drawRoundRect(RectF(SIDE, barY, SIDE + (W - 2 * SIDE) * f, barY + 10f), 5f, 5f, Paint(track).apply { color = c.steel.toArgb() })
        val time = TextPaint(labelPaint).apply { letterSpacing = 0.06f; textSize = 30f }
        cv.drawText(formatTime(positionMs), SIDE, barY + 62f, time)
        if (durationMs > 0) formatTime(durationMs).let { cv.drawText(it, W - SIDE - time.measureText(it), barY + 62f, time) }

        // Footer: Zeo mark · by · AmaroX wordmark (its own colors for this theme, never recolored), centered
        val markH = 46f
        val markW = markH * ZEO_ASPECT
        val by = TextPaint(labelPaint).apply { textSize = 26f }
        val byText = ctx.getString(R.string.by).uppercase(locale)
        val amx = ContextCompat.getDrawable(ctx, R.drawable.amx_wordmark)
        val amxH = 30f
        val amxW = amx?.let { amxH * it.intrinsicWidth / it.intrinsicHeight } ?: 0f
        val gap = 22f
        val total = markW + gap + by.measureText(byText) + gap + amxW
        var x = (W - total) / 2
        val footY = 1760f
        drawZeoWordmark(cv, x, footY - markH / 2, markW, text)
        x += markW + gap
        cv.drawText(byText, x, footY + 10f, by)
        x += by.measureText(byText) + gap
        amx?.setBounds(x.toInt(), (footY - amxH / 2).toInt(), (x + amxW).toInt(), (footY + amxH / 2).toInt())
        amx?.draw(cv)
        return bmp
    }

    /** Opens the share sheet for [bmp], limited to Instagram (its "Stories" target) when it's installed. */
    fun share(ctx: Context, bmp: Bitmap, chooserTitle: String) {
        val dir = File(ctx.cacheDir, "story").apply { mkdirs() }
        val file = File(dir, "zeo-story.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) }
        // shortcut: Instagram's direct "add to story" intent needs a registered Facebook app id, so this goes
        // through the share sheet (Instagram lists "Stories" there); add the id here if Zeo ever gets one.
        val insta = Intent(send).setPackage(INSTAGRAM)
        val target = if (insta.resolveActivity(ctx.packageManager) != null) insta else send
        try {
            ctx.startActivity(Intent.createChooser(target, chooserTitle).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: ActivityNotFoundException) {
            ctx.startActivity(Intent.createChooser(send, chooserTitle))
        }
    }

    private const val INSTAGRAM = "com.instagram.android"

    /** Draws [s] wrapped to [maxLines] at [y]; returns the height used. */
    private fun drawBlock(cv: Canvas, s: String, p: TextPaint, width: Int, maxLines: Int, y: Float): Float {
        val l = StaticLayout.Builder.obtain(s, 0, s.length, p, width).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        cv.save(); cv.translate(SIDE, y); l.draw(cv); cv.restore()
        return l.height.toFloat()
    }

    /** The design's fonts as framework Typefaces (the app's are Compose FontFamilies). */
    private fun font(ctx: Context, d: Design, head: Boolean, body: Boolean = false): Typeface {
        val res = when {
            d == Design.GIRLIE -> R.font.quicksand
            d == Design.CODE -> R.font.jetbrains_mono
            d == Design.RETRO && head -> return Typeface.create(Typeface.SERIF, Typeface.BOLD)
            head || body -> R.font.inter
            else -> R.font.jetbrains_mono
        }
        return ResourcesCompat.getFont(ctx, res) ?: Typeface.DEFAULT
    }

    /** The song's own cover at story size, or null (then a note placeholder is drawn). */
    private fun loadCover(ctx: Context, item: MediaItem): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.loadThumbnail(item.mediaId.toUri(), Size(1024, 1024), null)
        else item.mediaMetadata.artworkUri?.let { u -> ctx.contentResolver.openInputStream(u)?.use(BitmapFactory::decodeStream) }
    }.getOrNull()
}
