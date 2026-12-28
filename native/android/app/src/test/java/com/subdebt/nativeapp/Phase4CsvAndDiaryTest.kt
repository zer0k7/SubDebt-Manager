package com.subdebt.nativeapp

import com.subdebt.nativeapp.export.CsvImportParser
import org.junit.Assert.assertEquals
import org.junit.Test

class Phase4CsvAndDiaryTest {
    @Test
    fun parsesQuotedMultilineNotesAndFormulaPrefixesSafely() {
        val raw =
            "Date,Type,Category,Amount,Currency,Note,Reference\n" +
                "2026-12-28,expense,Food,-150.00,INR,\"Lunch, \"\"team\"\"\nfloor 2\",ref-1\n" +
                "2026-12-28,expense,Misc,40.00,INR,'=SUM(A1:A2),ref-2\n"
        val rows = CsvImportParser.parseLines(raw)
        assertEquals(2, rows.size)
        assertEquals("150.00", rows[0].amountInput)
        assertEquals("ref-1", rows[0].rowKey)
        assertEquals("Lunch, \"team\"\nfloor 2", rows[0].note)
        assertEquals("=SUM(A1:A2)", rows[1].note)
    }
}
