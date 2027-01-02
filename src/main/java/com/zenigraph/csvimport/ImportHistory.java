package com.zenigraph.csvimport;

import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * 取り込みの履歴の画面に表示する、1件分の内容。
 *
 * @param entryCount 取り込んだ明細の件数。取り消した後も変わらない
 * @param total 取り込んだ明細の金額の合計。取り消した後も変わらない
 * @param importedAt 取り込んだ日時。日本時間
 */
public record ImportHistory(
        long id,
        String sourceName,
        YearMonth paymentMonth,
        int entryCount,
        long total,
        LocalDateTime importedAt,
        boolean isCanceled) {}
