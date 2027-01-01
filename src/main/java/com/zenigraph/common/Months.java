package com.zenigraph.common;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** アプリで扱う年月の範囲と、文字列からの変換。URLとフォームの両方で使う。 */
public final class Months {

    public static final YearMonth MIN = YearMonth.of(2000, 1);
    public static final YearMonth MAX = YearMonth.of(2099, 12);

    private Months() {}

    /**
     * {@code yyyy-MM} を変換する。
     *
     * @throws IllegalArgumentException 形式が違うか、範囲の外のとき。入力された値はメッセージに含めない
     */
    public static YearMonth parse(String text) {
        YearMonth month;
        try {
            month = YearMonth.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("年月の形式が正しくありません");
        }
        if (month.isBefore(MIN) || month.isAfter(MAX)) {
            throw new IllegalArgumentException("年月が範囲の外です");
        }
        return month;
    }
}
