package com.zenigraph.csvimport;

import java.time.LocalDate;
import java.util.List;

/**
 * CSVを読み取った結果。取り込める明細か、読み取れない理由のどちらかを持つ。
 *
 * <p>読み取れない理由には、CSVの値を含めない。読み飛ばす行数の設定が違うと、契約者の情報が書かれた行を読み取ろうとすることがあるため。
 *
 * @param details 明細。CSVに書かれた順
 * @param excludedCount 除外条件で除いた行の件数
 * @param excludedTotal 除外した行の金額の合計。合計の行がない取り込み元では、金額を読み取らないため null
 * @param csvTotal CSVに書かれた合計。合計の行がない取り込み元では null
 * @param unreadableRows 読み取れない行。行番号の順。なければ空の一覧
 * @param failure 行ごとの誤りではなく、CSV全体を取り込めない理由。なければ null
 */
public record CsvResult(
        List<Detail> details,
        int excludedCount,
        Long excludedTotal,
        Long csvTotal,
        List<UnreadableRow> unreadableRows,
        Failure failure) {

    /** CSV全体を取り込めない結果を作る。 */
    static CsvResult failed(Failure failure) {
        return new CsvResult(List.of(), 0, null, null, List.of(), failure);
    }

    /** 読み取れない行がある結果を作る。一部だけを取り込めないよう、読み取れた明細は渡さない。 */
    static CsvResult unreadable(List<UnreadableRow> rows) {
        return new CsvResult(List.of(), 0, null, null, rows, null);
    }

    /** すべての行を読み取れて、取り込む明細もあるかを調べる。 */
    public boolean isReadable() {
        return failure == null && unreadableRows.isEmpty();
    }

    /**
     * CSVの明細1件分。
     *
     * @param amount 金額（円）。支出をプラス、返金などをマイナスにそろえた値
     * @param shopName 店名。空なら null
     * @param isAmountMaybeSplit 金額が「,」で2つの列に分かれ、一部だけを読み取ったおそれがあるか。CSVの値を残さないよう、次の列の値は持たない
     */
    public record Detail(
            LocalDate usedOn, int amount, String shopName, boolean isAmountMaybeSplit) {

        /** 金額が分かれているおそれの印を外した明細を返す。 */
        Detail withUnsplitAmount() {
            return new Detail(usedOn, amount, shopName, false);
        }
    }

    /**
     * CSV全体を取り込めない理由。
     *
     * @param rowNumber 原因の行の番号。行を特定できない理由では null
     */
    public record Failure(FailureReason reason, Integer rowNumber) {}

    /** CSV全体を取り込めない理由の種類。文言は、{@code messages.properties} の {@code import.failure.} に書く。 */
    public enum FailureReason {
        /** 設定した文字コードでは読めない文字がある */
        UNDECODABLE,
        /** 引用符の対応が正しくない */
        BROKEN_QUOTE,
        /** 読み飛ばす行、見出し、合計の行数の合計が、CSVの行数より多い */
        TOO_FEW_ROWS,
        /** 明細が1件もない */
        NO_DETAILS
    }

    /**
     * 読み取れない行。
     *
     * @param rowNumber CSVの先頭から、空行も含めて1から数えた番号
     * @param errors その行のすべての誤り
     */
    public record UnreadableRow(int rowNumber, List<ItemError> errors) {}

    /** 1つの項目を読み取れない理由。 */
    public record ItemError(Item item, ItemErrorReason reason) {}

    /** 誤りのあった項目。文言は、{@code messages.properties} の {@code import.item.} に書く。 */
    public enum Item {
        /** 1つの項目ではなく、行の列の並び */
        COLUMN,
        USED_ON,
        SHOP_NAME,
        AMOUNT
    }

    /** 項目を読み取れない理由の種類。文言は、{@code messages.properties} の {@code import.itemError.} に書く。 */
    public enum ItemErrorReason {
        /** 行の列の数が、設定した列の番号より少ない */
        COLUMN_MISSING,
        /** 見出しの最後の列より後ろに、値がある。項目がずれているおそれがあるため、この行のほかの理由は示さない */
        TOO_MANY_COLUMNS,
        /** 日付が空か、読み取れる4つの形式のどれでもない */
        DATE_UNREADABLE,
        /** 2月30日など、暦にない日付 */
        DATE_NOT_EXISTING,
        /** アプリで扱う範囲の外の日付 */
        DATE_OUT_OF_RANGE,
        SHOP_NAME_TOO_LONG,
        AMOUNT_MISSING,
        /** 金額が、読み取れる形（例: {@code -¥1,000円}）ではない */
        AMOUNT_UNREADABLE,
        AMOUNT_TOO_LARGE
    }
}
