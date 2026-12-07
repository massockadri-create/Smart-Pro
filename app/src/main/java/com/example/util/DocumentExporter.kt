package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.Code128Writer
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.OpenableColumns
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.example.data.local.*
import java.io.File
import java.io.OutputStream

object DocumentExporter {

    data class ImportedFileInfo(
        val fileName: String,
        val mimeType: String,
        val extension: String,
        val localPath: String,
        val sizeBytes: Long,
        val textPreviewIfText: String?
    )

    private var activePrintWebView: WebView? = null

    fun printHtmlDocument(context: Context, jobName: String, htmlContent: String) {
        val webView = WebView(context)
        activePrintWebView = webView
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                view?.postDelayed({
                    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    if (printManager != null) {
                        val adapter = webView.createPrintDocumentAdapter(jobName)
                        printManager.print(
                            jobName,
                            adapter,
                            PrintAttributes.Builder()
                                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                .build()
                        )
                    }
                }
                                  , 500)
            }
        }
        webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
    }
    
    /** Palette officielle des documents (alignée sur le thème de l'application). */
    private const val C_PRIMARY = "#5B3FD3"
    private const val C_PRIMARY_DARK = "#331D94"
    private const val C_NAVY = "#172554"
    private const val C_GOLD = "#F5C542"
    private const val C_SOFT = "#F5F3FF"
    private const val C_RULE = "#DDD6FE"

    private fun docStyles(): String = """
          * { box-sizing: border-box; }
          body { font-family: sans-serif; color: $C_NAVY; margin: 0; padding: 0; background: #ffffff; }
          .page { max-width: 780px; margin: auto; padding: 0 0 20px 0; }
          .banner { background: linear-gradient(135deg, $C_NAVY, $C_PRIMARY); color: #ffffff; padding: 22px 26px; display: flex; justify-content: space-between; align-items: center; gap: 16px; border-bottom: 5px solid $C_GOLD; }
          .brand-wrap { display: flex; gap: 12px; align-items: center; }
          .brand { font-size: 21px; font-weight: 800; letter-spacing: .5px; }
          .brand-sub { font-size: 12px; color: #E0E7FF; }
          .doc-title { text-align: right; }
          .doc-title .t { font-size: 24px; font-weight: 800; letter-spacing: 1px; }
          .doc-title .n { font-size: 14px; font-weight: 700; color: $C_GOLD; }
          .doc-title .d { font-size: 12px; color: #E0E7FF; }
          .content { padding: 20px 26px 0 26px; }
          .cards { display: flex; gap: 12px; flex-wrap: wrap; margin-bottom: 16px; }
          .card { flex: 1; min-width: 220px; background: $C_SOFT; border: 1px solid $C_RULE; border-radius: 12px; padding: 12px 14px; font-size: 13px; }
          .card .lbl { font-size: 10.5px; font-weight: 800; letter-spacing: 1px; color: $C_PRIMARY; margin-bottom: 6px; }
          .card .big { font-size: 15px; font-weight: 800; color: $C_NAVY; }
          .issuer { background: #FFFBEB; border: 1px solid $C_GOLD; border-left: 6px solid $C_GOLD; }
          .issuer .lbl { color: #92400E; }
          .badge { display: inline-block; padding: 3px 10px; border-radius: 999px; font-size: 11px; font-weight: 800; color: #fff; }
          table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 12.5px; }
          th { background: $C_NAVY; color: #ffffff; padding: 9px 8px; text-align: left; font-size: 11px; letter-spacing: .5px; }
          td { padding: 8px; border-bottom: 1px solid #E5E7EB; vertical-align: middle; }
          tbody tr:nth-child(even) td { background: $C_SOFT; }
          .totals { margin-top: 14px; width: 330px; margin-left: auto; font-size: 13px; }
          .totals td { border: none; padding: 5px 8px; background: transparent !important; }
          .grand td { font-size: 16px; font-weight: 800; color: #ffffff; background: $C_PRIMARY !important; }
          .grand td:first-child { border-radius: 8px 0 0 8px; }
          .grand td:last-child { border-radius: 0 8px 8px 0; }
          .inv-barcode { padding: 10px; border: 1px dashed $C_RULE; border-radius: 10px; display: inline-block; background: #fff; text-align: center; }
          .sign { display: flex; gap: 16px; margin-top: 22px; }
          .sign .box { flex: 1; border: 1px solid $C_RULE; border-radius: 12px; padding: 10px 14px; height: 96px; font-size: 12px; position: relative; }
          .sign .box .who { font-weight: 800; color: $C_NAVY; font-size: 13px; }
          .sign .box .line { position: absolute; left: 14px; right: 14px; bottom: 26px; border-top: 1px solid #94A3B8; }
          .sign .box .cap { position: absolute; left: 14px; bottom: 8px; color: #64748B; font-size: 11px; }
          .footer { margin: 22px 26px 0 26px; text-align: center; font-size: 12px; color: #64748B; border-top: 3px solid $C_GOLD; padding-top: 10px; }
    """.trimIndent()

    private fun statusColorHex(status: String): String = when (status) {
        "PAYEE", "VALIDEE" -> "#059669"
        "PARTIELLE" -> "#D97706"
        "IMPAYEE", "ANNULEE" -> "#DC2626"
        "PROFORMA" -> "#2563EB"
        else -> "#475569"
    }

    fun buildInvoiceHtml(
        settings: StoreSettingsEntity,
        invoice: InvoiceEntity,
        items: List<SaleItemEntity>
    ): String {
        val logoSvg = StructureCatalog.buildStructureLogoSvg(settings.logoKey, 56)
        val invoiceBarcodeSvg = BarcodeSvgHelper.buildCode128Svg(invoice.invoiceNumber, 38)
        val locationLine = listOf(settings.city, settings.location)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        val storeTitle = settings.storeName.ifBlank { "SMART STORE PRO" }
        val issuer = invoice.issuedByName.ifBlank { "—" }

        val rows = if (items.isNotEmpty()) {
            items.joinToString("") { item ->
                val itemCode = item.productInvoiceCode.ifBlank {
                    Formatters.productInvoiceCode(invoice.invoiceNumber, item.categoryName)
                }
                val barcodeValue = item.productBarcode.ifBlank { item.sku.ifBlank { itemCode } }
                val barcodeSvg = BarcodeSvgHelper.buildCode128Svg(barcodeValue, 32)
                """
                <tr>
                  <td>
                    <strong>${escapeHtml(item.productName)}</strong><br/>
                    <small style="color:$C_PRIMARY;font-family:monospace;">Code ligne : ${escapeHtml(itemCode)}</small>
                    ${if (item.categoryName.isNotBlank()) " · <small style=\"color:#475569;\">${escapeHtml(item.categoryName)}</small>" else ""}
                  </td>
                  <td>
                    <div style="background:#ffffff;padding:4px;border:1px solid $C_RULE;border-radius:6px;display:inline-block;">
                      $barcodeSvg
                      <div style="font-family:monospace;font-size:10px;text-align:center;color:$C_NAVY;margin-top:2px;">${escapeHtml(barcodeValue)}</div>
                    </div>
                  </td>
                  <td style="text-align:center;">${item.quantity}</td>
                  <td style="text-align:right;">${Formatters.fcfa(item.unitPrice)}</td>
                  <td style="text-align:right;font-weight:bold;">${Formatters.fcfa(item.lineTotal)}</td>
                </tr>
                """.trimIndent()
            }
        } else {
            val fallbackCode = Formatters.productInvoiceCode(invoice.invoiceNumber, "DIV")
            val barcodeSvg = BarcodeSvgHelper.buildCode128Svg(fallbackCode, 32)
            """
            <tr>
              <td>Prestation / Facturation directe<br/><small style="color:$C_PRIMARY;font-family:monospace;">Code ligne : ${escapeHtml(fallbackCode)}</small></td>
              <td>
                <div style="background:#ffffff;padding:4px;border:1px solid $C_RULE;border-radius:6px;display:inline-block;">
                  $barcodeSvg
                  <div style="font-family:monospace;font-size:10px;text-align:center;color:$C_NAVY;margin-top:2px;">${escapeHtml(fallbackCode)}</div>
                </div>
              </td>
              <td style="text-align:center;">1</td>
              <td style="text-align:right;">${Formatters.fcfa(invoice.subtotalHt)}</td>
              <td style="text-align:right;font-weight:bold;">${Formatters.fcfa(invoice.subtotalHt)}</td>
            </tr>
            """.trimIndent()
        }

        return """
        <!DOCTYPE html>
        <html lang="fr">
        <head>
        <meta charset="utf-8"/>
        <style>${docStyles()}</style>
        </head>
        <body>
         <div class="page">
          <div class="banner">
            <div class="brand-wrap">
              <div style="background:#fff;border-radius:12px;padding:4px;">$logoSvg</div>
              <div>
                <div class="brand">${escapeHtml(storeTitle)}</div>
                ${if (locationLine.isNotBlank()) "<div class=\"brand-sub\" style=\"font-weight:700;\">${escapeHtml(locationLine)}</div>" else ""}
                ${if (settings.address.isNotBlank()) "<div class=\"brand-sub\">${escapeHtml(settings.address)}</div>" else ""}
                <div class="brand-sub">${listOf(settings.phone, settings.email).filter { it.isNotBlank() }.joinToString(" · ") { escapeHtml(it) }}</div>
              </div>
            </div>
            <div class="doc-title">
              <div class="t">${escapeHtml(invoice.invoiceType.uppercase())}</div>
              <div class="n">N° ${escapeHtml(invoice.invoiceNumber)}</div>
              <div class="d">${Formatters.dateTimeWithSeconds(invoice.createdAt)}</div>
            </div>
          </div>
          <div class="content">
          <div class="cards">
            <div class="card">
              <div class="lbl">FACTURÉ À</div>
              <div class="big">${escapeHtml(invoice.customerName)}</div>
              ${if (invoice.customerPhone.isNotBlank()) "Tél : ${escapeHtml(invoice.customerPhone)}<br/>" else ""}
              ${if (invoice.customerAddress.isNotBlank()) "Adresse : ${escapeHtml(invoice.customerAddress)}<br/>" else ""}
              Paiement : <strong>${escapeHtml(invoice.paymentMethod)}</strong>
            </div>
            <div class="card issuer">
              <div class="lbl">ÉMIS PAR</div>
              <div class="big">${escapeHtml(issuer)}</div>
              Le ${Formatters.dateTime(invoice.createdAt)}<br/>
              Statut : <span class="badge" style="background:${statusColorHex(invoice.status)};">${escapeHtml(invoice.status)}</span>
            </div>
          </div>
          <table>
            <thead>
              <tr>
                <th>Désignation & Code Facture-Catégorie</th>
                <th>Code-barres produit</th>
                <th style="text-align:center;">Qté</th>
                <th style="text-align:right;">Prix U.</th>
                <th style="text-align:right;">Total</th>
              </tr>
            </thead>
            <tbody>$rows</tbody>
          </table>
          <div style="display:flex;justify-content:space-between;align-items:flex-end;flex-wrap:wrap;gap:16px;margin-top:10px;">
            <div class="inv-barcode">
              $invoiceBarcodeSvg
              <div style="font-family:monospace;font-size:11px;margin-top:4px;font-weight:bold;">${escapeHtml(invoice.invoiceNumber)}</div>
            </div>
            <table class="totals">
              <tr><td>Sous-total HT :</td><td style="text-align:right;">${Formatters.fcfa(invoice.subtotalHt)}</td></tr>
              <tr><td>Remise :</td><td style="text-align:right;">- ${Formatters.fcfa(invoice.discountAmount)}</td></tr>
              <tr><td>TVA (${Formatters.percent(invoice.taxRate)}) :</td><td style="text-align:right;">${Formatters.fcfa(invoice.taxAmount)}</td></tr>
              <tr class="grand"><td>Total TTC</td><td style="text-align:right;">${Formatters.fcfa(invoice.totalTtc)}</td></tr>
              <tr><td>Montant payé :</td><td style="text-align:right;">${Formatters.fcfa(invoice.amountPaid)}</td></tr>
              <tr><td style="color:#DC2626;font-weight:700;">Reste à payer :</td><td style="text-align:right;color:#DC2626;font-weight:700;">${Formatters.fcfa(invoice.balanceDue)}</td></tr>
            </table>
          </div>
          <div class="sign">
            <div class="box"><div class="who">Émetteur : ${escapeHtml(issuer)}</div><div class="line"></div><div class="cap">Cachet &amp; signature</div></div>
            <div class="box"><div class="who">Client : ${escapeHtml(invoice.customerName)}</div><div class="line"></div><div class="cap">Bon pour accord · signature</div></div>
          </div>
          </div>
          <div class="footer">
            ${escapeHtml(settings.receiptFooter.ifBlank { "Merci pour votre confiance !" })}<br/>
            Document émis par ${escapeHtml(issuer)} · ${escapeHtml(storeTitle)}${if (locationLine.isNotBlank()) " (${escapeHtml(locationLine)})" else ""} · ${escapeHtml(settings.currency)}
          </div>
         </div>
        </body>
        </html>
        """.trimIndent()
    }

    /** Page HTML imprimable pour les rapports, avec l'identité du magasin et le nom de la personne qui l'a généré. */
    fun buildReportHtml(
        settings: StoreSettingsEntity,
        title: String,
        issuedBy: String,
        lines: List<String>
    ): String {
        val storeTitle = settings.storeName.ifBlank { "SMART STORE PRO" }
        val rows = lines.mapIndexed { i, l -> "<tr><td style=\"width:36px;color:#64748B;\">${i + 1}</td><td>${escapeHtml(l)}</td></tr>" }.joinToString("")
        return """
        <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"/><style>${docStyles()}</style></head>
        <body><div class="page">
          <div class="banner">
            <div><div class="brand">${escapeHtml(storeTitle)}</div><div class="brand-sub">${escapeHtml(listOf(settings.city, settings.phone).filter { it.isNotBlank() }.joinToString(" · "))}</div></div>
            <div class="doc-title"><div class="t" style="font-size:18px;">${escapeHtml(title.uppercase())}</div><div class="d">${Formatters.dateTimeWithSeconds(System.currentTimeMillis())}</div></div>
          </div>
          <div class="content">
            <div class="cards"><div class="card issuer"><div class="lbl">GÉNÉRÉ PAR</div><div class="big">${escapeHtml(issuedBy.ifBlank { "—" })}</div>${lines.size} ligne(s)</div></div>
            <table><thead><tr><th>#</th><th>Détail</th></tr></thead><tbody>$rows</tbody></table>
            <div class="sign"><div class="box"><div class="who">Établi par : ${escapeHtml(issuedBy.ifBlank { "—" })}</div><div class="line"></div><div class="cap">Signature</div></div><div class="box"><div class="who">Visa de la direction</div><div class="line"></div><div class="cap">Cachet &amp; signature</div></div></div>
          </div>
          <div class="footer">Document généré par ${escapeHtml(issuedBy.ifBlank { "—" })} · ${escapeHtml(storeTitle)}</div>
        </div></body></html>
        """.trimIndent()
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val n = paint.breakText(text, true, (maxWidth - paint.measureText("…")).coerceAtLeast(1f), null)
        return text.take(n).trimEnd() + "…"
    }

    /** Facture PDF professionnelle : bandeau, cartes client/infos, tableau, totaux, tampon de statut, code-barres. */
    fun writeInvoicePdf(
        outputStream: OutputStream,
        settings: StoreSettingsEntity,
        invoice: InvoiceEntity,
        items: List<SaleItemEntity>,
        changeGiven: Double? = null
    ) {
        val pw = 595f
        val ph = 842f
        val m = 36f
        val primary = Color.parseColor(C_PRIMARY)
        val accent = Color.parseColor(C_GOLD)
        val navy = Color.parseColor(C_NAVY)
        val gray = Color.parseColor("#64748B")
        val soft = Color.parseColor(C_SOFT)
        val rule = Color.parseColor(C_RULE)
        val danger = Color.parseColor("#DC2626")
        fun tp(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = align
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = rule }
        val storeName = settings.storeName.ifBlank { "Ma boutique" }
        val issuer = invoice.issuedByName.ifBlank { "—" }
        val (stLabel, stColor) = when (invoice.status) {
            "PAYEE" -> "PAYÉE" to Color.parseColor("#059669")
            "PARTIELLE" -> "PARTIELLE" to Color.parseColor("#D97706")
            "IMPAYEE" -> "IMPAYÉE" to danger
            "ANNULEE" -> "ANNULÉE" to danger
            "PROFORMA" -> "PROFORMA" to Color.parseColor("#2563EB")
            else -> invoice.status to gray
        }
        val doc = PdfDocument()
        var pageNum = 0
        lateinit var page: PdfDocument.Page
        lateinit var c: Canvas

        fun drawFooter() {
            fill.color = accent
            c.drawRect(m, ph - 52f, pw - m, ph - 51f, fill)
            val msg = tp(navy, 9.5f, true, Paint.Align.CENTER)
            c.drawText(fitText(settings.receiptFooter.ifBlank { "Merci pour votre confiance !" }, msg, pw - 2 * m), pw / 2, ph - 36f, msg)
            val small = tp(gray, 8f, false, Paint.Align.CENTER)
            c.drawText("Généré le ${Formatters.dateTimeWithSeconds(System.currentTimeMillis())} · Émis par $issuer · Page $pageNum", pw / 2, ph - 22f, small)
        }

        fun startPage(full: Boolean): Float {
            if (pageNum > 0) { drawFooter(); doc.finishPage(page) }
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pw.toInt(), ph.toInt(), pageNum).create())
            c = page.canvas
            val h = if (full) 118f else 54f
            fill.color = primary
            c.drawRect(0f, 0f, pw, h, fill)
            fill.color = accent
            c.drawRect(0f, h, pw, h + 5f, fill)
            if (full) {
                val white = tp(Color.WHITE, 22f, true)
                c.drawText(fitText(storeName.uppercase(), white, 320f), m, 44f, white)
                val sub = tp(Color.parseColor("#E0E7FF"), 9.5f)
                val info = listOf(
                    "${settings.city}${if (settings.location.isNotBlank()) " · ${settings.location}" else ""}",
                    settings.address,
                    listOf(settings.phone, settings.email).filter { it.isNotBlank() }.joinToString(" · ")
                ).filter { it.isNotBlank() }
                info.take(3).forEachIndexed { i, t -> c.drawText(fitText(t, sub, 320f), m, 66f + i * 15f, sub) }
                c.drawText(invoice.invoiceType.uppercase(), pw - m, 46f, tp(Color.WHITE, 26f, true, Paint.Align.RIGHT))
                c.drawText("N° ${invoice.invoiceNumber}", pw - m, 70f, tp(Color.WHITE, 13f, true, Paint.Align.RIGHT))
                c.drawText(Formatters.dateTime(invoice.createdAt), pw - m, 88f, tp(Color.parseColor("#E0E7FF"), 10f, false, Paint.Align.RIGHT))
                c.drawText(fitText("Émis par : $issuer", tp(accent, 10.5f, true, Paint.Align.RIGHT), 230f), pw - m, 106f, tp(accent, 10.5f, true, Paint.Align.RIGHT))
            } else {
                val w14 = tp(Color.WHITE, 14f, true)
                c.drawText(fitText(storeName.uppercase(), w14, 300f), m, 34f, w14)
                c.drawText("${invoice.invoiceType} N° ${invoice.invoiceNumber}", pw - m, 34f, tp(Color.WHITE, 12f, true, Paint.Align.RIGHT))
            }
            return h + 24f
        }

        fun tableHeader(y: Float): Float {
            fill.color = navy
            c.drawRoundRect(RectF(m, y, pw - m, y + 24f), 6f, 6f, fill)
            val hl = tp(Color.WHITE, 8.5f, true)
            val hr = tp(Color.WHITE, 8.5f, true, Paint.Align.RIGHT)
            c.drawText("RÉF.", m + 10f, y + 16f, hl)
            c.drawText("DÉSIGNATION", m + 78f, y + 16f, hl)
            c.drawText("QTÉ", 372f, y + 16f, hr)
            c.drawText("PRIX UNIT.", 462f, y + 16f, hr)
            c.drawText("TOTAL", pw - m - 10f, y + 16f, hr)
            return y + 28f
        }

        var y = startPage(true)
        val cw = (pw - 2 * m - 12f) / 2f
        val x2 = m + cw + 12f
        for (x in listOf(m, x2)) {
            fill.color = soft
            c.drawRoundRect(RectF(x, y, x + cw, y + 84f), 10f, 10f, fill)
            c.drawRoundRect(RectF(x, y, x + cw, y + 84f), 10f, 10f, border)
        }
        fill.color = accent
        c.drawRoundRect(RectF(x2, y + 10f, x2 + 4f, y + 74f), 2f, 2f, fill)
        c.drawText("FACTURÉ À", m + 12f, y + 18f, tp(primary, 8.5f, true))
        val nameP = tp(navy, 12f, true)
        c.drawText(fitText(invoice.customerName.ifBlank { "Client Comptant" }, nameP, cw - 24f), m + 12f, y + 38f, nameP)
        val grayP = tp(gray, 9f)
        listOf(invoice.customerPhone, invoice.customerAddress).filter { it.isNotBlank() }.take(2).forEachIndexed { i, t ->
            c.drawText(fitText(t, grayP, cw - 24f), m + 12f, y + 54f + i * 14f, grayP)
        }
        c.drawText("INFORMATIONS", x2 + 12f, y + 18f, tp(primary, 8.5f, true))
        val valP = tp(navy, 9.5f, true, Paint.Align.RIGHT)
        listOf("Émis par" to issuer, "Paiement" to invoice.paymentMethod, "Statut" to stLabel).forEachIndexed { i, (k, v) ->
            c.drawText(k, x2 + 12f, y + 38f + i * 16f, tp(gray, 9.5f))
            c.drawText(fitText(v, valP, cw - 100f), x2 + cw - 12f, y + 38f + i * 16f, valP)
        }

        y += 84f + 20f
        y = tableHeader(y)
        if (items.isEmpty()) {
            fill.color = soft
            c.drawRect(m, y, pw - m, y + 30f, fill)
            c.drawText("Prestation directe", m + 78f, y + 19f, tp(navy, 10f, true))
            c.drawText(Formatters.fcfa(invoice.subtotalHt), pw - m - 10f, y + 19f, tp(navy, 10f, true, Paint.Align.RIGHT))
            y += 30f
        }
        items.forEachIndexed { idx, item ->
            if (y + 34f > ph - 70f) { y = startPage(false); y = tableHeader(y) }
            if (idx % 2 == 0) {
                fill.color = soft
                c.drawRect(m, y, pw - m, y + 34f, fill)
            }
            val code = item.productInvoiceCode.ifBlank { Formatters.productInvoiceCode(invoice.invoiceNumber, item.categoryName) }
            val cb = item.productBarcode.ifBlank { item.sku }
            val g8 = tp(gray, 8f)
            val bold10 = tp(navy, 10f, true)
            val right10 = tp(navy, 10f, false, Paint.Align.RIGHT)
            c.drawText(fitText(code, g8, 62f), m + 10f, y + 14f, g8)
            c.drawText(fitText(item.productName, bold10, 226f), m + 78f, y + 14f, bold10)
            if (cb.isNotBlank()) c.drawText(fitText("CB : $cb", g8, 226f), m + 78f, y + 27f, g8)
            c.drawText(item.quantity.toString(), 372f, y + 19f, right10)
            c.drawText(fitText(Formatters.fcfa(item.unitPrice), right10, 84f), 462f, y + 19f, right10)
            c.drawText(Formatters.fcfa(item.lineTotal), pw - m - 10f, y + 19f, tp(navy, 10f, true, Paint.Align.RIGHT))
            y += 34f
        }

        if (y + 200f > ph - 160f) y = startPage(false)
        val tx = 330f
        var ry = y + 18f
        listOf(
            "Sous-total HT" to Formatters.fcfa(invoice.subtotalHt),
            "Remise" to Formatters.fcfa(invoice.discountAmount),
            "TVA (${Formatters.percent(invoice.taxRate)})" to Formatters.fcfa(invoice.taxAmount)
        ).forEach { (k, v) ->
            c.drawText(k, tx, ry + 12f, tp(gray, 10f))
            c.drawText(v, pw - m, ry + 12f, tp(navy, 10f, true, Paint.Align.RIGHT))
            fill.color = rule
            c.drawRect(tx, ry + 20f, pw - m, ry + 21f, fill)
            ry += 24f
        }
        fill.color = primary
        c.drawRoundRect(RectF(tx, ry + 4f, pw - m, ry + 40f), 8f, 8f, fill)
        c.drawText("TOTAL TTC", tx + 12f, ry + 27f, tp(Color.WHITE, 11f, true))
        c.drawText(Formatters.fcfa(invoice.totalTtc), pw - m - 12f, ry + 28f, tp(Color.WHITE, 14f, true, Paint.Align.RIGHT))
        ry += 58f
        c.drawText("Montant payé", tx, ry + 4f, tp(gray, 10f))
        c.drawText(Formatters.fcfa(invoice.amountPaid), pw - m, ry + 4f, tp(navy, 10f, true, Paint.Align.RIGHT))
        ry += 20f
        if (invoice.balanceDue > 0.0) {
            c.drawText("Reste à payer", tx, ry + 4f, tp(danger, 10f, true))
            c.drawText(Formatters.fcfa(invoice.balanceDue), pw - m, ry + 4f, tp(danger, 10f, true, Paint.Align.RIGHT))
        } else if (changeGiven != null) {
            c.drawText("Monnaie rendue", tx, ry + 4f, tp(gray, 10f))
            c.drawText(Formatters.fcfa(changeGiven), pw - m, ry + 4f, tp(navy, 10f, true, Paint.Align.RIGHT))
        }

        // Tampon de statut
        val cx = m + 120f
        val cy = y + 78f
        c.save()
        c.rotate(-10f, cx, cy)
        val stampBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = stColor }
        c.drawRoundRect(RectF(cx - 70f, cy - 22f, cx + 70f, cy + 22f), 9f, 9f, stampBorder)
        c.drawText(stLabel, cx, cy + 8f, tp(stColor, 22f, true, Paint.Align.CENTER))
        c.restore()

        // Code-barres de la facture + zone de signature
        val by = ph - 150f
        fill.color = Color.WHITE
        c.drawRoundRect(RectF(m, by, m + 250f, by + 84f), 10f, 10f, fill)
        c.drawRoundRect(RectF(m, by, m + 250f, by + 84f), 10f, 10f, border)
        c.drawText("CODE-BARRES FACTURE", m + 14f, by + 14f, tp(primary, 8f, true))
        val matrix = runCatching { Code128Writer().encode(invoice.invoiceNumber, BarcodeFormat.CODE_128, 0, 1) }.getOrNull()
        if (matrix != null) {
            val n = matrix.width
            val bw = minOf(1.8f, 222f / n)
            val x0 = m + 14f + (222f - bw * n) / 2f
            fill.color = navy
            for (i in 0 until n) {
                if (matrix[i, 0]) c.drawRect(x0 + i * bw, by + 20f, x0 + (i + 1) * bw + 0.2f, by + 58f, fill)
            }
        }
        c.drawText(invoice.invoiceNumber, m + 125f, by + 74f, tp(navy, 10f, true, Paint.Align.CENTER))
        c.drawRoundRect(RectF(tx, by, pw - m, by + 84f), 10f, 10f, border)
        c.drawText("ÉMIS PAR", tx + 12f, by + 14f, tp(primary, 8f, true))
        val signName = tp(navy, 11f, true)
        c.drawText(fitText(issuer, signName, pw - m - tx - 24f), tx + 12f, by + 30f, signName)
        fill.color = rule
        c.drawRect(tx + 12f, by + 62f, pw - m - 12f, by + 63f, fill)
        c.drawText("Cachet & signature", tx + 12f, by + 76f, tp(gray, 8f))

        drawFooter()
        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    /** Fiche de paie PDF : identité employeur / employé, détail des gains et retenues, net à payer, signatures. */
    fun writePayslipPdf(
        outputStream: OutputStream,
        settings: StoreSettingsEntity,
        slip: PayslipEntity,
        employee: UserEntity?
    ) {
        val pw = 595f
        val ph = 842f
        val m = 36f
        val primary = Color.parseColor(C_PRIMARY)
        val gold = Color.parseColor(C_GOLD)
        val navy = Color.parseColor(C_NAVY)
        val gray = Color.parseColor("#64748B")
        val soft = Color.parseColor(C_SOFT)
        val rule = Color.parseColor(C_RULE)
        val green = Color.parseColor("#059669")
        val red = Color.parseColor("#DC2626")
        fun tp(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = align
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = rule }
        val storeName = settings.storeName.ifBlank { "Ma boutique" }
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pw.toInt(), ph.toInt(), 1).create())
        val c = page.canvas

        fill.color = navy
        c.drawRect(0f, 0f, pw, 118f, fill)
        fill.color = gold
        c.drawRect(0f, 118f, pw, 123f, fill)
        val white = tp(Color.WHITE, 22f, true)
        c.drawText(fitText(storeName.uppercase(), white, 300f), m, 44f, white)
        val sub = tp(Color.parseColor("#E0E7FF"), 9.5f)
        listOf(
            listOf(settings.city, settings.location).filter { it.isNotBlank() }.joinToString(" · "),
            settings.address,
            listOf(settings.phone, settings.email).filter { it.isNotBlank() }.joinToString(" · ")
        ).filter { it.isNotBlank() }.take(3).forEachIndexed { i, t -> c.drawText(fitText(t, sub, 300f), m, 66f + i * 15f, sub) }
        c.drawText("FICHE DE PAIE", pw - m, 46f, tp(Color.WHITE, 24f, true, Paint.Align.RIGHT))
        c.drawText("N° ${slip.payslipNumber}", pw - m, 70f, tp(gold, 13f, true, Paint.Align.RIGHT))
        c.drawText(HrCalculator.periodLabel(slip.periodKey), pw - m, 90f, tp(Color.parseColor("#E0E7FF"), 11f, true, Paint.Align.RIGHT))
        c.drawText("Payé par : ${slip.paidByName}", pw - m, 108f, tp(gold, 10.5f, true, Paint.Align.RIGHT))

        var y = 148f
        val cw = (pw - 2 * m - 12f) / 2f
        val x2 = m + cw + 12f
        for (x in listOf(m, x2)) {
            fill.color = soft
            c.drawRoundRect(RectF(x, y, x + cw, y + 92f), 10f, 10f, fill)
            c.drawRoundRect(RectF(x, y, x + cw, y + 92f), 10f, 10f, border)
        }
        c.drawText("EMPLOYÉ(E)", m + 12f, y + 18f, tp(primary, 8.5f, true))
        val nameP = tp(navy, 13f, true)
        c.drawText(fitText(slip.userName, nameP, cw - 24f), m + 12f, y + 38f, nameP)
        val grayP = tp(gray, 9.5f)
        listOfNotNull(
            slip.positionTitle.ifBlank { null },
            employee?.phone?.ifBlank { null },
            employee?.let { "Embauché(e) le ${Formatters.date(it.hiredAt)}" }
        ).take(3).forEachIndexed { i, t -> c.drawText(fitText(t, grayP, cw - 24f), m + 12f, y + 56f + i * 14f, grayP) }
        c.drawText("PAIEMENT", x2 + 12f, y + 18f, tp(primary, 8.5f, true))
        val valP = tp(navy, 9.5f, true, Paint.Align.RIGHT)
        listOf(
            "Période" to HrCalculator.periodLabel(slip.periodKey),
            "Mode" to slip.paymentMethod,
            "Date" to Formatters.dateTime(slip.paidAt),
            "Absences" to "${slip.absentDays} jour(s)"
        ).forEachIndexed { i, (k, v) ->
            c.drawText(k, x2 + 12f, y + 38f + i * 14f, tp(gray, 9.5f))
            c.drawText(fitText(v, valP, cw - 90f), x2 + cw - 12f, y + 38f + i * 14f, valP)
        }

        y += 92f + 22f
        fill.color = navy
        c.drawRoundRect(RectF(m, y, pw - m, y + 24f), 6f, 6f, fill)
        c.drawText("DÉSIGNATION", m + 10f, y + 16f, tp(Color.WHITE, 8.5f, true))
        c.drawText("GAINS", 400f, y + 16f, tp(Color.WHITE, 8.5f, true, Paint.Align.RIGHT))
        c.drawText("RETENUES", pw - m - 10f, y + 16f, tp(Color.WHITE, 8.5f, true, Paint.Align.RIGHT))
        y += 28f
        data class Line(val label: String, val gain: Double, val cut: Double)
        val lines = buildList {
            add(Line("Salaire de base", slip.baseSalary, 0.0))
            if (slip.bonuses > 0.0) add(Line("Primes", slip.bonuses, 0.0))
            if (slip.absenceDeduction > 0.0) add(Line("Absences non justifiées (${slip.absentDays} j)", 0.0, slip.absenceDeduction))
            if (slip.advances > 0.0) add(Line("Avances sur salaire", 0.0, slip.advances))
            if (slip.deductions > 0.0) add(Line("Retenues / sanctions", 0.0, slip.deductions))
        }
        lines.forEachIndexed { i, ln ->
            if (i % 2 == 0) {
                fill.color = soft
                c.drawRect(m, y, pw - m, y + 28f, fill)
            }
            c.drawText(fitText(ln.label, tp(navy, 10.5f, true), 260f), m + 10f, y + 18f, tp(navy, 10.5f, true))
            if (ln.gain > 0.0) c.drawText(Formatters.fcfa(ln.gain), 400f, y + 18f, tp(green, 10.5f, true, Paint.Align.RIGHT))
            if (ln.cut > 0.0) c.drawText("- ${Formatters.fcfa(ln.cut)}", pw - m - 10f, y + 18f, tp(red, 10.5f, true, Paint.Align.RIGHT))
            y += 28f
        }

        y += 14f
        fill.color = primary
        c.drawRoundRect(RectF(m + 200f, y, pw - m, y + 46f), 10f, 10f, fill)
        c.drawText("NET À PAYER", m + 216f, y + 29f, tp(Color.WHITE, 12f, true))
        c.drawText(Formatters.fcfa(slip.netPay), pw - m - 16f, y + 30f, tp(gold, 17f, true, Paint.Align.RIGHT))

        val by = ph - 170f
        c.drawRoundRect(RectF(m, by, m + 240f, by + 92f), 10f, 10f, border)
        c.drawRoundRect(RectF(pw - m - 240f, by, pw - m, by + 92f), 10f, 10f, border)
        c.drawText("L'EMPLOYEUR · PAYÉ PAR", m + 12f, by + 14f, tp(primary, 8f, true))
        c.drawText(fitText(slip.paidByName, tp(navy, 11f, true), 216f), m + 12f, by + 32f, tp(navy, 11f, true))
        c.drawText("Cachet & signature", m + 12f, by + 84f, tp(gray, 8f))
        c.drawText("L'EMPLOYÉ(E) · REÇU LE MONTANT CI-DESSUS", pw - m - 228f, by + 14f, tp(primary, 8f, true))
        c.drawText(fitText(slip.userName, tp(navy, 11f, true), 216f), pw - m - 228f, by + 32f, tp(navy, 11f, true))
        c.drawText("Signature", pw - m - 228f, by + 84f, tp(gray, 8f))
        fill.color = gold
        c.drawRect(m, ph - 52f, pw - m, ph - 51f, fill)
        val msg = tp(navy, 9.5f, true, Paint.Align.CENTER)
        c.drawText("Document confidentiel · à conserver par l'employé(e)", pw / 2, ph - 36f, msg)
        c.drawText("Généré le ${Formatters.dateTimeWithSeconds(System.currentTimeMillis())} · ${slip.paidByName}", pw / 2, ph - 22f, tp(gray, 8f, false, Paint.Align.CENTER))

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    fun writePdfReport(
        outputStream: OutputStream,
        title: String,
        subtitle: String,
        lines: List<String>,
        storeName: String = "SMART STORE PRO",
        issuedBy: String = ""
    ) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor(C_PRIMARY)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 11f
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        fun drawHeader(c: android.graphics.Canvas) {
            val band = Paint().apply { color = Color.parseColor(C_NAVY) }
            val strip = Paint().apply { color = Color.parseColor(C_GOLD) }
            c.drawRect(0f, 0f, pageWidth.toFloat(), 74f, band)
            c.drawRect(0f, 74f, pageWidth.toFloat(), 79f, strip)
            val white = Paint(titlePaint).apply { color = Color.WHITE }
            val light = Paint(subPaint).apply { color = Color.parseColor("#E0E7FF") }
            val gold = Paint(subPaint).apply { color = Color.parseColor(C_GOLD); textAlign = Paint.Align.RIGHT; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            c.drawText("${storeName.uppercase()} — $title".take(58), 36f, 34f, white)
            c.drawText(subtitle, 36f, 56f, light)
            if (issuedBy.isNotBlank()) c.drawText("Généré par : ${issuedBy.take(32)}", pageWidth - 36f, 56f, gold)
        }

        drawHeader(canvas)
        var y = 96f
        for (line in lines) {
            if (y > pageHeight - 48f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas)
                y = 96f
            }
            canvas.drawText(line.take(92), 36f, y, bodyPaint)
            y += 16f
        }
        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    fun writeCsvBytes(outputStream: OutputStream, header: List<String>, rows: List<List<String>>) {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(header.joinToString(";") { csvEscape(it) }).append("\n")
        for (row in rows) {
            sb.append(row.joinToString(";") { csvEscape(it) }).append("\n")
        }
        outputStream.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    fun copyUriToInternalDocuments(context: Context, uri: Uri): ImportedFileInfo {
        val cr = context.contentResolver
        val mimeType = cr.getType(uri) ?: "application/octet-stream"
        var displayName = "document_${System.currentTimeMillis()}"
        cr.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                displayName = cursor.getString(idx) ?: displayName
            }
        }
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        val ext = safeName.substringAfterLast('.', "").lowercase()
        val dir = File(context.filesDir, "documents").apply { mkdirs() }
        val target = File(dir, "${System.currentTimeMillis()}_$safeName")

        cr.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Impossible de lire le fichier sélectionné")

        val textPreview = if (ext in setOf("csv", "txt", "json", "tsv", "html", "xml", "log") || mimeType.startsWith("text/")) {
            target.readText(Charsets.UTF_8)
        } else {
            null
        }

        return ImportedFileInfo(
            fileName = displayName,
            mimeType = mimeType,
            extension = ext.ifBlank { "bin" },
            localPath = target.absolutePath,
            sizeBytes = target.length(),
            textPreviewIfText = textPreview
        )
    }

    fun saveInternalDocument(
        context: Context,
        fileName: String,
        bytes: ByteArray
    ): File {
        val dir = File(context.filesDir, "documents").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        val file = File(dir, safeName)
        file.writeBytes(bytes)
        return file
    }

    fun openDocumentIntent(context: Context, filePath: String, mimeType: String): Intent? {
        val file = File(filePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun shareDocumentIntent(context: Context, filePath: String, mimeType: String, title: String): Intent? {
        val file = File(filePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            title
        )
    }

    private fun csvEscape(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(';') || cleaned.contains('"') || cleaned.contains(',')) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
