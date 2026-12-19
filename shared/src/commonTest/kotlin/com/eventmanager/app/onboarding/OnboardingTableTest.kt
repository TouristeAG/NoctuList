package com.eventmanager.app.onboarding

import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingTableTest {
    private val utc: ZoneId = ZoneOffset.UTC

    private fun rows(text: String): List<List<String>> =
        assertIs<CsvRead.Ok>(parseCsv(text.toByteArray(Charsets.UTF_8))).rows

    @Test
    fun aPickedFileIsReadUpToItsLimit() {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        assertEquals(bytes.take(70_000), readAtMost(java.io.ByteArrayInputStream(bytes), 70_000).toList())
        assertEquals(bytes.toList(), readAtMost(java.io.ByteArrayInputStream(bytes), 300_000).toList())
        assertEquals(0, readAtMost(java.io.ByteArrayInputStream(ByteArray(0)), 10).size)
    }

    @Test
    fun commasAndSemicolonsAreDetected() {
        assertEquals(',', detectSeparator("a,b,c"))
        assertEquals(';', detectSeparator("a;b;c"))
        assertEquals(',', detectSeparator("a;b,c,d"))
        assertEquals(',', detectSeparator("abc"))
        assertEquals(',', detectSeparator("a,b;c"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), rows("a;b\n1;2\n"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), rows("a,b\n1,2\n"))
    }

    @Test
    fun aTabSeparatedFileIsRead() {
        assertEquals('\t', detectSeparator("a\tb\tc"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), rows("a\tb\n1\t2"))
    }

    @Test
    fun aBomIsDropped() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Prénom;Nom\n".toByteArray(Charsets.UTF_8)
        assertEquals(listOf(listOf("Prénom", "Nom")), assertIs<CsvRead.Ok>(parseCsv(bytes)).rows)
    }

    @Test
    fun aQuotedSeparatorStaysInTheCell() {
        assertEquals(listOf(listOf("a,b", "c")), rows("\"a,b\",c"))
        assertEquals(listOf(listOf("a;b", "c")), rows("\"a;b\";c"))
    }

    @Test
    fun aHeaderGuessIsNotFooledByACommaInAQuotedCell() {
        assertEquals(';', detectSeparator("\"Nom, prénom\";Email;Téléphone"))
        assertEquals(listOf(listOf("Nom, prénom", "Email"), listOf("Léa Martin", "l@a.ch")), rows("\"Nom, prénom\";Email\n\"Léa Martin\";l@a.ch"))
        // A line break inside a quoted header cell does not end the first line.
        assertEquals(listOf(listOf("Nom\nprénom", "Email"), listOf("x", "y")), rows("\"Nom\nprénom\";Email\nx;y"))
    }

    @Test
    fun aDoubledQuoteIsOneQuote() {
        assertEquals(listOf(listOf("il dit \"oui\"", "b")), rows("\"il dit \"\"oui\"\"\",b"))
    }

    @Test
    fun aQuotedNewlineStaysInOneCell() {
        assertEquals(listOf(listOf("a", "ligne 1\nligne 2")), rows("\"a\";\"ligne 1\nligne 2\""))
        assertEquals(listOf(listOf("a", "ligne 1\r\nligne 2")), rows("\"a\";\"ligne 1\r\nligne 2\""))
    }

    @Test
    fun everyLineEndingWorks() {
        val expected = listOf(listOf("a", "b"), listOf("1", "2"), listOf("3", "4"))
        assertEquals(expected, rows("a,b\r\n1,2\r\n3,4"))
        assertEquals(expected, rows("a,b\n1,2\n3,4\n"))
        assertEquals(expected, rows("a,b\r1,2\r3,4\r"))
    }

    @Test
    fun blankLinesAreDropped() {
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), rows("a,b\n\n , \n1,2\n\n"))
    }

    @Test
    fun anExcelFrenchFileKeepsItsAccents() {
        val bytes = "Prénom;Nom\r\nLéa;Müller\r\n".toByteArray(charset("windows-1252"))
        assertEquals(listOf(listOf("Prénom", "Nom"), listOf("Léa", "Müller")), assertIs<CsvRead.Ok>(parseCsv(bytes)).rows)
    }

    @Test
    fun aBinaryFileIsUnreadable() {
        assertEquals(CsvRead.Failed("UNREADABLE"), parseCsv(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x01)))
    }

    @Test
    fun aFileOverFiveMegabytesIsRefused() {
        val big = ByteArray(CSV_MAX_BYTES + 1) { 'a'.code.toByte() }
        assertEquals(CsvRead.Failed("TOO_BIG"), parseCsv(big))
        // Exactly at the limit is read.
        assertIs<CsvRead.Ok>(parseCsv(ByteArray(CSV_MAX_BYTES) { 'a'.code.toByte() }))
    }

    @Test
    fun aFileWithOnlyBlankLinesIsEmpty() {
        assertEquals(CsvRead.Failed("EMPTY"), parseCsv(ByteArray(0)))
        assertEquals(CsvRead.Failed("EMPTY"), parseCsv("\r\n \r\n,,\n".toByteArray()))
    }

    @Test
    fun aFileWithOnlyAHeaderIsOneRow() {
        assertEquals(listOf(listOf("Prénom", "Nom")), rows("Prénom,Nom\n"))
        val batch = tableBatch(OnboardingSourceKind.CSV, "", "x.csv", rows("Prénom,Nom\n"), utc)!!
        assertEquals(listOf("Prénom", "Nom"), batch.questions.map { it.key })
        assertEquals(emptyList(), batch.responses)
        assertEquals("0:", batch.cursor)
    }

    private fun batch(vararg r: List<String>) = tableBatch(OnboardingSourceKind.CSV, "", "t", r.toList(), utc)!!

    @Test
    fun theTimestampColumnIsNotAQuestion() {
        val b = batch(
            listOf("Horodateur", "Prénom"),
            listOf("12/12/2026 14:02:11", "Léa"),
        )
        assertEquals(listOf("Prénom"), b.questions.map { it.key })
        assertEquals(listOf("Prénom" to "Léa"), b.responses.single().answers)
        assertEquals("12/12/2026 14:02:11", b.responses.single().responseId)
        assertTrue(b.timestamped)
        // Without a recognised header, a timestamped first column is left out as well.
        val c = batch(listOf("Quand", "Prénom"), listOf("2026-12-12 14:02:11", "Léa"))
        assertEquals(listOf("Prénom"), c.questions.map { it.key })
        // A first column that is not timestamps stays.
        val d = batch(listOf("Prénom", "Nom"), listOf("Léa", "Martin"))
        assertEquals(listOf("Prénom", "Nom"), d.questions.map { it.key })
        assertEquals(false, d.timestamped)
    }

    @Test
    fun anEmptySheetWithAHorodateurHeaderHasNoSuchQuestionEither() {
        for (header in listOf("Horodateur", "Timestamp", " Submitted At ", "Marca temporal", "Date de soumission", "Horodatage", "Submission date")) {
            val b = batch(listOf(header, "Prénom"))
            assertEquals(listOf("Prénom"), b.questions.map { it.key }, header)
            assertEquals("0:", b.cursor)
            assertTrue(b.timestamped)
        }
    }

    @Test
    fun blankAndRepeatedHeadersGetUsableKeys() {
        val b = batch(listOf("Nom", "", "Nom", " ", "Nom"), listOf("a", "b", "c", "d", "e"))
        assertEquals(listOf("Nom", "col_2", "Nom (2)", "col_4", "Nom (3)"), b.questions.map { it.key })
        assertEquals(listOf("Nom", "col_2", "Nom (2)", "col_4", "Nom (3)"), b.questions.map { it.label })
        assertEquals(listOf("Nom" to "a", "col_2" to "b", "Nom (2)" to "c", "col_4" to "d", "Nom (3)" to "e"), b.responses.single().answers)
    }

    @Test
    fun theCursorIsTheRowCountAndTheLastId() {
        val b = batch(
            listOf("Horodateur", "Prénom"),
            listOf("12/12/2026 14:02:11", "Léa"),
            listOf("12/12/2026 14:05:00", "Tom"),
        )
        assertEquals("2:12/12/2026 14:05:00", b.cursor)
    }

    @Test
    fun aRowOfBlanksIsSkipped() {
        val b = batch(listOf("Horodateur", "Prénom"), listOf("12/12/2026 14:02:11", "Léa"), listOf("", " "), listOf("12/12/2026 15:00:00", "Tom"))
        assertEquals(listOf("12/12/2026 14:02:11", "12/12/2026 15:00:00"), b.responses.map { it.responseId })
    }

    @Test
    fun aRaggedRowKeepsWhatItHas() {
        val b = batch(listOf("Horodateur", "Prénom", "Nom"), listOf("12/12/2026 14:02:11", "Léa"))
        assertEquals(listOf("Prénom" to "Léa"), b.responses.single().answers)
    }

    @Test
    fun onlySixtyColumnsBecomeQuestions() {
        val header = (1..70).map { "q$it" }
        val b = batch(header, (1..70).map { "v$it" })
        assertEquals(60, b.questions.size)
        assertEquals("q60", b.questions.last().key)
        assertEquals(60, b.responses.single().answers.size)
    }

    @Test
    fun noRowsMeansNoBatch() {
        assertNull(tableBatch(OnboardingSourceKind.CSV, "", "t", emptyList(), utc))
    }

    @Test
    fun timestampsAreReadDayFirst() {
        assertEquals(java.time.Instant.parse("2026-11-12T14:02:11Z").toEpochMilli(), parseTimestamp("12/11/2026 14:02:11", utc))
        assertEquals(java.time.Instant.parse("2026-11-13T09:00:00Z").toEpochMilli(), parseTimestamp("11/13/2026 09:00", utc))
        assertEquals(java.time.Instant.parse("2026-12-12T14:02:11Z").toEpochMilli(), parseTimestamp("2026-12-12T14:02:11Z", utc))
        assertEquals(java.time.Instant.parse("2026-12-12T14:02:11Z").toEpochMilli(), parseTimestamp("2026-12-12 14:02:11", utc))
        assertEquals(java.time.Instant.parse("2026-12-12T13:02:11Z").toEpochMilli(), parseTimestamp("2026-12-12 14:02:11", ZoneId.of("Europe/Zurich")))
        assertEquals(java.time.Instant.parse("2026-11-12T14:02:00Z").toEpochMilli(), parseTimestamp("12.11.2026, 14:02", utc))
        assertNull(parseTimestamp("Léa", utc))
        assertNull(parseTimestamp("31/31/2026 10:00", utc))
        assertNull(parseTimestamp("", utc))
    }

    private fun field(id: String, label: String, target: OnboardingTarget = OnboardingTarget.CUSTOM, sourceKey: String = "", active: Boolean = true) =
        OnboardingField(id, label, target, false, active, sourceKey)

    private fun q(key: String) = OnboardingQuestion(key, key)

    @Test
    fun aHeaderFindsItsFieldByKeyThenLabelThenTarget() {
        val fields = listOf(
            field("a", "Contact", sourceKey = "Courriel"),
            field("b", "Ville"),
            field("c", "E-mail", OnboardingTarget.EMAIL),
        )
        val m = csvMapping(fields, listOf(q("Courriel"), q("ville"), q("Adresse e-mail")))
        assertEquals("a", m.keyToField["Courriel"])
        assertEquals("b", m.keyToField["ville"])
        assertEquals("c", m.keyToField["Adresse e-mail"])
        assertEquals(fields, m.fields)
    }

    @Test
    fun anUnknownHeaderBecomesAFieldFilledByHand() {
        val m = csvMapping(listOf(field("a", "Ville")), listOf(q("Allergies")))
        val added = m.fields.last()
        assertEquals(questionFieldId("Allergies"), added.id)
        assertEquals(questionFieldId("Allergies"), m.keyToField["Allergies"])
        assertEquals(OnboardingField(added.id, "Allergies", OnboardingTarget.CUSTOM, false, true, ""), added)
        assertEquals(2, m.fields.size)
    }

    @Test
    fun twoHeadersNeverShareAField() {
        val fields = listOf(field("c", "E-mail", OnboardingTarget.EMAIL))
        val m = csvMapping(fields, listOf(q("Email"), q("Courriel")))
        assertEquals("c", m.keyToField["Email"])
        assertEquals(questionFieldId("Courriel"), m.keyToField["Courriel"])
        assertEquals(setOf("c", questionFieldId("Courriel")), m.fields.map { it.id }.toSet())
        // One field is used by one header only, even by label.
        val n = csvMapping(listOf(field("b", "Ville")), listOf(q("Ville"), q("ville")))
        assertEquals("b", n.keyToField["Ville"])
        assertEquals(questionFieldId("ville"), n.keyToField["ville"])
    }

    @Test
    fun theFieldLimitIsKept() {
        val fields = (1..59).map { field("f$it", "Champ $it") }
        val m = csvMapping(fields, listOf(q("Nouveau 1"), q("Nouveau 2")))
        assertEquals(60, m.fields.size)
        assertEquals(questionFieldId("Nouveau 1"), m.keyToField["Nouveau 1"])
        // No room for a field: the answers keep their question id, to appear when a field is created.
        assertEquals(questionFieldId("Nouveau 2"), m.keyToField["Nouveau 2"])
    }

    private fun bytes(text: String, cs: java.nio.charset.Charset = Charsets.UTF_8) = text.toByteArray(cs)

    @Test
    fun aTrailingSeparatorMakesNoColumn() {
        val b = tableBatch(OnboardingSourceKind.CSV, "", "t", rows("Prénom;Nom;\r\nLéa;Martin;\r\n"), utc)!!
        assertEquals(listOf("Prénom", "Nom"), b.questions.map { it.key })
        // A blank header with data keeps its place; the fields of a mapping carry no empty custom field.
        val c = tableBatch(OnboardingSourceKind.CSV, "", "t", rows("Prénom;;Nom\nLéa;x;Martin\nTom;;Roy"), utc)!!
        assertEquals(listOf("Prénom", "col_2", "Nom"), c.questions.map { it.key })
        val d = tableBatch(OnboardingSourceKind.CSV, "", "t", rows("Prénom;;Nom\nLéa;;Martin"), utc)!!
        assertEquals(listOf("Prénom", "Nom"), d.questions.map { it.key })
    }

    @Test
    fun anUnquotedCommaInAFrenchExcelFileIsNotTheSeparator() {
        val file = "Nom, prénom;Email\r\nLéa, Martin;l@a.ch\r\nTom, Roy;t@a.ch\r\n"
        assertEquals(listOf(listOf("Nom, prénom", "Email"), listOf("Léa, Martin", "l@a.ch"), listOf("Tom, Roy", "t@a.ch")), rows(file))
        val headerOnly = rows("Prénom;Allergies, si oui lesquelles;Régime, si besoin\r\n")
        assertEquals(listOf(listOf("Prénom", "Allergies, si oui lesquelles", "Régime, si besoin")), headerOnly)
        // Plain comma files and plain tab files are unchanged.
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), rows("a,b\n1,2"))
        assertEquals(listOf(listOf("a b", "c"), listOf("1", "2")), rows("a b\tc\n1\t2"))
        // The most frequent consistent separator wins.
        assertEquals(listOf(listOf("a", "b", "c"), listOf("1", "2,5", "3")), rows("a;b;c\n1;2,5;3"))
    }

    @Test
    fun anUnclosedQuoteIsUnreadableButAnInchMarkIsText() {
        assertEquals(CsvRead.Failed("UNREADABLE"), parseCsv(bytes("a;b\n\"abc;def\nx;y\n")))
        assertEquals(listOf(listOf("Taille", "5\" ou 6\""), listOf("1", "2")), rows("Taille;5\" ou 6\"\n1;2"))
        assertEquals(listOf(listOf("a", "5\"x"), listOf("1", "2")), rows("a;5\"x\n1;2"))
    }

    @Test
    fun excelUnicodeTextIsReadInBothByteOrders() {
        val text = "Prénom\tNom\r\nLéa\tMüller\r\n"
        val expected = listOf(listOf("Prénom", "Nom"), listOf("Léa", "Müller"))
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + bytes(text, Charsets.UTF_16LE)
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + bytes(text, Charsets.UTF_16BE)
        assertEquals(expected, assertIs<CsvRead.Ok>(parseCsv(le)).rows)
        assertEquals(expected, assertIs<CsvRead.Ok>(parseCsv(be)).rows)
    }

    @Test
    fun aRepeatedHeaderRowIsNotAPerson() {
        val b = tableBatch(OnboardingSourceKind.CSV, "", "t", rows("Prénom;Nom\nLéa;Martin\n Prénom ;Nom\nTom;Roy"), utc)!!
        assertEquals(listOf("Léa", "Tom"), b.responses.map { it.answers.first().second })
    }

    @Test
    fun aLongHeaderKeepsItsKeyButItsLabelIsCut() {
        val long = "x".repeat(250)
        val b = tableBatch(OnboardingSourceKind.CSV, "", "t", rows("$long;Nom\nv;w"), utc)!!
        assertEquals(long, b.questions[0].key)
        assertEquals(200, b.questions[0].label.length)
    }

    @Test
    fun reorderingOrAddingColumnsKeepsTheIdsOfTimestampedRows() {
        val one = tableBatch(OnboardingSourceKind.GOOGLE_SHEETS, "s:0", "t", rows("Horodateur;Prénom;Nom\n12/12/2026 14:02:11;Léa;Martin\n12/12/2026 14:05:00;Tom;Roy"), utc)!!
        val two = tableBatch(OnboardingSourceKind.GOOGLE_SHEETS, "s:0", "t", rows("Horodateur;Nom;Ville;Prénom\n12/12/2026 14:02:11;Martin;Sion;Léa\n12/12/2026 14:05:00;Roy;Bex;Tom"), utc)!!
        assertEquals(one.responses.map { it.responseId }, two.responses.map { it.responseId })
    }

    @Test
    fun twoHeadersWhoseFieldIdsCollideDoNotShareAField() {
        val taken = questionFieldId("Allergies")
        val fields = listOf(field(taken, "Autre", sourceKey = "Régime"))
        val m = csvMapping(fields, listOf(q("Régime"), q("Allergies")))
        assertEquals(taken, m.keyToField["Régime"])
        val other = m.keyToField.getValue("Allergies")
        assertTrue(other != taken)
        assertTrue(m.fields.any { it.id == other })
    }
}
