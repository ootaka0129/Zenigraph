package com.zenigraph.source;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * 締め日、支払月、支払日の組。利用日から、支払う月と日を計算する。
 *
 * <p>計算を2つのメソッドに分けているのは、CSVの取り込みで、利用者が支払月を確定した後に、支払日だけを計算するため。
 *
 * <p>設定画面の例を表示する {@code source-form.js} にも、同じ計算がある。変えるときは、両方を合わせて変える。
 *
 * @param closingDay 締め日（1〜31）。31は月末を表す
 * @param paymentMonthOffset 締めの月から何か月後に支払うか（0〜12）。0は当月
 * @param paymentDay 支払日（1〜31）。31は月末を表す
 */
public record PaymentSchedule(int closingDay, int paymentMonthOffset, int paymentDay) {

    /** 利用日から、支払う月を求める。締め日の当日までの利用はその月の締めに、翌日からの利用は翌月の締めに含まれる。 */
    public YearMonth paymentMonthOf(LocalDate usedOn) {
        YearMonth usedMonth = YearMonth.from(usedOn);
        boolean isAfterClosing = usedOn.isAfter(dayOrLastDay(usedMonth, closingDay));
        YearMonth closingMonth = isAfterClosing ? usedMonth.plusMonths(1) : usedMonth;
        return closingMonth.plusMonths(paymentMonthOffset);
    }

    /** 支払う月の中の、支払日を求める。土日と祝日でも、日付はずらさない。 */
    public LocalDate paymentDateIn(YearMonth paymentMonth) {
        return dayOrLastDay(paymentMonth, paymentDay);
    }

    /** 月の中の指定した日を返す。その月にない日は月末とするため、月末を表す31も、特別に扱わずに済む。 */
    private static LocalDate dayOrLastDay(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }
}
