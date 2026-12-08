package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.StoreSettingsEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Charte graphique commune à tous les documents (factures, rapports, fiches de paie). */
internal object Brand {
    const val NAVY = "#0B1F4B"
    const val NAVY_MID = "#173C8C"
    const val GOLD = "#D4A62A"
    const val GOLD_LIGHT = "#F6DE8D"
    const val INK = "#101A3A"
    const val GRAY = "#5B6485"
    const val STAMP = "#1D3FA8"
    val BAND_TEXT: String get() = BrandText.banner()

    fun tagline(s: StoreSettingsEntity): String = s.slogan.ifBlank { "Votre partenaire de confiance" }
    fun storeName(s: StoreSettingsEntity): String = s.storeName.ifBlank { "SMART STORE PRO" }
    fun place(s: StoreSettingsEntity): String =
        listOf(s.address, s.location).filter { it.isNotBlank() }.joinToString(", ").ifBlank { s.city.ifBlank { "—" } }
    fun dateOnly(t: Long): String = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(t))
    fun timeOnly(t: Long): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(t))
}

internal fun fitTextTo(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    val n = paint.breakText(text, true, (maxWidth - paint.measureText("…")).coerceAtLeast(1f), null)
    return text.take(n).trimEnd() + "…"
}

/** Matrice QR (true = module sombre) ou null si l'encodage échoue. */
internal fun qrMatrix(text: String): Array<BooleanArray>? = runCatching {
    val bm = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)
    Array(bm.height) { y -> BooleanArray(bm.width) { x -> bm[x, y] } }
}.getOrNull()

/** Ligne de total : libellé, valeur, mise en évidence en rouge (reste à payer). */
internal data class TotalRow(val label: String, val value: String, val danger: Boolean = false)

/**
 * Document PDF A4 à la charte « bleu nuit & or » : bandeau, lignes d'identité, titre en pastille,
 * cadres, tableau multipage, totaux, tampon, signatures et pied de page avec QR code.
 */
