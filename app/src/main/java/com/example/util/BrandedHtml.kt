package com.example.util

import com.example.data.local.StoreSettingsEntity

/** Version HTML (impression / WebView) de la charte « bleu nuit & or ». Même structure que le PDF. */
internal object BrandedHtml {

    fun esc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    val CSS: String = """
      @page { size: A4; margin: 0; }
      * { box-sizing: border-box; }
      body { margin: 0; background: #ffffff; color: ${Brand.INK}; font-family: Arial, Helvetica, sans-serif; font-size: 12px; }
      .sheet { max-width: 794px; margin: 0 auto; background: #ffffff; }
      .serif { font-family: Georgia, 'Times New Roman', serif; }
      .hero { position: relative; overflow: hidden; color: #fff; padding: 22px 28px 46px 28px;
              background: radial-gradient(circle at 92% 18%, rgba(255,255,255,.16) 0, rgba(255,255,255,.16) 90px, transparent 91px),
                          radial-gradient(circle at 78% 90%, rgba(255,255,255,.10) 0, rgba(255,255,255,.10) 62px, transparent 63px),
                          linear-gradient(120deg, ${Brand.NAVY} 0%, ${Brand.NAVY_MID} 100%); }
      .hero-row { display: flex; align-items: center; gap: 18px; position: relative; z-index: 2; }
      .logo { flex: none; width: 70px; height: 70px; border-radius: 16px; background: #fff; border: 3px solid ${Brand.GOLD};
              display: flex; align-items: center; justify-content: center; overflow: hidden; }
      .logo img { max-width: 60px; max-height: 60px; object-fit: contain; }
      .logo.initial { background: ${Brand.NAVY}; border-radius: 50%; color: ${Brand.GOLD}; font: bold 38px Georgia, serif; }
      .brand1 { font: bold 30px/1.05 Georgia, 'Times New Roman', serif; letter-spacing: .5px; color: #fff; word-break: break-word; }
      .brand2 { font: bold 30px/1.05 Georgia, 'Times New Roman', serif; letter-spacing: .5px; color: ${Brand.GOLD}; word-break: break-word; }
      .tag { font: italic 12px Georgia, serif; color: #E7ECFA; margin-top: 6px; }
      .band { position: relative; z-index: 2; display: inline-block; margin: 14px 0 0 88px; padding: 4px 26px;
              background: linear-gradient(90deg, ${Brand.GOLD_LIGHT}, ${Brand.GOLD}); border-radius: 12px;
              color: ${Brand.NAVY}; font: bold italic 12px Georgia, serif; }
      .swoosh { position: absolute; left: 0; right: 0; bottom: -1px; height: 40px; z-index: 1; }
      .info { display: flex; gap: 28px; padding: 18px 28px 6px 28px; }
      .info .col { flex: 1; min-width: 0; }
      .info .col + .col { border-left: 1px solid #C9D0E6; padding-left: 24px; }
      .info .r { display: flex; gap: 8px; align-items: baseline; margin: 0 0 6px 0; }
      .info .r:before { content: ''; flex: none; width: 7px; height: 7px; border-radius: 50%; background: ${Brand.GOLD}; transform: translateY(-1px); }
      .info b { font-weight: bold; word-break: break-word; }
      .pill { width: 372px; max-width: 92%; margin: 14px auto 16px auto; text-align: center; color: #fff; padding: 8px 18px 8px 18px;
              border: 2.5px solid ${Brand.GOLD}; border-radius: 34px; background: linear-gradient(120deg, ${Brand.NAVY}, ${Brand.NAVY_MID}); }
      .pill .t { font: bold 30px/1.1 Georgia, 'Times New Roman', serif; letter-spacing: 1px; text-transform: uppercase; }
      .pill .n { display: flex; align-items: center; gap: 10px; justify-content: center; font-weight: bold; font-size: 13px; margin-top: 3px; }
      .pill .n:before, .pill .n:after { content: ''; flex: 1; height: 1.5px; background: ${Brand.GOLD}; }
      .boxes { display: flex; gap: 16px; padding: 0 28px; margin-bottom: 18px; align-items: stretch; }
      .box { position: relative; border: 1.3px solid ${Brand.NAVY}; border-radius: 12px; padding: 30px 14px 12px 14px; background: #fff; min-width: 0; }
      .box.l { flex: 1.5; } .box.r { flex: 1; }
      .box .tab { position: absolute; left: -1px; top: -12px; background: linear-gradient(90deg, ${Brand.NAVY}, ${Brand.NAVY_MID}); color: #fff;
                  font: bold 13px Georgia, serif; padding: 4px 16px 4px 12px; border-radius: 14px; max-width: 92%; }
      .box .tab:before { content: ''; display: inline-block; width: 9px; height: 9px; border-radius: 50%; background: ${Brand.GOLD}; margin-right: 8px; }
      .box .row { margin: 0 0 4px 0; word-break: break-word; }
      table.grid { width: calc(100% - 56px); margin: 0 28px; border-collapse: collapse; }
      table.grid th { background: ${Brand.NAVY}; color: #fff; font: bold 13px Georgia, serif; padding: 8px 6px; border: 1px solid ${Brand.NAVY}; }
      table.grid td { border: 1px solid ${Brand.NAVY}; padding: 6px 8px; word-break: break-word; }
      table.grid td.c { text-align: center; } table.grid td.rt, table.grid th.rt { text-align: right; }
      table.grid tr { page-break-inside: avoid; }
      .bottom { display: flex; gap: 22px; padding: 16px 28px 0 28px; align-items: flex-start; page-break-inside: avoid; }
      .pay { flex: none; width: 250px; max-width: 46%; border-radius: 12px; padding: 12px 14px; background: linear-gradient(120deg, ${Brand.GOLD_LIGHT}, ${Brand.GOLD}); border: 1px solid #B8891A; color: ${Brand.NAVY}; }
      .pay .h { font: bold 14px Georgia, serif; margin-bottom: 6px; }
      .pay .h:before { content: ''; display: inline-block; width: 20px; height: 13px; border-radius: 3px; background: ${Brand.NAVY}; margin-right: 8px; vertical-align: -2px; }
      .pay div + div { margin-top: 3px; }
      table.tot { flex: 1; border-collapse: collapse; min-width: 0; }
      table.tot td { border: 1px solid ${Brand.NAVY}; padding: 6px 8px; text-align: center; }
      table.tot td.k { background: linear-gradient(90deg, ${Brand.NAVY}, ${Brand.NAVY_MID}); color: #fff; font: bold 13px Georgia, serif; width: 52%; }
      table.tot td.danger { color: #B42318; font-weight: bold; }
      table.tot tr.grand td { background: linear-gradient(90deg, ${Brand.GOLD_LIGHT}, ${Brand.GOLD}); color: ${Brand.NAVY}; font-weight: bold; font-size: 16px; }
      table.tot tr.grand td.k { font: bold 14px Georgia, serif; width: 52%; }
      .thanks { padding: 14px 28px 0 28px; font: italic 30px 'Brush Script MT', 'Segoe Script', 'Lucida Handwriting', cursive; color: #1B2A7A; }
      .thanks i { display: block; height: 3px; width: 55%; border-radius: 3px; background: #1B2A7A; opacity: .75; margin-top: 4px; }
      .sign { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; padding: 16px 28px 0 28px; page-break-inside: avoid; }
      .sign .s { flex: 1; text-align: center; min-width: 0; }
      .sign .s b { display: block; font: bold 14px Georgia, serif; }
      .sign .line { margin: 56px auto 0 auto; width: 82%; border-top: 1px solid ${Brand.NAVY}; }
      .sign .stampbox { flex: none; width: 124px; }
      .foot { position: relative; margin-top: 22px; color: #fff; padding: 22px 28px 14px 28px; display: flex; align-items: center; gap: 16px;
              background: linear-gradient(120deg, ${Brand.NAVY}, ${Brand.NAVY_MID}); }
      .foot .swoosh2 { position: absolute; left: 0; right: 0; top: -14px; height: 40px; }
      .foot .msg { flex: 1; text-align: center; font: italic 17px Georgia, serif; position: relative; z-index: 2; }
      .foot .gen { display: block; margin-top: 6px; font: 10px Arial, sans-serif; color: #C9D3F2; }
      .foot .qr { flex: none; width: 56px; height: 56px; background: #fff; padding: 3px; border-radius: 5px; position: relative; z-index: 2; }
    """.trimIndent()

