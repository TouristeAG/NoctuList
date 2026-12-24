package com.eventmanager.app.ui.components.richdoc

/** Clipboard HTML as the real apps write it (trimmed to what matters, structure kept). */
object PasteFixtures {
    private const val GD_SPAN = "font-family:Arial,sans-serif;color:#000000;background-color:transparent;" +
        "font-style:normal;font-variant:normal;text-decoration:none;vertical-align:baseline;white-space:pre;white-space:pre-wrap;"
    private const val GD_P = "<p dir=\"ltr\" style=\"line-height:1.38;margin-top:0pt;margin-bottom:0pt;\">"
    private const val GD_CELL_P = "<p dir=\"ltr\" style=\"line-height:1.2;margin-top:0pt;margin-bottom:0pt;\">"
    private const val GD_TD = "<td style=\"border-left:solid #000000 1pt;border-right:solid #000000 1pt;" +
        "border-bottom:solid #000000 1pt;border-top:solid #000000 1pt;vertical-align:top;padding:5pt 5pt 5pt 5pt;" +
        "overflow:hidden;overflow-wrap:break-word;\">"

    private fun gdSpan(text: String, weight: Int = 400, size: String = "11pt") =
        "<span style=\"font-size:$size;${GD_SPAN}font-weight:$weight;\">$text</span>"

    private fun gdCell(text: String, weight: Int = 400) = "$GD_TD$GD_CELL_P${gdSpan(text, weight)}</p></td>"

    val GOOGLE_DOCS = "<meta charset=\"utf-8\"><b style=\"font-weight:normal;\" id=\"docs-internal-guid-1a2b3c4d-7fff-1234-5678-9abcdef01234\">" +
        "<h1 dir=\"ltr\" style=\"line-height:1.38;margin-top:20pt;margin-bottom:6pt;\">${gdSpan("Avantages bénévoles", size = "20pt")}</h1>" +
        GD_P + gdSpan("Chaque shift donne droit à une ") + gdSpan("entrée gratuite", weight = 700) + gdSpan(".") + "</p>" +
        "<br>" +
        "<div dir=\"ltr\" style=\"margin-left:0pt;\" align=\"left\"><table style=\"border:none;border-collapse:collapse;\">" +
        "<colgroup><col width=\"200\" /><col width=\"200\" /><col width=\"400\" /></colgroup><tbody>" +
        "<tr style=\"height:0pt\">${gdCell("Rang", 700)}${gdCell("Entrée", 700)}${gdCell("Rabais", 700)}</tr>" +
        "<tr style=\"height:0pt\">${gdCell("Nova")}${gdCell("+1")}${gdCell("50%")}</tr>" +
        "<tr style=\"height:0pt\">${gdCell("Orion")}${gdCell("+2")}${gdCell("50%")}</tr>" +
        "</tbody></table></div>" +
        "<ul style=\"margin-top:0;margin-bottom:0;padding-inline-start:48px;\">" +
        "<li dir=\"ltr\" style=\"list-style-type:disc;font-size:11pt;font-family:Arial,sans-serif;color:#000000;\" aria-level=\"1\">" +
        "<p dir=\"ltr\" style=\"line-height:1.38;margin-top:0pt;margin-bottom:0pt;\" role=\"presentation\">${gdSpan("Rabais au bar")}</p></li>" +
        "</ul>" +
        GD_P + "<a href=\"https://noctuliste.ch/\" style=\"text-decoration:none;\"><span style=\"font-size:11pt;font-family:Arial,sans-serif;" +
        "color:#1155cc;background-color:transparent;font-weight:400;text-decoration:underline;\">Notre site</span></a></p>" +
        "</b><br class=\"Apple-interchange-newline\">"

    private const val WORD_HEAD = "<html xmlns:o=\"urn:schemas-microsoft-com:office:office\" xmlns:w=\"urn:schemas-microsoft-com:office:word\" " +
        "xmlns=\"http://www.w3.org/TR/REC-html40\"><head><meta http-equiv=Content-Type content=\"text/html; charset=utf-8\">" +
        "<meta name=ProgId content=Word.Document><meta name=Generator content=\"Microsoft Word 16\">" +
        "<!--[if gte mso 9]><xml><o:OfficeDocumentSettings><o:AllowPNG/></o:OfficeDocumentSettings></xml><![endif]-->" +
        "<style><!-- /* Font Definitions */ @font-face {font-family:\"Cambria Math\";} " +
        "p.MsoNormal, li.MsoNormal, div.MsoNormal {margin:0cm; font-size:12.0pt; font-family:\"Calibri\",sans-serif;} --></style>" +
        "</head><body lang=FR-CH style='tab-interval:36.0pt;word-wrap:break-word'>"

    private fun macBullet(marker: String, text: String, list: String, first: Boolean) =
        "<p class=MsoListParagraphCxSp${if (first) "First" else "Last"} style='text-indent:-18.0pt;mso-list:$list level1 lfo1'>" +
            "<![if !supportLists]><span lang=FR style='font-family:Symbol'><span style='mso-list:Ignore'>$marker" +
            "<span style='font:7.0pt \"Times New Roman\"'>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; </span></span></span><![endif]>" +
            "<span lang=FR>$text<o:p></o:p></span></p>"

