package com.zenigraph.csvimport;

import com.zenigraph.source.ExpenseSign;
import com.zenigraph.source.ImportSource;
import com.zenigraph.source.PaymentSchedule;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** CSVの読み取り方の設定。確かめたい項目だけを変えて、架空のCSVを読み取る。列は「利用日,店名,金額」の順とする。 */
final class CsvSetting {

    private String charset = "UTF-8";
    private int skipHeadRows;
    private boolean hasHeaderRow;
    private int skipTailRows;
    private boolean hasTotalRow;
    private ExpenseSign expenseSign = ExpenseSign.PLUS;
    private List<String> keywords = List.of();

    private CsvSetting() {}

    /** UTF-8で、すべての行を明細とし、支出をプラスで書く設定。除外条件はない。 */
    static CsvSetting detailsOnly() {
        return new CsvSetting();
    }

    CsvSetting charset(String newCharset) {
        charset = newCharset;
        return this;
    }

    /** 先頭と末尾の読み飛ばす行数を変える。 */
    CsvSetting skip(int headRows, int tailRows) {
        skipHeadRows = headRows;
        skipTailRows = tailRows;
        return this;
    }

    CsvSetting withHeaderRow() {
        hasHeaderRow = true;
        return this;
    }

    CsvSetting withTotalRow() {
        hasTotalRow = true;
        return this;
    }

    CsvSetting expenseSign(ExpenseSign newExpenseSign) {
        expenseSign = newExpenseSign;
        return this;
    }

    CsvSetting keywords(String... newKeywords) {
        keywords = List.of(newKeywords);
        return this;
    }

    /** 行を改行でつないだCSVを、UTF-8で読み取る。 */
    CsvResult read(String... lines) {
        return read(String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
    }

    /** CSVのバイト列を読み取る。 */
    CsvResult read(byte[] csv) {
        return CsvReader.read(csv, toSource(), keywords);
    }

    private ImportSource toSource() {
        return new ImportSource(
                1,
                "カードA",
                charset,
                skipHeadRows,
                hasHeaderRow,
                skipTailRows,
                hasTotalRow,
                1,
                3,
                2,
                expenseSign,
                new PaymentSchedule(20, 1, 5));
    }
}