    private const val SWOOSH =
        """<svg class="%s" viewBox="0 0 800 40" preserveAspectRatio="none"><path d="M0 14 Q360 46 800 4 L800 14 Q360 56 0 26 Z" fill="${Brand.GOLD}"/></svg>"""

    fun qrSvg(text: String): String {
        val mx = qrMatrix(text) ?: return ""
        val n = mx.size
        val sb = StringBuilder()
        for (r in 0 until n) for (c in 0 until n) if (mx[r][c]) sb.append("M").append(c).append(' ').append(r).append("h1v1h-1z")
        return """<svg class="qr" viewBox="0 0 $n $n" shape-rendering="crispEdges"><path d="$sb" fill="${Brand.NAVY}"/></svg>"""
    }

    private fun stampSvg(settings: StoreSettingsEntity): String {
        val name = esc(Brand.storeName(settings).uppercase())
        val initial = esc(Brand.storeName(settings).take(1).uppercase())
        val sz = if (name.length > 22) 9.0 else if (name.length > 15) 10.5 else 12.0
        return """
        <svg viewBox="0 0 120 120" width="118" height="118" style="transform:rotate(-8deg)">
          <defs>
            <path id="stTop" d="M 22,62 A 38,38 0 0 1 98,62"/>
            <path id="stBot" d="M 17,62 A 43,43 0 0 0 103,62"/>
          </defs>
          <circle cx="60" cy="60" r="56" fill="none" stroke="${Brand.STAMP}" stroke-width="2.6"/>
          <circle cx="60" cy="60" r="51" fill="none" stroke="${Brand.STAMP}" stroke-width="1"/>
          <circle cx="60" cy="60" r="27" fill="none" stroke="${Brand.STAMP}" stroke-width="1"/>
          <text font-family="Georgia, serif" font-weight="bold" font-size="$sz" fill="${Brand.STAMP}"><textPath href="#stTop" startOffset="50%" text-anchor="middle">$name</textPath></text>
          <text font-family="Arial, sans-serif" font-weight="bold" font-size="7.2" fill="${Brand.STAMP}"><textPath href="#stBot" startOffset="50%" text-anchor="middle">Qualité • Service • Satisfaction</textPath></text>
          <text x="60" y="71" text-anchor="middle" font-family="Georgia, serif" font-weight="bold" font-size="34" fill="${Brand.STAMP}">$initial</text>
          <text x="60" y="84" text-anchor="middle" font-size="7" fill="${Brand.STAMP}">★ ★ ★</text>
        </svg>
        """.trimIndent()
    }

