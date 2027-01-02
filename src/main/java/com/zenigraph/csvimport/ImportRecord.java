package com.zenigraph.csvimport;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * データベースから取り出した、取り込み1件分の値。画面には、{@link ImportHistory} に変えて渡す。
 *
 * @param paymentMonth 支払月の1日
 * @param entryCount 取り込んだ明細の件数。取り消した後も変わらない
 * @param total 取り込んだ明細の金額の合計。取り消した後も変わらない
 * @param canceledAt 取り消した日時。取り消していなければ null
 */
public record ImportRecord(
        long id,
        String sourceName,
        LocalDate paymentMonth,
        int entryCount,
        long total,
        OffsetDateTime importedAt,
        OffsetDateTime canceledAt) {}
