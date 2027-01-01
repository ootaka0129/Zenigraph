package com.zenigraph.source;

/**
 * 登録済みの取り込み元。CSVの発行元ごとの、読み取り方と締め日の設定。
 *
 * <p>除外条件は含めない。使わない一覧でも、取得することになるため。必要なときに {@link SourceService#findKeywords} で取得する。
 *
 * @param charset 文字コード。{@code UTF-8} か {@code Shift_JIS}。「-」を含む名前は {@code enum} の値にできないため、文字列で持つ
 * @param skipHeadRows 先頭の読み飛ばす行数。見出しの行は含まない
 * @param skipTailRows 末尾の読み飛ばす行数。合計の行は含まない
 * @param dateColumn 利用日の列の番号。ほかの列と同じく、1から数える
 * @param amountColumn 金額の列の番号
 * @param shopColumn 店名の列の番号
 * @param paymentSchedule 締め日と支払日。締め日のない取り込み元では null。3つの値をまとめて持ち、一部だけが空の状態を作れないようにする
 */
public record ImportSource(
        long id,
        String name,
        String charset,
        int skipHeadRows,
        boolean hasHeaderRow,
        int skipTailRows,
        boolean hasTotalRow,
        int dateColumn,
        int amountColumn,
        int shopColumn,
        ExpenseSign expenseSign,
        PaymentSchedule paymentSchedule) {}
