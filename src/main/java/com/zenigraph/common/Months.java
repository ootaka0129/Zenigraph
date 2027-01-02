package com.zenigraph.common;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** アプリで扱う年月の範囲と、文字列からの変換。範囲を決めているのは、年の打ち間違いで、見つからない月に明細が入るのを防ぐため。 */
public final class Months {

    public static final YearMonth MIN = YearMonth.of(2000, 1);
    public static final YearMonth MAX = YearMonth.of(2099, 12);

    /** 扱える最初の日 */
    public static final LocalDate FIRST_DATE = MIN.atDay(1);

    /** 扱える最後の日 */
    public static final LocalDate LAST_DATE = MAX.atEndOfMonth();

    private Months() {}

    /**
     * {@code yyyy-MM} を変換する。URLとフォームで同じ範囲にするため、どちらでもこの処理を使う。
     *
     * @throws IllegalArgumentException 形式が違うか、範囲の外のとき。入力された値がログに出ないよう、メッセージに含めない
     */
    public static YearMonth parse(String text) {
        YearMonth month;
        try {
            month = YearMonth.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("年月の形式が正しくありません");
        }
        if (!contains(month)) {
            throw new IllegalArgumentException("年月が範囲の外です");
        }
        return month;
    }

    /** アプリで扱う範囲の年月かを調べる。 */
    public static boolean contains(YearMonth month) {
        return !month.isBefore(MIN) && !month.isAfter(MAX);
    }
}
