package com.zenigraph.home;

import com.zenigraph.entry.Basis;
import java.time.YearMonth;
import java.util.List;

/**
 * カテゴリ別の支出のJSON。
 *
 * @param categories 合計の大きい順。その月に支出がなければ空の一覧
 */
public record CategoryTotals(YearMonth month, Basis basis, List<CategoryTotal> categories) {}
