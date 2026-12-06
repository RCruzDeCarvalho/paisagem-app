package pt.ricardo.paisagem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Mode(val label: String) { BLUR("Desfocado"), CROP("Recorte"), COLOR("Cor"), MIRROR("Espelho") }

data class Ratio(val w: Int, val h: Int) {
    val v: Float get() = w.toFloat() / h
    val label: String get() = "$w:$h"
}

val RATIOS = listOf(Ratio(16, 9), Ratio(3, 2), Ratio(4, 3), Ratio(5, 4), Ratio(2, 1), Ratio(21, 9))

data class Params(
    val ratio: Ratio = RATIOS[0],
    val mode: Mode = Mode.BLUR,
    /** 0..1 */
    val blur: Float = 0.6f,
    /** 0..0.7, escurece o fundo desfocado */
    val dim: Float = 0.15f,
    /** 0.6..1, altura da imagem dentro do quadro */
    val scale: Float = 1f,
    val shadow: Boolean = true,
    val color: Int = Color.BLACK,
    /** 0..1, posição do recorte */
    val cropPos: Float = 0.5f,
)

object Render {
    /** Lado maior da imagem final. 3840 px chega para ecrãs 4K e impressão A4. */
    const val MAX_SIDE = 3840

    private fun srcAspect(src: Bitmap) = src.width.toFloat() / src.height

    /** Quanto o recorte pode andar, em fracções da parte visível, e se anda na vertical. */
    fun cropTravel(src: Bitmap, r: Ratio): Pair<Float, Boolean> {
        val a = srcAspect(src)
        return if (a > r.v) (a / r.v - 1f) to false else (r.v / a - 1f) to true
    }

    fun outputSize(src: Bitmap, p: Params, maxSide: Int): Pair<Int, Int> {
        val r = p.ratio.v
        var w: Float
        var h: Float
        if (p.mode == Mode.CROP) {
            if (srcAspect(src) > r) { h = src.height.toFloat(); w = h * r } else { w = src.width.toFloat(); h = w / r }
        } else {
            h = src.height.toFloat(); w = h * r
            if (w < src.width) { w = src.width.toFloat(); h = w / r }
        }
        val k = min(1f, maxSide / max(w, h))
        return max(1, (w * k).roundToInt()) to max(1, (h * k).roundToInt())
    }

