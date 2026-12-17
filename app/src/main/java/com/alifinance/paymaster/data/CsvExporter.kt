package com.alifinance.paymaster.data

import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.core.database.model.TransactionRow
import java.io.Writer
import java.time.format.DateTimeFormatter

/**
 * RFC 4180 CSV. Amounts are written as plain decimals with a dot separator so spreadsheets in
 * any locale can parse them. A UTF-8 BOM is written so Excel opens Arabic text correctly.
 */
object CsvExporter {
    val HEADER = listOf(
        "id", "date", "type", "account", "currency", "amount", "signed_amount", "category", "subcategory",
        "note", "description", "transfer_counterpart", "project",
    )

    fun writeTransactions(rows: List<TransactionRow>, out: Writer, withBom: Boolean = true) {
        if (withBom) out.write("\uFEFF")
        out.write(HEADER.joinToString(",")); out.write("\r\n")
        val iso = DateTimeFormatter.ISO_LOCAL_DATE
        for (r in rows) {
            val line = listOf(
                r.id.toString(), r.date.format(iso), r.type.name, r.accountName, r.currencyCode,
                Money.toDecimal(r.amountMinor, r.currencyCode).toPlainString(),
                Money.toDecimal(r.signedAmountMinor, r.currencyCode).toPlainString(),
                r.categoryName.orEmpty(), r.subcategoryName.orEmpty(), r.note, r.description,
                r.counterpartAccountName.orEmpty(), r.projectName.orEmpty(),
            )
            out.write(line.joinToString(",") { escape(it) }); out.write("\r\n")
        }
        out.flush()
    }

    /** Summary block: one row per label/value pair, used by the report export. */
    fun writeSummary(lines: List<Pair<String, String>>, out: Writer) {
        out.write("\uFEFF")
        out.write("item,value\r\n")
        lines.forEach { (k, v) -> out.write(escape(k) + "," + escape(v) + "\r\n") }
        out.flush()
    }

    fun escape(value: String): String {
        // Neutralize spreadsheet formula injection.
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r" && value.toBigDecimalOrNull() == null) "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
