package com.subdebt.nativeapp.export

import com.subdebt.nativeapp.data.DomainCsvImportRow
import java.security.MessageDigest

object CsvImportParser {
    fun parseLines(
        rawCsv: String,
        defaultCurrency: String = "INR",
    ): List<DomainCsvImportRow> {
        val records = splitRfc4180(rawCsv)
        if (records.size <= 1) return emptyList()
        val header = records.first().map { it.trim().lowercase() }
        val dateIdx = header.indexOfFirst { it == "date" || it == "effective_date" }.takeIf { it >= 0 } ?: 0
        val typeIdx = header.indexOfFirst { it == "type" || it == "kind" }.takeIf { it >= 0 } ?: 1
        val catIdx = header.indexOfFirst { it == "category" }.takeIf { it >= 0 } ?: 2
        val amtIdx = header.indexOfFirst { it == "amount" }.takeIf { it >= 0 } ?: 3
        val curIdx = header.indexOfFirst { it == "currency" }
        val noteIdx = header.indexOfFirst { it == "note" || it == "description" }
        val refIdx = header.indexOfFirst { it == "reference" || it == "id" }

        return records.drop(1).mapIndexedNotNull { idx, cols ->
            if (cols.all { it.isBlank() }) return@mapIndexedNotNull null
            val date = cols.getOrNull(dateIdx).orEmpty().trim()
            val kind =
                cols
                    .getOrNull(typeIdx)
                    .orEmpty()
                    .trim()
                    .ifBlank { "expense" }
            val cat =
                cols
                    .getOrNull(catIdx)
                    .orEmpty()
                    .trim()
                    .ifBlank { "General" }
            val amtRaw =
                cols
                    .getOrNull(amtIdx)
                    .orEmpty()
                    .trim()
                    .removePrefix("-")
            val cur =
                if (curIdx >= 0) {
                    cols
                        .getOrNull(curIdx)
                        .orEmpty()
                        .trim()
                        .ifBlank { defaultCurrency }
                } else {
                    defaultCurrency
                }
            val note =
                if (noteIdx >= 0) {
                    cols
                        .getOrNull(noteIdx)
                        ?.trim()
                        ?.removePrefix("'")
                        ?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            val ref = if (refIdx >= 0) cols.getOrNull(refIdx)?.trim().orEmpty() else ""
            val rowKey = if (ref.isNotBlank()) ref else sha256Short("$idx|$date|$kind|$cat|$amtRaw|$cur|${note.orEmpty()}")
            DomainCsvImportRow(rowKey, date, kind, cur.uppercase(), amtRaw, cat, note)
        }
    }

    private fun splitRfc4180(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\r' -> Unit
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }

    private fun sha256Short(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