    fun render(src: Bitmap, p: Params, maxSide: Int): Bitmap {
        val (w, h) = outputSize(src, p, maxSide)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (p.mode == Mode.CROP) {
            val r = p.ratio.v
            val sw: Float
            val sh: Float
            if (srcAspect(src) > r) { sh = src.height.toFloat(); sw = sh * r } else { sw = src.width.toFloat(); sh = sw / r }
            val left = (src.width - sw) * p.cropPos
            val top = (src.height - sh) * p.cropPos
            c.drawBitmap(
                src,
                Rect(left.roundToInt(), top.roundToInt(), (left + sw).roundToInt(), (top + sh).roundToInt()),
                Rect(0, 0, w, h), paint
            )
            return out
        }

        if (p.mode == Mode.MIRROR) {
            drawMirror(c, src, w, h, paint)
            return out
        }

        // Imagem principal, ao centro
        var fh = h * p.scale
        var fw = fh * srcAspect(src)
        if (fw > w * p.scale) { fw = w * p.scale; fh = fw / srcAspect(src) }
        val fg = RectF((w - fw) / 2f, (h - fh) / 2f, (w + fw) / 2f, (h + fh) / 2f)

        if (p.mode == Mode.BLUR) {
            drawBlur(c, src, w, h, p.blur)
            if (p.dim > 0f) c.drawColor(Color.argb((p.dim * 255).roundToInt(), 0, 0, 0))
        } else {
            c.drawColor(p.color)
        }

        if (p.shadow) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                setShadowLayer(h * 0.035f, 0f, h * 0.012f, Color.argb(130, 0, 0, 0))
            }
            c.drawRect(fg, sp)
        }
        c.drawBitmap(src, null, fg, paint)
        return out
    }

    /** Desenha src a cobrir o rectângulo (0,0,w,h), cortando o que sobra. */
    private fun drawCover(c: Canvas, src: Bitmap, w: Int, h: Int, paint: Paint) {
        val k = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = w / k
        val sh = h / k
        val l = (src.width - sw) / 2f
        val t = (src.height - sh) / 2f
        c.drawBitmap(src, Rect(l.toInt(), t.toInt(), (l + sw).toInt(), (t + sh).toInt()), Rect(0, 0, w, h), paint)
    }

    /**
     * Desfoque que funciona em qualquer versão do Android: reduz muito, desfoca,
     * sobe para um tamanho intermédio, volta a desfocar (tira o aspecto de grelha) e só então estica.
     */
    private fun drawBlur(c: Canvas, src: Bitmap, w: Int, h: Int, strength: Float) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val smallW = (140f - 110f * strength).roundToInt().coerceAtLeast(16)
        val smallH = max(4, (smallW * h.toFloat() / w).roundToInt())
        val small = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        drawCover(Canvas(small), src, smallW, smallH, paint)
        boxBlur(small, 1 + (strength * 2).roundToInt(), 2)

        val midW = min(w, smallW * 8)
        val midH = max(1, (midW * h.toFloat() / w).roundToInt())
        val mid = Bitmap.createScaledBitmap(small, midW, midH, true)
        small.recycle()
        boxBlur(mid, max(2, midW / smallW), 2)

        c.drawBitmap(mid, null, Rect(0, 0, w, h), paint)
        mid.recycle()
    }

    /** Imagem ao centro, cópias espelhadas a encher os lados. */
    private fun drawMirror(c: Canvas, src: Bitmap, w: Int, h: Int, paint: Paint) {
        var fw = h * srcAspect(src)
        var fh = h.toFloat()
        if (fw > w) { fw = w.toFloat(); fh = fw / srcAspect(src) }
        val top = (h - fh) / 2f
        val left0 = (w - fw) / 2f

        fun tile(l: Float, flipped: Boolean) {
            val r = RectF(l, top, l + fw, top + fh)
            if (flipped) {
                c.save()
                c.scale(-1f, 1f, r.centerX(), 0f)
                c.drawBitmap(src, null, r, paint)
                c.restore()
            } else c.drawBitmap(src, null, r, paint)
        }

        tile(left0, false)
        var l = left0 - fw
        var flip = true
        while (l + fw > 0f) { tile(l, flip); l -= fw; flip = !flip }
        l = left0 + fw
        flip = true
        while (l < w) { tile(l, flip); l += fw; flip = !flip }
    }

    /** Cores sugeridas para o modo Cor: tiradas da imagem e alguns neutros. */
    fun swatches(src: Bitmap): List<Int> {
        val s = Bitmap.createScaledBitmap(src, 24, 32, true)
        fun avg(x0: Int, x1: Int, y0: Int, y1: Int): Int {
            var r = 0L; var g = 0L; var b = 0L; var n = 0
            for (y in y0 until y1) for (x in x0 until x1) {
                val p = s.getPixel(x, y)
                r += Color.red(p); g += Color.green(p); b += Color.blue(p); n++
            }
            return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        }
        fun darker(c: Int, k: Float) = Color.rgb(
            (Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt()
        )
        val all = avg(0, 24, 0, 32)
        val top = avg(0, 24, 0, 6)
        val bottom = avg(0, 24, 26, 32)
        val sides = avg(0, 3, 0, 32)
        s.recycle()
        return listOf(
            darker(all, 0.35f), all, top, bottom, sides,
            Color.rgb(17, 19, 21), Color.WHITE, Color.rgb(246, 241, 232)
        ).distinct()
    }

    private fun boxBlur(b: Bitmap, r: Int, passes: Int) {
        if (r < 1) return
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        val tmp = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        repeat(passes) {
            pass(px, tmp, w, h, r, true)
            pass(tmp, px, w, h, r, false)
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horiz: Boolean) {
        val len = if (horiz) w else h
        val lines = if (horiz) h else w
        val div = 2 * r + 1
        for (line in 0 until lines) {
            val base = if (horiz) line * w else line
            val step = if (horiz) 1 else w
            fun at(i: Int) = src[base + i.coerceIn(0, len - 1) * step]
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = at(i)
                sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
            }
            for (i in 0 until len) {
                dst[base + i * step] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val out = at(i - r)
                val inn = at(i + r + 1)
                sr += ((inn shr 16) and 255) - ((out shr 16) and 255)
                sg += ((inn shr 8) and 255) - ((out shr 8) and 255)
                sb += (inn and 255) - (out and 255)
            }
        }
    }
}