internal class BrandedPdf(
    private val settings: StoreSettingsEntity,
    private val issuedBy: String,
    private val qrText: String,
    private val footerText: String? = null
) {
    val pw = 595f
    val ph = 842f
    val m = 32f
    private val bottomLimit = ph - 84f

    private val navy = Color.parseColor(Brand.NAVY)
    private val navyMid = Color.parseColor(Brand.NAVY_MID)
    private val gold = Color.parseColor(Brand.GOLD)
    private val goldLight = Color.parseColor(Brand.GOLD_LIGHT)
    private val ink = Color.parseColor(Brand.INK)
    private val gray = Color.parseColor(Brand.GRAY)
    private val stampColor = Color.parseColor(Brand.STAMP)
    private val red = Color.parseColor("#B42318")

    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var pageNo = 0
    private lateinit var c: Canvas
    var y = 0f
        private set
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val storeName = Brand.storeName(settings)

    private fun tp(
        color: Int,
        size: Float,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
        italic: Boolean = false,
        serif: Boolean = false
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        textAlign = align
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.DEFAULT, style)
    }

    private fun shrinkToFit(text: String, startSize: Float, minSize: Float, maxWidth: Float, build: (Float) -> Paint): Paint {
        var size = startSize
        var p = build(size)
        while (p.measureText(text) > maxWidth && size > minSize) {
            size -= 1f
            p = build(size)
        }
        return p
    }

    // ---------------------------------------------------------------- pages

    private fun startPage(first: Boolean) {
        if (page != null) finishPage()
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pw.toInt(), ph.toInt(), pageNo).create())
        c = page!!.canvas
        if (first) drawBigHeader() else drawSmallHeader()
    }

    fun begin() = startPage(true)

    private fun navyGradient(x0: Float, y0: Float, x1: Float, y1: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(x0, y0, x1, y1, navy, navyMid, Shader.TileMode.CLAMP)
    }

    private fun goldGradient(x0: Float, y0: Float, x1: Float, y1: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(x0, y0, x1, y1, goldLight, gold, Shader.TileMode.CLAMP)
    }

    private fun swoosh(top: Float, width: Float) {
        val p = Path()
        p.moveTo(0f, top + 6f)
        p.quadTo(width * 0.45f, top + 34f, width, top)
        p.lineTo(width, top + 9f)
        p.quadTo(width * 0.45f, top + 46f, 0f, top + 17f)
        p.close()
        fill.shader = null
        fill.color = gold
        c.drawPath(p, fill)
    }

    private fun drawBigHeader() {
        val h = 150f
        c.drawRect(0f, 0f, pw, h, navyGradient(0f, 0f, pw, h))
        fill.shader = null
        fill.color = Color.argb(34, 255, 255, 255)
        c.drawCircle(pw - 62f, 46f, 92f, fill)
        fill.color = Color.argb(22, 255, 255, 255)
        c.drawCircle(pw - 130f, 120f, 64f, fill)
        swoosh(h - 22f, pw)

        // Logo : médaillon or avec l'initiale du magasin
        val cx = m + 34f
        val cy = 62f
        val logo = BrandLogo.bitmap()
        if (logo != null) {
            // Logo personnel de la boutique : cadre blanc à filet or
            val frame = RectF(cx - 34f, cy - 34f, cx + 34f, cy + 34f)
            fill.color = gold
            c.drawRoundRect(frame, 14f, 14f, fill)
            fill.color = Color.WHITE
            c.drawRoundRect(RectF(frame.left + 2.5f, frame.top + 2.5f, frame.right - 2.5f, frame.bottom - 2.5f), 12f, 12f, fill)
            val side = 56f
            val k = minOf(side / logo.width, side / logo.height)
            val lw = logo.width * k
            val lh = logo.height * k
            val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            c.drawBitmap(logo, null, RectF(cx - lw / 2f, cy - lh / 2f, cx + lw / 2f, cy + lh / 2f), bp)
        } else {
            fill.color = gold
            c.drawCircle(cx, cy, 33f, fill)
            fill.color = navy
            c.drawCircle(cx, cy, 28f, fill)
            c.drawText(storeName.take(1).uppercase(), cx, cy + 13f, tp(gold, 38f, true, Paint.Align.CENTER, serif = true))
        }

        val words = storeName.uppercase().trim().split(" ").filter { it.isNotBlank() }
        val first = words.firstOrNull() ?: storeName.uppercase()
        val rest = words.drop(1).joinToString(" ")
        val textX = m + 82f
        val maxW = pw - textX - 120f
        if (rest.isNotBlank()) {
            c.drawText(first, textX, 52f, shrinkToFit(first, 30f, 14f, maxW) { tp(Color.WHITE, it, true, serif = true) })
            c.drawText(rest, textX, 86f, shrinkToFit(rest, 30f, 14f, maxW) { tp(gold, it, true, serif = true) })
        } else {
            c.drawText(first, textX, 66f, shrinkToFit(first, 32f, 14f, maxW) { tp(Color.WHITE, it, true, serif = true) })
        }
        val tag = tp(Color.WHITE, 11f, false, italic = true, serif = true)
        c.drawText(fitTextTo(Brand.tagline(settings), tag, maxW + 40f), textX, 106f, tag)

        // Bandeau or
        val band = RectF(m + 60f, 116f, m + 60f + 330f, 138f)
        c.drawRoundRect(band, 11f, 11f, goldGradient(band.left, band.top, band.right, band.bottom))
        c.drawText(Brand.BAND_TEXT, band.centerX(), band.top + 15.5f, tp(navy, 11f, true, Paint.Align.CENTER, italic = true, serif = true))
        y = h + 24f
    }

    private fun drawSmallHeader() {
        val h = 46f
        c.drawRect(0f, 0f, pw, h, navyGradient(0f, 0f, pw, h))
        fill.shader = null
        fill.color = gold
        c.drawRect(0f, h, pw, h + 3f, fill)
        val p = shrinkToFit(storeName.uppercase(), 16f, 10f, pw - 2 * m, { tp(Color.WHITE, it, true, serif = true) })
        c.drawText(storeName.uppercase(), m, 30f, p)
        y = h + 22f
    }

    private fun drawFooter() {
        val h = 66f
        val top = ph - h
        c.drawRect(0f, top, pw, ph, navyGradient(0f, top, pw, ph))
        swoosh(top - 8f, pw)
        fill.shader = null
        val msg = footerText ?: "$storeName, votre partenaire de confiance !"
        val mp = shrinkToFit(msg, 13f, 8f, pw - 2 * m - 70f) { tp(Color.WHITE, it, false, Paint.Align.CENTER, italic = true, serif = true) }
        c.drawText(fitTextTo(msg, mp, pw - 2 * m - 70f), (pw - 70f) / 2f, top + 30f, mp)
        val small = tp(Color.parseColor("#C9D3F2"), 7.5f, false, Paint.Align.CENTER)
        val gen = "Émis par ${issuedBy.ifBlank { "—" }} · ${Formatters.dateTimeWithSeconds(System.currentTimeMillis())} · Page $pageNo"
        c.drawText(fitTextTo(gen, small, pw - 2 * m - 70f), (pw - 70f) / 2f, top + 48f, small)
        drawQr(pw - m - 46f, top + 10f, 46f)
    }

    private fun drawQr(x: Float, yy: Float, size: Float) {
        fill.shader = null
        fill.color = Color.WHITE
        c.drawRoundRect(RectF(x, yy, x + size, yy + size), 4f, 4f, fill)
        val mx = qrMatrix(qrText) ?: return
        val n = mx.size
        val quiet = 3f
        val cell = (size - 2 * quiet) / n
        fill.color = navy
        for (r in 0 until n) for (col in 0 until n) {
            if (mx[r][col]) c.drawRect(x + quiet + col * cell, yy + quiet + r * cell, x + quiet + (col + 1) * cell + 0.25f, yy + quiet + (r + 1) * cell + 0.25f, fill)
        }
    }

    private fun finishPage() {
        drawFooter()
        doc.finishPage(page)
        page = null
    }

    private fun ensure(h: Float) {
        if (y + h > bottomLimit) startPage(false)
    }

    // ---------------------------------------------------------------- blocs

    /** Deux colonnes « libellé : valeur » sous le bandeau. */
    fun infoRows(left: List<Pair<String, String>>, right: List<Pair<String, String>>) {
        val colW = (pw - 2 * m) / 2f - 14f
        val rows = maxOf(left.size, right.size)
        fun draw(list: List<Pair<String, String>>, x: Float) {
            list.forEachIndexed { i, (k, v) ->
                val yy = y + 12f + i * 18f
                fill.shader = null
                fill.color = gold
                c.drawCircle(x + 4f, yy - 3.5f, 3.4f, fill)
                var tx = x + 14f
                if (k.isNotBlank()) {
                    val lp = tp(ink, 10.5f)
                    val lt = "$k : "
                    c.drawText(lt, tx, yy, lp)
                    tx += lp.measureText(lt)
                }
                val vp = tp(ink, 10.5f, true)
                c.drawText(fitTextTo(v.ifBlank { "—" }, vp, x + colW - tx), tx, yy, vp)
            }
        }
        draw(left, m)
        draw(right, m + colW + 28f)
        line.color = Color.parseColor("#C9D0E6")
        line.strokeWidth = 0.8f
        c.drawLine(pw / 2f - 4f, y + 2f, pw / 2f - 4f, y + rows * 18f, line)
        y += rows * 18f + 16f
    }

    /** Pastille de titre : « FACTURE » + numéro, entourée d'un filet or. */
    fun titlePill(title: String, number: String) {
        val w = 372f
        val h = 64f
        val x = (pw - w) / 2f
        val r = RectF(x, y, x + w, y + h)
        c.drawRoundRect(r, 30f, 30f, navyGradient(x, y, x + w, y + h))
        line.color = gold
        line.strokeWidth = 2.6f
        c.drawRoundRect(r, 30f, 30f, line)
        val tpaint = shrinkToFit(title, 30f, 14f, w - 70f) { tp(Color.WHITE, it, true, Paint.Align.CENTER, serif = true) }
        c.drawText(title, pw / 2f, y + 32f, tpaint)
        if (number.isNotBlank()) {
            val np = tp(Color.WHITE, 13f, true, Paint.Align.CENTER)
            val label = fitTextTo(number, np, w - 150f)
            c.drawText(label, pw / 2f, y + 54f, np)
            val half = np.measureText(label) / 2f
            line.color = gold
            line.strokeWidth = 1.4f
            c.drawLine(x + 22f, y + 50f, pw / 2f - half - 10f, y + 50f, line)
            c.drawLine(pw / 2f + half + 10f, y + 50f, x + w - 22f, y + 50f, line)
        }
        y += h + 18f
    }

    private fun titledBox(x: Float, width: Float, title: String, lines: List<Pair<String, String>>, boxH: Float) {
        val top = y + 11f
        val rect = RectF(x, top, x + width, top + boxH - 11f)
        fill.shader = null
        fill.color = Color.WHITE
        c.drawRoundRect(rect, 10f, 10f, fill)
        line.color = navy
        line.strokeWidth = 1.2f
        c.drawRoundRect(rect, 10f, 10f, line)
        val tp1 = tp(Color.WHITE, 11.5f, true, serif = true)
        val tabW = minOf(width - 24f, tp1.measureText(title) + 44f)
        val tab = RectF(x, y, x + tabW, y + 24f)
        c.drawRoundRect(tab, 12f, 12f, navyGradient(tab.left, tab.top, tab.right, tab.bottom))
        fill.shader = null
        fill.color = gold
        c.drawCircle(x + 14f, y + 12f, 5f, fill)
        c.drawText(fitTextTo(title, tp1, tabW - 34f), x + 26f, y + 16f, tp1)
        lines.forEachIndexed { i, (k, v) ->
            val yy = y + 44f + i * 17f
            var tx = x + 14f
            if (k.isNotBlank()) {
                val lp = tp(ink, 10.5f)
                val lt = "$k : "
                c.drawText(lt, tx, yy, lp)
                tx += lp.measureText(lt)
            }
            val vp = tp(ink, 10.5f)
            c.drawText(fitTextTo(v.ifBlank { "—" }, vp, x + width - 10f - tx), tx, yy, vp)
        }
    }

    /** Deux cadres à onglet : informations du client (large) et date / heure (étroit). */
    fun infoBoxes(
        leftTitle: String, left: List<Pair<String, String>>,
        rightTitle: String, right: List<Pair<String, String>>
    ) {
        val total = pw - 2 * m
        val lw = total * 0.60f
        val rw = total - lw - 14f
        val boxH = 44f + maxOf(left.size, right.size) * 17f + 6f
        ensure(boxH + 10f)
        titledBox(m, lw, leftTitle, left, boxH)
        titledBox(m + lw + 14f, rw, rightTitle, right, boxH)
        y += boxH + 16f
    }

    /** Tableau multipage : en-tête bleu nuit, quadrillage fin. `weights` règle la largeur relative des colonnes. */
    fun table(headers: List<String>, weights: List<Float>, rightAligned: Set<Int>, rows: List<List<String>>, rowH: Float = 23f) {
        val total = pw - 2 * m
        val sum = weights.sum()
        val widths = weights.map { it / sum * total }
        val xs = ArrayList<Float>()
        var acc = m
        widths.forEach { xs.add(acc); acc += it }

        fun header() {
            ensure(rowH + rowH)
            val r = RectF(m, y, m + total, y + rowH + 2f)
            c.drawRoundRect(r, 6f, 6f, navyGradient(r.left, r.top, r.right, r.bottom))
            headers.forEachIndexed { i, h ->
                val p = tp(Color.WHITE, 10.5f, true, if (i in rightAligned) Paint.Align.RIGHT else Paint.Align.CENTER, serif = true)
                val cx = if (i in rightAligned) xs[i] + widths[i] - 7f else xs[i] + widths[i] / 2f
                c.drawText(fitTextTo(h, p, widths[i] - 10f), cx, y + 16f, p)
            }
            y += rowH + 2f
        }
        header()
        val gridTop = y
        var segTop = gridTop
        fun closeGrid() {
            line.color = navy
            line.strokeWidth = 0.8f
            for (i in 1 until xs.size) c.drawLine(xs[i], segTop, xs[i], y, line)
            c.drawLine(m, segTop, m, y, line)
            c.drawLine(m + total, segTop, m + total, y, line)
            c.drawLine(m, y, m + total, y, line)
        }
        rows.forEach { row ->
            if (y + rowH > bottomLimit) {
                closeGrid()
                startPage(false)
                header()
                segTop = y
            }
            row.forEachIndexed { i, cell ->
                if (i >= xs.size) return@forEachIndexed
                val right = i in rightAligned
                val p = tp(ink, 10f, false, if (right) Paint.Align.RIGHT else if (i == 0) Paint.Align.CENTER else Paint.Align.LEFT)
                val tx = when {
                    right -> xs[i] + widths[i] - 7f
                    i == 0 -> xs[i] + widths[i] / 2f
                    else -> xs[i] + 7f
                }
                c.drawText(fitTextTo(cell, p, widths[i] - 12f), tx, y + rowH - 7.5f, p)
            }
            y += rowH
            line.color = Color.parseColor("#9AA5C8")
            line.strokeWidth = 0.6f
            c.drawLine(m, y, m + total, y, line)
        }
        closeGrid()
        y += 14f
    }

    /** Cadre or « Mode de paiement » à gauche, totaux à droite (dernière ligne en or). */
    fun payAndTotals(
        payTitle: String?, payLines: List<String>, totals: List<TotalRow>, grandLabel: String, grandValue: String,
        after: List<TotalRow> = emptyList()
    ) {
        val rowH = 24f
        val blockH = maxOf(if (payTitle != null) 86f else 0f, (totals.size + 1 + after.size) * rowH + 6f)
        ensure(blockH + 8f)
        val leftW = 230f
        if (payTitle != null) {
        val box = RectF(m, y, m + leftW, y + 86f)
        c.drawRoundRect(box, 10f, 10f, goldGradient(box.left, box.top, box.right, box.bottom))
        line.color = Color.parseColor("#B8891A")
        line.strokeWidth = 0.8f
        c.drawRoundRect(box, 10f, 10f, line)
        val title = tp(navy, 12.5f, true, serif = true)
        fill.shader = null
        fill.color = navy
        c.drawRoundRect(RectF(m + 12f, y + 12f, m + 34f, y + 27f), 3f, 3f, fill)
        fill.color = gold
        c.drawRect(m + 12f, y + 16f, m + 34f, y + 19f, fill)
        c.drawText(payTitle, m + 42f, y + 25f, title)
        payLines.take(3).forEachIndexed { i, t ->
            val p = tp(navy, 9.8f, i == 0)
            c.drawText(fitTextTo(t, p, leftW - 24f), m + 14f, y + 45f + i * 14f, p)
        }
        }

        val tx = m + leftW + 18f
        val tw = pw - m - tx
        val labelW = tw * 0.52f
        var yy = y
        fun cell(label: String, value: String, grand: Boolean, danger: Boolean) {
            val r1 = RectF(tx, yy, tx + labelW, yy + rowH)
            val r2 = RectF(tx + labelW, yy, tx + tw, yy + rowH)
            if (grand) {
                c.drawRect(r1, goldGradient(r1.left, r1.top, r2.right, r1.bottom))
                c.drawRect(r2, goldGradient(r1.left, r1.top, r2.right, r1.bottom))
            } else {
                c.drawRect(r1, navyGradient(r1.left, r1.top, r1.right, r1.bottom))
                fill.shader = null
                fill.color = Color.WHITE
                c.drawRect(r2, fill)
            }
            line.color = navy
            line.strokeWidth = 0.9f
            c.drawRect(RectF(tx, yy, tx + tw, yy + rowH), line)
            c.drawLine(tx + labelW, yy, tx + labelW, yy + rowH, line)
            val lp = tp(if (grand) navy else Color.WHITE, if (grand) 11.5f else 10.5f, true, Paint.Align.CENTER, serif = true)
            c.drawText(fitTextTo(label, lp, labelW - 8f), tx + labelW / 2f, yy + 16.5f, lp)
            val vp = tp(if (danger) red else navy, if (grand) 12.5f else 10.5f, grand || danger, Paint.Align.CENTER)
            c.drawText(fitTextTo(value, vp, tw - labelW - 8f), tx + labelW + (tw - labelW) / 2f, yy + 16.5f, vp)
            yy += rowH
        }
        totals.forEach { cell(it.label, it.value, false, it.danger) }
        cell(grandLabel, grandValue, true, false)
        after.forEach { cell(it.label, it.value, false, it.danger) }
        y += blockH + 10f
    }

    fun thanks(text: String) {
        ensure(52f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1B2A7A")
            textSize = 25f
            typeface = Typeface.create("cursive", Typeface.ITALIC)
        }
        c.drawText(fitTextTo(text, p, pw - 2 * m), m + 4f, y + 28f, p)
        line.color = Color.parseColor("#1B2A7A")
        line.strokeWidth = 1.6f
        val w = minOf(p.measureText(text), pw - 2 * m)
        val path = Path()
        path.moveTo(m + 6f, y + 38f)
        path.quadTo(m + w * 0.5f, y + 32f, m + w, y + 40f)
        c.drawPath(path, line)
        y += 54f
    }

    private fun stamp(cx: Float, cy: Float, r: Float) {
        c.save()
        c.rotate(-8f, cx, cy)
        line.color = stampColor
        line.strokeWidth = 2.4f
        c.drawCircle(cx, cy, r, line)
        line.strokeWidth = 0.9f
        c.drawCircle(cx, cy, r - 5f, line)
        c.drawCircle(cx, cy, r - 30f, line)
        val topName = storeName.uppercase()
        val topPath = Path().apply { addArc(RectF(cx - (r - 17f), cy - (r - 17f), cx + (r - 17f), cy + (r - 17f)), 180f, 180f) }
        val arcLen = Math.PI.toFloat() * (r - 17f)
        val topPaint = shrinkToFit(topName, 11f, 6f, arcLen * 0.9f) { tp(stampColor, it, true, Paint.Align.LEFT, serif = true) }
        c.drawTextOnPath(topName, topPath, (arcLen - topPaint.measureText(topName)) / 2f, 0f, topPaint)
        val bottom = "Qualité • Service • Satisfaction"
        val botPath = Path().apply { addArc(RectF(cx - (r - 13f), cy - (r - 13f), cx + (r - 13f), cy + (r - 13f)), 180f, -180f) }
        val botLen = Math.PI.toFloat() * (r - 13f)
        val bp = shrinkToFit(bottom, 7.5f, 5f, botLen * 0.9f) { tp(stampColor, it, true, Paint.Align.LEFT) }
        c.drawTextOnPath(bottom, botPath, (botLen - bp.measureText(bottom)) / 2f, 0f, bp)
        c.drawText(storeName.take(1).uppercase(), cx, cy + 13f, tp(stampColor, 36f, true, Paint.Align.CENTER, serif = true))
        c.drawText("★ ★ ★", cx, cy + 25f, tp(stampColor, 7f, false, Paint.Align.CENTER))
        c.restore()
    }

    /** Signatures : à gauche l'émetteur, au centre le tampon, à droite le client / destinataire. */
    fun signatures(leftTitle: String, leftName: String, rightTitle: String, rightSub: String) {
        ensure(118f)
        val colW = 170f
        val lcx = m + colW / 2f + 4f
        val rcx = pw - m - colW / 2f - 4f
        val tp1 = tp(ink, 12f, true, Paint.Align.CENTER, serif = true)
        c.drawText(fitTextTo(leftTitle, tp1, colW), lcx, y + 14f, tp1)
        c.drawText(fitTextTo(leftName, tp(ink, 10.5f, false, Paint.Align.CENTER), colW), lcx, y + 30f, tp(ink, 10.5f, false, Paint.Align.CENTER))
        c.drawText(fitTextTo(rightTitle, tp1, colW), rcx, y + 14f, tp1)
        c.drawText(fitTextTo(rightSub, tp(ink, 10.5f, false, Paint.Align.CENTER), colW), rcx, y + 30f, tp(ink, 10.5f, false, Paint.Align.CENTER))
        line.color = navy
        line.strokeWidth = 0.9f
        c.drawLine(lcx - colW / 2f, y + 86f, lcx + colW / 2f, y + 86f, line)
        c.drawLine(rcx - colW / 2f, y + 86f, rcx + colW / 2f, y + 86f, line)
        stamp(pw / 2f, y + 52f, 46f)
        y += 106f
    }

    fun finish(out: OutputStream) {
        if (page == null) startPage(false)
        finishPage()
        doc.writeTo(out)
        doc.close()
    }
}
