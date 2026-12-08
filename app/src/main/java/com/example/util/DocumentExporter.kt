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
    
    // ------------------------------------------------------------------------------------------
    // Documents à la charte « bleu nuit & or » : même structure en HTML (impression) et en PDF.
    // ------------------------------------------------------------------------------------------

    private data class InvoiceDoc(
        val infoLeft: List<Pair<String, String>>,
        val infoRight: List<Pair<String, String>>,
        val number: String,
        val boxLeft: List<Pair<String, String>>,
        val boxRight: List<Pair<String, String>>,
        val rows: List<List<String>>,
        val payLines: List<String>,
        val totals: List<TotalRow>,
        val grand: String,
        val after: List<TotalRow>,
        val thanks: String,
        val issuer: String,
        val qr: String
    )

    private val INVOICE_HEADERS = listOf("N°", "Désignation", "Quantité", "Prix Unitaire", "Montant")
    private val INVOICE_WEIGHTS = listOf(7f, 41f, 13f, 20f, 19f)

    private fun contactRows(settings: StoreSettingsEntity): List<Pair<String, String>> = buildList {
        add("Pays" to BrandText.country())
        if (settings.city.isNotBlank()) add("Ville" to settings.city)
        if (settings.phone.isNotBlank()) add("" to settings.phone)
        if (settings.email.isNotBlank()) add("" to settings.email)
    }

    private fun statusLabel(status: String): String = when (status) {
        "PAYEE" -> "Payée"
        "PARTIELLE" -> "Partielle"
        "IMPAYEE" -> "Impayée"
        "ANNULEE" -> "Annulée"
        "PROFORMA" -> "Proforma"
        else -> status
    }

    private fun invoiceDoc(
        settings: StoreSettingsEntity,
        invoice: InvoiceEntity,
        items: List<SaleItemEntity>,
        changeGiven: Double?
    ): InvoiceDoc {
        val storeName = Brand.storeName(settings)
        val issuer = invoice.issuedByName.ifBlank { "—" }
        val rows = if (items.isNotEmpty()) {
            items.mapIndexed { i, it ->
                listOf("${i + 1}", it.productName, it.quantity.toString(), Formatters.fcfa(it.unitPrice), Formatters.fcfa(it.lineTotal))
            }
        } else {
            listOf(listOf("1", "Prestation / Facturation directe", "1", Formatters.fcfa(invoice.subtotalHt), Formatters.fcfa(invoice.subtotalHt)))
        }
        val methods = settings.enabledPaymentMethods.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(4)
        val payLines = buildList {
            add(invoice.paymentMethod.ifBlank { "—" })
            if (methods.isNotEmpty()) add("Acceptés : " + methods.joinToString(" | "))
        }
        val totals = buildList {
            add(TotalRow("Sous-total", Formatters.fcfa(invoice.subtotalHt)))
            if (invoice.discountAmount > 0.0) {
                val pct = if (invoice.subtotalHt > 0.0) " (${Formatters.percent(invoice.discountAmount / invoice.subtotalHt * 100.0)})" else ""
                add(TotalRow("Remise$pct", Formatters.fcfa(invoice.discountAmount)))
            }
            if (invoice.taxAmount > 0.0) add(TotalRow("TVA (${Formatters.percent(invoice.taxRate)})", Formatters.fcfa(invoice.taxAmount)))
        }
        val after = buildList {
            add(TotalRow("Montant payé", Formatters.fcfa(invoice.amountPaid)))
            if (invoice.balanceDue > 0.0) add(TotalRow("Reste à payer", Formatters.fcfa(invoice.balanceDue), danger = true))
            else if (changeGiven != null && changeGiven > 0.0) add(TotalRow("Monnaie rendue", Formatters.fcfa(changeGiven)))
        }
        val number = "N° ${invoice.invoiceNumber}"
        return InvoiceDoc(
            infoLeft = listOf("Structure" to storeName, "Facturé par" to issuer, "Lieu" to Brand.place(settings)),
            infoRight = contactRows(settings),
            number = number,
            boxLeft = buildList {
                add("Nom" to invoice.customerName.ifBlank { "Client Comptant" })
                if (invoice.customerPhone.isNotBlank()) add("Téléphone" to invoice.customerPhone)
                if (invoice.customerAddress.isNotBlank()) add("Adresse" to invoice.customerAddress)
            },
            boxRight = listOf(
                "Date" to Brand.dateOnly(invoice.createdAt),
                "Heure" to Brand.timeOnly(invoice.createdAt),
                "Statut" to statusLabel(invoice.status)
            ),
            rows = rows,
            payLines = payLines,
            totals = totals,
            grand = Formatters.fcfa(invoice.totalTtc),
            after = after,
            thanks = settings.receiptFooter.ifBlank { "Merci pour votre confiance !" },
            issuer = issuer,
            qr = "$storeName | ${invoice.invoiceType} $number | ${Formatters.fcfa(invoice.totalTtc)} | ${Brand.dateOnly(invoice.createdAt)}"
        )
    }

    fun buildInvoiceHtml(
        settings: StoreSettingsEntity,
        invoice: InvoiceEntity,
        items: List<SaleItemEntity>
    ): String {
        val d = invoiceDoc(settings, invoice, items, null)
        return BrandedHtml.document(
            settings = settings, issuedBy = d.issuer, qrText = d.qr,
            infoLeft = d.infoLeft, infoRight = d.infoRight,
            title = invoice.invoiceType.uppercase(), number = d.number,
            leftBoxTitle = "Informations du Client", leftBox = d.boxLeft,
            rightBoxTitle = "Date et Heure", rightBox = d.boxRight,
            headers = INVOICE_HEADERS, rightCols = setOf(2, 3, 4), rows = d.rows,
            payTitle = "Mode de paiement", payLines = d.payLines,
            totals = d.totals, grandLabel = "TOTAL À PAYER", grandValue = d.grand,
            thanks = d.thanks,
            leftSignTitle = "Signature du Facturant", leftSignName = d.issuer,
            rightSignTitle = "Signature du Client", rightSignSub = "Bon pour accord",
            footerText = null,
            weights = INVOICE_WEIGHTS.map { it.toInt() },
            after = d.after
        )
    }

    /** Facture PDF A4 : bandeau, identité, titre en pastille, cadres client / date, tableau, totaux, tampon, signatures, QR. */
    fun writeInvoicePdf(
        outputStream: OutputStream,
        settings: StoreSettingsEntity,
        invoice: InvoiceEntity,
        items: List<SaleItemEntity>,
        changeGiven: Double? = null
    ) {
        val d = invoiceDoc(settings, invoice, items, changeGiven)
        val pdf = BrandedPdf(settings, d.issuer, d.qr)
        pdf.begin()
        pdf.infoRows(d.infoLeft, d.infoRight)
        pdf.titlePill(invoice.invoiceType.uppercase(), d.number)
        pdf.infoBoxes("Informations du Client", d.boxLeft, "Date et Heure", d.boxRight)
        pdf.table(INVOICE_HEADERS, INVOICE_WEIGHTS, setOf(2, 3, 4), d.rows)
        pdf.payAndTotals("Mode de paiement", d.payLines, d.totals, "TOTAL À PAYER", d.grand, d.after)
        pdf.thanks(d.thanks)
        pdf.signatures("Signature du Facturant", d.issuer, "Signature du Client", "Bon pour accord")
        pdf.finish(outputStream)
    }

    private val PAYSLIP_HEADERS = listOf("N°", "Désignation", "Gains", "Retenues")
    private val PAYSLIP_WEIGHTS = listOf(8f, 52f, 20f, 20f)

    /** Fiche de paie PDF A4 à la même charte que les factures. */
    fun writePayslipPdf(
        outputStream: OutputStream,
        settings: StoreSettingsEntity,
        slip: PayslipEntity,
        employee: UserEntity?
    ) {
        val storeName = Brand.storeName(settings)
        val gains = slip.baseSalary + slip.bonuses
        val cuts = slip.absenceDeduction + slip.advances + slip.deductions
        val rows = buildList {
            add(listOf("Salaire de base", Formatters.fcfa(slip.baseSalary), "—"))
            if (slip.bonuses > 0.0) add(listOf("Primes", Formatters.fcfa(slip.bonuses), "—"))
            if (slip.absenceDeduction > 0.0) add(listOf("Absences non justifiées (${slip.absentDays} j)", "—", Formatters.fcfa(slip.absenceDeduction)))
            if (slip.advances > 0.0) add(listOf("Avances sur salaire", "—", Formatters.fcfa(slip.advances)))
            if (slip.deductions > 0.0) add(listOf("Retenues / sanctions", "—", Formatters.fcfa(slip.deductions)))
        }.mapIndexed { i, r -> listOf("${i + 1}") + r }
        val pdf = BrandedPdf(
            settings, slip.paidByName.ifBlank { "—" }, "$storeName | Fiche de paie ${slip.payslipNumber} | ${slip.userName} | ${Formatters.fcfa(slip.netPay)}",
            footerText = "Document confidentiel · à conserver par l'employé(e)"
        )
        pdf.begin()
        pdf.infoRows(
            listOf("Structure" to storeName, "Payé par" to slip.paidByName.ifBlank { "—" }, "Lieu" to Brand.place(settings)),
            contactRows(settings)
        )
        pdf.titlePill("FICHE DE PAIE", "N° ${slip.payslipNumber}")
        pdf.infoBoxes(
            "Informations de l'employé(e)",
            listOfNotNull(
                "Nom" to slip.userName,
                slip.positionTitle.ifBlank { null }?.let { "Poste" to it },
                employee?.phone?.ifBlank { null }?.let { "Téléphone" to it },
                employee?.let { "Embauché(e) le" to Formatters.date(it.hiredAt) }
            ),
            "Période et Paiement",
            listOf(
                "Période" to HrCalculator.periodLabel(slip.periodKey),
                "Date" to Brand.dateOnly(slip.paidAt),
                "Heure" to Brand.timeOnly(slip.paidAt),
                "Absences" to "${slip.absentDays} jour(s)"
            )
        )
        pdf.table(PAYSLIP_HEADERS, PAYSLIP_WEIGHTS, setOf(2, 3), rows)
        pdf.payAndTotals(
            "Mode de paiement",
            listOf(slip.paymentMethod.ifBlank { "—" }, "Payé par ${slip.paidByName.ifBlank { "—" }}"),
            listOf(TotalRow("Total des gains", Formatters.fcfa(gains)), TotalRow("Total des retenues", "- " + Formatters.fcfa(cuts))),
            "NET À PAYER", Formatters.fcfa(slip.netPay)
        )
        pdf.thanks("Merci pour votre engagement !")
        pdf.signatures("Signature de l'Employeur", slip.paidByName.ifBlank { "—" }, "Signature de l'Employé(e)", slip.userName)
        pdf.finish(outputStream)
    }

    private fun reportColumns(headers: List<String>?): List<String> = headers?.takeIf { it.isNotEmpty() } ?: listOf("Détail")

    /** Découpe chaque ligne « a | b | c » selon le nombre de colonnes (le surplus est regroupé dans la dernière). */
    private fun reportRows(lines: List<String>, cols: Int): List<List<String>> = lines.mapIndexed { i, line ->
        val parts = line.split(" | ").map { it.trim() }
        val fixed = when {
            cols <= 1 -> listOf(line)
            parts.size > cols -> parts.take(cols - 1) + parts.drop(cols - 1).joinToString(" | ")
            else -> parts + List(cols - parts.size) { "" }
        }
        listOf("${i + 1}") + fixed
    }

    private fun reportWeights(cols: Int): List<Float> =
        if (cols <= 1) listOf(7f, 93f) else listOf(6f) + List(cols) { 94f / cols }

    private fun reportNumber(): String = "RAP-" + java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.FRANCE).format(java.util.Date())

    /** Page HTML imprimable des rapports (ventes, stock, inventaires, dépenses…), à la charte des factures. */
    fun buildReportHtml(
        settings: StoreSettingsEntity,
        title: String,
        issuedBy: String,
        lines: List<String>,
        headers: List<String>? = null
    ): String {
        val storeName = Brand.storeName(settings)
        val cols = reportColumns(headers)
        val now = System.currentTimeMillis()
        val weights = reportWeights(cols.size)
        return BrandedHtml.document(
            settings = settings, issuedBy = issuedBy,
            qrText = "$storeName | $title | ${Brand.dateOnly(now)} | ${lines.size} lignes",
            infoLeft = listOf("Structure" to storeName, "Établi par" to issuedBy.ifBlank { "—" }, "Lieu" to Brand.place(settings)),
            infoRight = contactRows(settings),
            title = title, number = "N° ${reportNumber()}",
            leftBoxTitle = "Informations du rapport",
            leftBox = listOf("Rapport" to title, "Généré par" to issuedBy.ifBlank { "—" }, "Nombre de lignes" to lines.size.toString()),
            rightBoxTitle = "Date et Heure",
            rightBox = listOf("Date" to Brand.dateOnly(now), "Heure" to Brand.timeOnly(now)),
            headers = listOf("N°") + cols, rightCols = emptySet(), rows = reportRows(lines, cols.size),
            payTitle = null, payLines = emptyList(), totals = emptyList(), grandLabel = null, grandValue = "",
            thanks = "",
            leftSignTitle = "Établi par", leftSignName = issuedBy.ifBlank { "—" },
            rightSignTitle = "Visa de la Direction", rightSignSub = "Cachet et signature",
            footerText = null,
            weights = weights.map { Math.round(it) }
        )
    }

    /** Rapport PDF A4 (même mise en page que les factures). `headers` nomme les colonnes lorsque les lignes sont « a | b | c ». */
    fun writePdfReport(
        outputStream: OutputStream,
        title: String,
        subtitle: String,
        lines: List<String>,
        storeName: String = "SMART STORE PRO",
        issuedBy: String = "",
        headers: List<String>? = null,
        settings: StoreSettingsEntity = StoreSettingsEntity()
    ) {
        val st = settings.copy(storeName = storeName.ifBlank { settings.storeName })
        val name = Brand.storeName(st)
        val cols = reportColumns(headers)
        val now = System.currentTimeMillis()
        val pdf = BrandedPdf(st, issuedBy, "$name | $title | ${Brand.dateOnly(now)} | ${lines.size} lignes")
        pdf.begin()
        pdf.infoRows(
            listOf("Structure" to name, "Établi par" to issuedBy.ifBlank { "—" }, "Lieu" to Brand.place(st)),
            contactRows(st)
        )
        pdf.titlePill(title, "N° ${reportNumber()}")
        pdf.infoBoxes(
            "Informations du rapport",
            listOf("Rapport" to title, "Généré par" to issuedBy.ifBlank { "—" }, "Nombre de lignes" to lines.size.toString()),
            "Date et Heure",
            listOf("Date" to Brand.dateOnly(now), "Heure" to Brand.timeOnly(now))
        )
        pdf.table(listOf("N°") + cols, reportWeights(cols.size), emptySet(), reportRows(lines, cols.size))
        pdf.signatures("Établi par", issuedBy.ifBlank { "—" }, "Visa de la Direction", "Cachet et signature")
        pdf.finish(outputStream)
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
