package com.zenigraph.home;

import java.time.LocalDate;

/**
 * データベースから取り出した、明細がある1か月分の収入と支出の合計。{@link TrendMonth} を作るために使う。
 *
 * @param month その月の1日。{@code YearMonth} では、データベースから受け取れない
 */
public record TrendRecord(LocalDate month, long income, long expense) {}
