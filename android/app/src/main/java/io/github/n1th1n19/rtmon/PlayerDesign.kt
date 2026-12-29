package io.github.n1th1n19.rtmon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.sqrt

/**
 * The now-playing widgets.
 *
 * The buttons are drawn here, and clear views in the widget_player_* layouts lie on top to take the taps.
 * Both use the same sizes in dp, so nothing here is scaled as a whole.
 */
class PlayerDesign(private val context: Context, private val kit: DrawKit) {

    private val textScale = kit.labelSize / 12f
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, w: Float, h: Float, panel: Panel, song: Song) {
        canvas.save()
        when (panel) {
            Panel.PLAYER_PILL -> drawPill(canvas, w, h, song)
            Panel.PLAYER_BAR -> drawBar(canvas, w, h, song)
            Panel.PLAYER_DOTS -> drawDots(canvas, w, h, song)
            Panel.PLAYER_COVER -> drawCover(canvas, w, h, song)
            Panel.PLAYER_RECORD -> drawRecord(canvas, w, h, song)
            Panel.PLAYER_WHEEL -> drawWheel(canvas, w, h, song)
            Panel.PLAYER_CASSETTE -> drawCassette(canvas, w, h, song)
            else -> drawPlayer(canvas, w, h, song)
        }
        canvas.restore()
    }

    /** Stays a pill in the middle when the widget is made taller. */
    private fun drawPill(canvas: Canvas, w: Float, height: Float, song: Song) {
        val h = minOf(height, w * .5f)
        canvas.translate(0f, (height - h) / 2)
        val end = h / 2
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), end, end, Path.Direction.CW) })
        canvas.drawColor(kit.surface)
        val radius = minOf(end - 9f, 30f)
        kit.arc(canvas, end, end, radius + 3f, 0f, 360f, 3f, kit.track)
        kit.arc(canvas, end, end, radius + 3f, -90f, 360f * song.progress, 3f, kit.ink)
        playButton(canvas, end, end, radius - 3f, song.playing)
        words(canvas, song, h + 2f, end, w - h - 15f, 14f, 12f)
    }

    private fun drawBar(canvas: Canvas, w: Float, h: Float, song: Song) {
        val side = minOf(h - 20f, 90f)
        var left = 18f
        if (w >= 290f) {
            art(canvas, song, RectF(10f, (h - side) / 2, 10f + side, (h + side) / 2), 16f)
            left = 10f + side + 12f
        }
        val room = w - BAR_BUTTONS - 6f - left
        if (room > 24f) {
            val flat = h < 66f
            words(canvas, song, left, if (flat) h / 2 else h / 2 - 5f, room, 14f, 12f)
            if (!flat) line(canvas, left, left + room, h / 2 + 25f, song.progress, 3f)
        }
        barButtons(canvas, w, h, song)
    }

    /** The song's progress as a field of dots. */
    private fun drawDots(canvas: Canvas, w: Float, h: Float, song: Song) {
        val left = 18f
        val room = w - BAR_BUTTONS - 10f - left
        if (room > 24f) {
            // Flat widgets only have room for the title and the dots.
            val flat = h < 66f
            val m = if (flat) h / 2 + 9f else h / 2
            clipped(canvas, if (flat && !song.allowed) under(song) else title(song), left, m - 19f, 14f, kit.bold, kit.ink, room)
            val columns = (room / 6f).toInt()
            val lit = song.progress * columns * 3
            for (i in 0 until columns * 3) {
                kit.fill.color = if (i < lit) kit.ink else kit.color(R.color.widget_dot_off)
                canvas.drawCircle(left + 2.3f + (i / 3) * 6f, m - 4f + (i % 3) * 6f, 2.3f, kit.fill)
            }
            if (flat) Unit else if (song.durationMs > 0L) {
                clipped(canvas, "${Stats.playTime(song.positionMs)} / ${Stats.playTime(song.durationMs)}", left, m + 22f, 12f, kit.medium, kit.quiet, room)
            } else clipped(canvas, under(song), left, m + 22f, 12f, kit.medium, kit.quiet, room)
        }
        barButtons(canvas, w, h, song)
    }

    /** The picture on top, and everything else on its own strip below it. */
    private fun drawCover(canvas: Canvas, w: Float, h: Float, song: Song) {
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), kit.corner, kit.corner, Path.Direction.CW) })
        val twoLines = h >= 200f
        val middle = h - if (twoLines) 60f + 17f * textScale else 57f + 9f * textScale
        val cover = RectF(0f, 0f, w, middle - (if (twoLines) 24f else 14f) * textScale)
        canvas.drawColor(COVER_STRIP)
        if (song.art != null) picture(canvas, song.art, cover, 0f) else {
            kit.fill.color = COVER
            canvas.drawRect(cover, kit.fill)
            note(canvas, w / 2, cover.centerY(), cover.height() * .28f, COVER_NOTE)
        }
        if (twoLines) words(canvas, song, 14f, middle, w - 28f, 15f, 12f, Color.WHITE, COVER_QUIET)
        else clipped(canvas, oneLine(song), 14f, middle, 14f, kit.bold, Color.WHITE, w - 28f)
        line(canvas, 14f, w - 14f, h - 51f, song.progress, 3f, Color.WHITE, COVER_TRACK)
        rowButtons(canvas, w, h - 26f, song, Color.WHITE, Color.BLACK, 17f)
    }

    /** A sleeve with the record half out. */
    private fun drawRecord(canvas: Canvas, w: Float, h: Float, song: Song) {
        val side = minOf(h - ROW - 38f, (w - 28f) / 1.5f)
        val left = (w - side * 1.5f) / 2
        val top = 13f
        val x = left + side
        val y = top + side / 2
        val radius = side / 2 - 1f
        kit.fill.color = RECORD
        canvas.drawCircle(x, y, radius, kit.fill)
        for (i in 1..4) kit.arc(canvas, x, y, radius * (.5f + i * .115f), 0f, 360f, .7f, GROOVE)
        kit.arc(canvas, x, y, radius, 0f, 360f, 1f, GROOVE)
        kit.fill.color = kit.color(R.color.race_needle)
        canvas.drawCircle(x, y, radius * .36f, kit.fill)
        kit.fill.color = RECORD
        canvas.drawCircle(x, y, radius * .07f, kit.fill)
        art(canvas, song, RectF(left, top, x, top + side), 8f)
        clipped(canvas, oneLine(song), w / 2, h - ROW - 11f, 12.5f, kit.bold, kit.ink, w - 28f, Paint.Align.CENTER)
        line(canvas, 14f, w - 14f, h - ROW + 1f, song.progress, 3f)
        rowButtons(canvas, w, h - 25f, song, kit.ink, kit.surface, 16f)
    }

    /** A pocket player: a screen and a wheel with the buttons. */
    private fun drawWheel(canvas: Canvas, w: Float, h: Float, song: Song) {
        val screen = RectF(11f, 11f, w - 11f, h * .38f)
        kit.fill.color = kit.color(R.color.widget_graph_background)
        canvas.drawRoundRect(screen, 14f, 14f, kit.fill)
        if (screen.height() >= 18f + 25f * textScale) words(canvas, song, screen.left + 10f, screen.centerY() - 4f, screen.width() - 20f, 12.5f, 11f, tight = true)
        else clipped(canvas, oneLine(song), screen.left + 10f, screen.centerY() - 4f, 12.5f, kit.bold, kit.ink, screen.width() - 20f)
        line(canvas, screen.left + 10f, screen.right - 10f, screen.bottom - 6f, song.progress, 2.5f)
        val x = w / 2
        val y = h * .69f
        val radius = minOf(h * .275f, w * .4f)
        kit.fill.color = kit.track
        canvas.drawCircle(x, y, radius, kit.fill)
        playButton(canvas, x, y, minOf(radius * .42f, 24f), song.playing)
        skip(canvas, x - radius * .72f, y, radius * .15f, forward = false, kit.ink)
        skip(canvas, x + radius * .72f, y, radius * .15f, forward = true, kit.ink)
    }

    private fun drawPlayer(canvas: Canvas, w: Float, h: Float, song: Song) {
        val side = h - ROW - 20f
        art(canvas, song, RectF(14f, 14f, 14f + side, 14f + side), 16f)
        val left = 14f + side + 14f
        val right = w - 18f
        val low = 14f + side
        val timed = song.durationMs > 0L && side >= 30f + 40f * textScale
        val middle = 14f + (if (timed) side - 26f else side) / 2
        if (side >= 34f * textScale) words(canvas, song, left, middle, right - left, 17f, 13f)
        else clipped(canvas, oneLine(song), left, middle, 15f, kit.bold, kit.ink, right - left)
        if (timed) {
            val now = Stats.playTime(song.positionMs)
            val size = 12f
            kit.text(canvas, now, left, low - 6f, size, kit.medium, kit.quiet)
            kit.text(canvas, Stats.playTime(song.durationMs), right, low - 6f, size, kit.medium, kit.quiet, Paint.Align.RIGHT)
            line(canvas, left, right, low - 21f, song.progress, 4f, knob = true)
        }
        rowButtons(canvas, w, h - 27f, song, kit.ink, kit.surface, 19f)
    }

    /** The tape winds from the left reel to the right one as the song plays. */
    private fun drawCassette(canvas: Canvas, w: Float, h: Float, song: Song) {
        val shell = RectF(12f, 12f, w - 12f, h - ROW - 4f)
        kit.fill.color = kit.track
        canvas.drawRoundRect(shell, 14f, 14f, kit.fill)
        val label = RectF(shell.left + 9f, shell.top + 8f, shell.right - 9f, shell.top + 32f)
        kit.fill.color = kit.ink
        canvas.drawRoundRect(label, 7f, 7f, kit.fill)
        clipped(canvas, oneLine(song), label.left + 10f, label.centerY(), 13f, kit.bold, kit.surface, label.width() - 20f)

        val window = RectF(w / 2 - 88f, label.bottom + 7f, w / 2 + 88f, shell.bottom - 8f)
        if (window.height() > 24f) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(window, 12f, 12f, Path.Direction.CW) })
            canvas.drawColor(kit.surface)
            val hub = minOf(window.height() * .24f, 13f)
            val full = 44f
            // The tape's length doesn't change, so the two areas always add up to the same.
            fun tape(part: Float) = sqrt(hub * hub + part * (full * full - hub * hub))
            for ((x, part) in listOf(w / 2 - 48f to 1f - song.progress, w / 2 + 48f to song.progress)) {
                kit.fill.color = TAPE
                canvas.drawCircle(x, window.centerY(), tape(part) + 2f, kit.fill)
                kit.fill.color = Color.WHITE
                canvas.drawCircle(x, window.centerY(), hub, kit.fill)
                kit.stroke.color = TAPE
                kit.stroke.strokeWidth = 2.4f
                kit.stroke.strokeCap = Paint.Cap.BUTT
                for (i in 0 until 6) {
                    canvas.save()
                    canvas.rotate(i * 60f + song.progress * 720f, x, window.centerY())
                    canvas.drawLine(x, window.centerY() - hub, x, window.centerY() - hub * .55f, kit.stroke)
                    canvas.restore()
                }
            }
            canvas.restore()
        }
        val key = (w - 24f - 16f) / 3
        for (i in 0..2) {
            kit.fill.color = if (i == 1) kit.ink else kit.track
            val left = 12f + i * (key + 8f)
            canvas.drawRoundRect(RectF(left, h - ROW + 4f, left + key, h - 11f), 12f, 12f, kit.fill)
        }
        val y = h - ROW / 2 - 3.5f
        skip(canvas, 12f + key / 2, y, 6.5f, forward = false, kit.ink)
        playSign(canvas, w / 2, y, 8f, song.playing, kit.surface)
        skip(canvas, w - 12f - key / 2, y, 6.5f, forward = true, kit.ink)
    }

    // Parts

    private fun title(song: Song) = song.title ?: context.getString(if (song.allowed) R.string.player_nothing else R.string.player_title)

    private fun under(song: Song) = if (!song.allowed) context.getString(R.string.player_allow) else song.artist.orEmpty()

    private fun oneLine(song: Song) = if (song.allowed) listOfNotNull(title(song), song.artist).joinToString(" · ") else under(song)

    /** The title with the artist below it, together centred on [middle]. */
    private fun words(
        canvas: Canvas, song: Song, x: Float, middle: Float, room: Float, big: Float, small: Float,
        ink: Int = kit.ink, quiet: Int = kit.quiet, tight: Boolean = false
    ) {
        val under = under(song)
        val apart = if (under.isEmpty()) 0f else (big + small) * (if (tight) .29f else .33f) * textScale
        clipped(canvas, title(song), x, middle - apart, big, kit.bold, ink, room)
        if (under.isNotEmpty()) clipped(canvas, under, x, middle + apart, small, kit.medium, quiet, room)
    }

    /** One line that gets a little smaller when it is too long, and then ends in "…". */
    private fun clipped(
        canvas: Canvas, text: String, x: Float, middle: Float, size: Float, face: Typeface, color: Int, room: Float,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        val usual = size * textScale
        val fitting = maxOf(kit.fit(text, usual, face, room), usual * .85f)
        kit.text(canvas, kit.shorten(text, fitting, face, room), x, middle, fitting, face, color, align)
    }

    private fun line(
        canvas: Canvas, left: Float, right: Float, y: Float, part: Float, thickness: Float,
        color: Int = kit.ink, track: Int = kit.track, knob: Boolean = false
    ) {
        val r = thickness / 2
        kit.fill.color = track
        canvas.drawRoundRect(RectF(left, y - r, right, y + r), r, r, kit.fill)
        if (part <= 0f) return
        val end = left + (right - left) * part
        kit.fill.color = color
        canvas.drawRoundRect(RectF(left, y - r, maxOf(end, left + thickness), y + r), r, r, kit.fill)
        if (knob) canvas.drawCircle(end, y, thickness * 1.2f, kit.fill)
    }

    private fun art(canvas: Canvas, song: Song, box: RectF, radius: Float) {
        if (song.art != null) return picture(canvas, song.art, box, radius)
        kit.fill.color = kit.track
        canvas.drawRoundRect(box, radius, radius, kit.fill)
        note(canvas, box.centerX(), box.centerY(), box.height() * .3f, kit.quiet)
    }

    /** Fills [box] with the middle of the picture. */
    private fun picture(canvas: Canvas, art: Bitmap, box: RectF, radius: Float) {
        val scale = maxOf(box.width() / art.width, box.height() / art.height)
        picture.shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(box.centerX() - art.width * scale / 2, box.centerY() - art.height * scale / 2)
            })
        }
        canvas.drawRoundRect(box, radius, radius, picture)
        picture.shader = null
    }

    /** A music note, where the player gives no picture. */
    private fun note(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        kit.fill.color = color
        canvas.drawOval(RectF(x - size * .75f, y + size * .3f, x + size * .1f, y + size), kit.fill)
        canvas.drawRect(x - size * .1f, y - size, x + size * .1f, y + size * .65f, kit.fill)
        canvas.drawPath(Path().apply {
            moveTo(x - size * .1f, y - size)
            quadTo(x + size * .15f, y - size * .55f, x + size * .75f, y - size * .4f)
            lineTo(x + size * .75f, y)
            quadTo(x + size * .2f, y - size * .15f, x - size * .1f, y - size * .45f)
            close()
        }, kit.fill)
    }

    /** Previous, play and next at the right end, 48 dp each. */
    private fun barButtons(canvas: Canvas, w: Float, h: Float, song: Song) {
        val x = w - 6f - BAR_BUTTONS / 2
        skip(canvas, x - 46f, h / 2, 7f, forward = false, kit.ink)
        playButton(canvas, x, h / 2, 20f, song.playing)
        skip(canvas, x + 46f, h / 2, 7f, forward = true, kit.ink)
    }

    /** Previous, play and next in a row over the whole width. */
    private fun rowButtons(canvas: Canvas, w: Float, y: Float, song: Song, color: Int, inside: Int, radius: Float) {
        skip(canvas, w / 6, y, radius * .38f, forward = false, color)
        playButton(canvas, w / 2, y, radius, song.playing, color, inside)
        skip(canvas, w * 5 / 6, y, radius * .38f, forward = true, color)
    }

    private fun playButton(
        canvas: Canvas, x: Float, y: Float, radius: Float, playing: Boolean, color: Int = kit.ink, inside: Int = kit.surface
    ) {
        kit.fill.color = color
        canvas.drawCircle(x, y, radius, kit.fill)
        playSign(canvas, x, y, radius * .4f, playing, inside)
    }

    /** Shows what a tap does: pause while playing, play while not. */
    private fun playSign(canvas: Canvas, x: Float, y: Float, size: Float, playing: Boolean, color: Int) {
        kit.fill.color = color
        if (playing) for (side in listOf(-1, 1)) {
            val middle = x + side * size * .52f
            canvas.drawRoundRect(RectF(middle - size * .3f, y - size, middle + size * .3f, y + size), size * .15f, size * .15f, kit.fill)
        } else triangle(canvas, x + size * .15f, y, size, 1f)
    }

    private fun skip(canvas: Canvas, x: Float, y: Float, size: Float, forward: Boolean, color: Int) {
        val way = if (forward) 1f else -1f
        kit.fill.color = color
        triangle(canvas, x - way * size * .25f, y, size, way)
        val bar = x + way * size * .95f
        canvas.drawRoundRect(RectF(bar - size * .18f, y - size, bar + size * .18f, y + size), size * .1f, size * .1f, kit.fill)
    }

    private fun triangle(canvas: Canvas, x: Float, y: Float, size: Float, way: Float) = canvas.drawPath(Path().apply {
        moveTo(x + way * size, y)
        lineTo(x - way * size * .75f, y - size)
        lineTo(x - way * size * .75f, y + size)
        close()
    }, kit.fill)

    private companion object {
        /** The same as in widget_player_bar.xml. */
        const val BAR_BUTTONS = 144f

        /** The same as in widget_player_row.xml. */
        const val ROW = 52f

        // The cover, the record and the tape look the same in light and dark.
        const val COVER = 0xFF2C2C30.toInt()
        const val COVER_NOTE = 0xFF6A6A70.toInt()
        const val COVER_QUIET = 0xFFE0E0E0.toInt()
        const val COVER_TRACK = 0x66FFFFFF
        const val COVER_STRIP = 0xFF161618.toInt()
        const val RECORD = 0xFF0A0A0A.toInt()
        const val GROOVE = 0xFF4A4A4A.toInt()
        const val TAPE = 0xFF4A3426.toInt()
    }
}