    private fun logoHtml(settings: StoreSettingsEntity): String {
        val uri = BrandLogo.dataUri()
        return if (uri != null) """<div class="logo"><img src="$uri" alt="Logo"/></div>"""
        else """<div class="logo initial">${esc(Brand.storeName(settings).take(1).uppercase())}</div>"""
    }

    private fun rowsHtml(pairs: List<Pair<String, String>>, cls: String): String = pairs.joinToString("") { (k, v) ->
        val value = esc(v.ifBlank { "—" })
        if (k.isBlank()) """<div class="$cls"><b>$value</b></div>""" else """<div class="$cls">${esc(k)} : <b>$value</b></div>"""
    }

    fun document(
        settings: StoreSettingsEntity,
        issuedBy: String,
        qrText: String,
        infoLeft: List<Pair<String, String>>,
        infoRight: List<Pair<String, String>>,
        title: String,
        number: String,
        leftBoxTitle: String,
        leftBox: List<Pair<String, String>>,
        rightBoxTitle: String,
        rightBox: List<Pair<String, String>>,
        headers: List<String>,
        rightCols: Set<Int>,
        rows: List<List<String>>,
        payTitle: String?,
        payLines: List<String>,
        totals: List<TotalRow>,
        grandLabel: String?,
        grandValue: String,
        thanks: String,
        leftSignTitle: String,
        leftSignName: String,
        rightSignTitle: String,
        rightSignSub: String,
        footerText: String?,
        weights: List<Int>? = null,
        after: List<TotalRow> = emptyList()
    ): String {
        val storeName = Brand.storeName(settings)
        val words = storeName.uppercase().trim().split(" ").filter { it.isNotBlank() }
        val first = words.firstOrNull() ?: storeName.uppercase()
        val rest = words.drop(1).joinToString(" ")
        val head = buildString {
            append("<div class=\"hero\"><div class=\"hero-row\">")
            append(logoHtml(settings))
            append("<div><div class=\"brand1\">").append(esc(first)).append("</div>")
            if (rest.isNotBlank()) append("<div class=\"brand2\">").append(esc(rest)).append("</div>")
            append("<div class=\"tag\">").append(esc(Brand.tagline(settings))).append("</div></div></div>")
            append("<div class=\"band\">").append(esc(Brand.BAND_TEXT)).append("</div>")
            append(SWOOSH.format("swoosh"))
            append("</div>")
        }
        val colGroup = if (weights != null) "<colgroup>" + weights.joinToString("") { "<col style=\"width:$it%\"/>" } + "</colgroup>" else ""
        val thead = headers.mapIndexed { i, h -> "<th class=\"${if (i in rightCols) "rt" else ""}\">${esc(h)}</th>" }.joinToString("")
        val tbody = rows.joinToString("") { r ->
            "<tr>" + r.mapIndexed { i, cell ->
                val cls = when { i in rightCols -> "rt"; i == 0 -> "c"; else -> "" }
                "<td class=\"$cls\">${esc(cell)}</td>"
            }.joinToString("") + "</tr>"
        }
        val bottom = if (grandLabel != null) {
            val tot = totals.joinToString("") { t ->
                "<tr><td class=\"k\">${esc(t.label)}</td><td${if (t.danger) " class=\"danger\"" else ""}>${esc(t.value)}</td></tr>"
            } + "<tr class=\"grand\"><td class=\"k\">${esc(grandLabel)}</td><td>${esc(grandValue)}</td></tr>" +
                after.joinToString("") { t ->
                    "<tr><td class=\"k\">${esc(t.label)}</td><td${if (t.danger) " class=\"danger\"" else ""}>${esc(t.value)}</td></tr>"
                }
            val pay = if (payTitle != null) {
                "<div class=\"pay\"><div class=\"h\">${esc(payTitle)}</div>" +
                    payLines.mapIndexed { i, l -> "<div${if (i == 0) " style=\"font-weight:bold\"" else ""}>${esc(l)}</div>" }.joinToString("") + "</div>"
            } else ""
            "<div class=\"bottom\">$pay<table class=\"tot\">$tot</table></div>"
        } else ""
        val footMsg = esc(footerText ?: "$storeName, votre partenaire de confiance !")
        val gen = esc("Émis par ${issuedBy.ifBlank { "—" }} · ${Formatters.dateTimeWithSeconds(System.currentTimeMillis())}")
        return """
        <!DOCTYPE html>
        <html lang="fr"><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width, initial-scale=1"/>
        <style>$CSS</style></head>
        <body><div class="sheet">
          $head
          <div class="info"><div class="col">${rowsHtml(infoLeft, "r")}</div><div class="col">${rowsHtml(infoRight, "r")}</div></div>
          <div class="pill"><div class="t">${esc(title)}</div>${if (number.isNotBlank()) "<div class=\"n\"><span>${esc(number)}</span></div>" else ""}</div>
          <div class="boxes">
            <div class="box l"><div class="tab">${esc(leftBoxTitle)}</div>${rowsHtml(leftBox, "row")}</div>
            <div class="box r"><div class="tab">${esc(rightBoxTitle)}</div>${rowsHtml(rightBox, "row")}</div>
          </div>
          <table class="grid">$colGroup<thead><tr>$thead</tr></thead><tbody>$tbody</tbody></table>
          $bottom
          ${if (thanks.isNotBlank()) "<div class=\"thanks\">${esc(thanks)}<i></i></div>" else ""}
          <div class="sign">
            <div class="s"><b>${esc(leftSignTitle)}</b>${esc(leftSignName)}<div class="line"></div></div>
            <div class="stampbox">${stampSvg(settings)}</div>
            <div class="s"><b>${esc(rightSignTitle)}</b>${esc(rightSignSub)}<div class="line"></div></div>
          </div>
          <div class="foot">${SWOOSH.format("swoosh2")}<div class="msg">$footMsg<span class="gen">$gen</span></div>${qrSvg(qrText)}</div>
        </div></body></html>
        """.trimIndent()
    }
}