    val WORD_MAC = WORD_HEAD + "<!--StartFragment-->" +
        "<p class=MsoTitle><span lang=FR>Règlement des avantages<o:p></o:p></span></p>" +
        "<p class=MsoNormal><span lang=FR>Les bénévoles reçoivent&nbsp;: <b>une entrée</b> et <i>un rabais</i>.<o:p></o:p></span></p>" +
        macBullet("·", "Entrée gratuite", "l0", true) +
        macBullet("·", "Rabais de 50%", "l0", false) +
        macBullet("1.", "Faire un shift", "l1", true) +
        macBullet("2.", "Scanner sa carte", "l1", false) +
        "<p class=MsoNormal><span lang=FR><o:p>&nbsp;</o:p></span></p>" +
        "<table class=MsoTableGrid border=1 cellspacing=0 cellpadding=0 style='border-collapse:collapse;border:none'>" +
        "<tr><td width=302 valign=top style='width:226.5pt;border:solid windowtext 1.0pt;padding:0cm 5.4pt 0cm 5.4pt'>" +
        "<p class=MsoNormal><b><span lang=FR>Rang<o:p></o:p></span></b></p></td>" +
        "<td width=302 valign=top style='width:226.5pt;border:solid windowtext 1.0pt'><p class=MsoNormal><b><span lang=FR>Entrée<o:p></o:p></span></b></p></td></tr>" +
        "<tr><td width=302 valign=top><p class=MsoNormal><span lang=FR>Nova<o:p></o:p></span></p></td>" +
        "<td width=302 valign=top><p class=MsoNormal><span lang=FR style='color:#C00000'>+1<o:p></o:p></span></p></td></tr>" +
        "</table><!--EndFragment--></body></html>"

    val WORD_WINDOWS = WORD_HEAD + "<!--StartFragment-->" +
        "<h1><span lang=FR>Les rangs<o:p></o:p></span></h1>" +
        "<p class=MsoNormal><span lang=FR style='font-size:14.0pt;line-height:107%'>Texte plus grand</span>" +
        "<span lang=FR> et texte normal.<o:p></o:p></span></p>" +
        "<p class=MsoListParagraph style='text-indent:-.25in;mso-list:l0 level1 lfo1'><!--[if !supportLists]-->" +
        "<span lang=FR style='font-family:Symbol;mso-fareast-font-family:Symbol'><span style='mso-list:Ignore'>·" +
        "<span style='font:7.0pt \"Times New Roman\"'>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; </span></span></span>" +
        "<!--[endif]--><span lang=FR>Premier point<o:p></o:p></span></p>" +
        "<p class=MsoListParagraph style='text-indent:-.25in;mso-list:l0 level2 lfo1'><!--[if !supportLists]-->" +
        "<span lang=FR style='font-family:\"Courier New\"'><span style='mso-list:Ignore'>o" +
        "<span style='font:7.0pt \"Times New Roman\"'>&nbsp;&nbsp; </span></span></span>" +
        "<!--[endif]--><span lang=FR>Sous-point<o:p></o:p></span></p>" +
        "<p class=MsoNormal><span lang=FR style='display:none;mso-hide:all'>caché</span><span lang=FR>Visible<o:p></o:p></span></p>" +
        "<!--EndFragment--></body></html>"

    val LIBRE_OFFICE = "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.0 Transitional//EN\"><html><head>" +
        "<meta http-equiv=\"content-type\" content=\"text/html; charset=utf-8\"/><title></title>" +
        "<meta name=\"generator\" content=\"LibreOffice 7.6\"/>" +
        "<style type=\"text/css\">p { line-height: 115%; margin-bottom: 0.25cm; background: transparent }</style></head>" +
        "<body lang=\"fr-CH\" dir=\"ltr\"><h1 class=\"western\">Les rangs</h1>" +
        "<p style=\"line-height: 100%; margin-bottom: 0cm\"><font color=\"#c9211e\">Important</font> : lire <u>attentivement</u>.</p>" +
        "<ol><li><p style=\"margin-bottom: 0cm\">Premier</p></li><li><p style=\"margin-bottom: 0cm\"><s>Deuxième</s></p></li></ol>" +
        "<p align=\"center\"><img src=\"file:///tmp/x.png\" name=\"Image1\" width=\"100\" height=\"100\" border=\"0\"/>Après image</p>" +
        "<table width=\"100%\" cellpadding=\"4\" cellspacing=\"0\"><col width=\"128*\"/><col width=\"128*\"/>" +
        "<tr valign=\"top\"><td width=\"50%\"><p>A</p></td><td width=\"50%\"><p>B</p></td></tr>" +
        "<tr><td colspan=\"2\"><p>Fusion</p></td></tr></table></body></html>"

    val ROWSPAN = "<table><tr><td rowspan=\"2\">Gauche</td><td>Haut</td></tr><tr><td>Bas</td></tr></table>"

    val LINKS = "<p><a href=\"javascript:alert(1)\">Clique</a> et <a href=\"https://ok.ch\">ok</a></p>"

    val STYLES_AND_IMAGES = "<p style=\"font-family:'Comic Sans MS';background:yellow\"><span style=\"background-color:#ffff00\">surligné</span>" +
        "<img src=\"data:image/png;base64,AAAA\"><script>alert(1)</script></p>"

    val PDF_TEXT = """
        Avantages bénévoles 2027
        Chaque bénévole qui fait au moins un shift dans le mois reçoit une entrée gratuite
        pour toutes les soirées du mois suivant, ainsi qu'un rabais de cinquante pour cent
        au bar sur les boissons sans alcool.

        Les rangs donnent droit à des avantages supplémentaires, détaillés dans le tableau
        ci-dessous et mis à jour chaque début de saison.
        • Entrée gratuite avec une personne invitée
        • Rabais au bar
    """.trimIndent()
}
