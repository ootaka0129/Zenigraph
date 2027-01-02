package com.zenigraph.home;

import com.zenigraph.category.Category;
import com.zenigraph.category.CategoryService;
import com.zenigraph.category.EntryType;
import com.zenigraph.common.NotFound;
import com.zenigraph.entry.Basis;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** ホームの集計。月から期間を求め、データベースで合計した値を、画面に返す形にする。 */
@Service
@RequiredArgsConstructor
public class SummaryService {

    /** 推移に表示する月の数 */
    private static final int TREND_MONTHS = 12;

    private final SummaryMapper summaryMapper;
    private final CategoryService categoryService;

    /** 有効な明細か取り込み元が、1件でもあるかを調べる。どちらもなければ、ホームには集計の代わりに案内を表示する。 */
    public boolean hasData() {
        return summaryMapper.hasData();
    }

    /** 1か月の収入、支出、差額を返す。明細がない月は、すべて0とする。 */
    public Balance getBalance(YearMonth month, Basis basis) {
        BalanceRecord totals =
                summaryMapper.findBalance(basis, month.atDay(1), firstDayAfter(month));
        return new Balance(
                month,
                basis,
                totals.income(),
                totals.expense(),
                totals.income() - totals.expense());
    }

    /** 1か月の支出を、カテゴリごとに合計して、大きい順に返す。 */
    public CategoryTotals getCategoryTotals(YearMonth month, Basis basis) {
        List<CategoryTotal> totals =
                summaryMapper.findCategoryTotals(basis, month.atDay(1), firstDayAfter(month));
        return new CategoryTotals(month, basis, totals);
    }

    /**
     * 直近12か月の収入と支出を、月ごとに返す。明細がない月は0で補い、必ず12件にする。
     *
     * @param lastMonth 最後の月
     * @param categoryId 指定すると、そのカテゴリの支出だけを集計し、収入は返さない。null なら絞り込まない
     * @throws ResponseStatusException カテゴリが存在しないか、収入のカテゴリのとき（404）
     */
    public Trend getTrend(YearMonth lastMonth, Basis basis, Long categoryId) {
        Trend.SelectedCategory selected = null;
        if (categoryId != null) {
            Category category = getExpenseCategory(categoryId);
            selected = new Trend.SelectedCategory(category.id(), category.name());
        }
        YearMonth firstMonth = lastMonth.minusMonths(TREND_MONTHS - 1);
        Map<YearMonth, TrendRecord> recordsByMonth =
                summaryMapper
                        .findTrend(basis, firstMonth.atDay(1), firstDayAfter(lastMonth), categoryId)
                        .stream()
                        .collect(
                                Collectors.toMap(
                                        record -> YearMonth.from(record.month()),
                                        Function.identity()));
        boolean hasIncome = categoryId == null;
        List<TrendMonth> months =
                Stream.iterate(firstMonth, month -> month.plusMonths(1))
                        .limit(TREND_MONTHS)
                        .map(month -> toTrendMonth(month, recordsByMonth.get(month), hasIncome))
                        .toList();
        return new Trend(basis, selected, months);
    }

    /**
     * 支出のカテゴリを返す。推移は、支出のカテゴリだけで絞り込めるため。
     *
     * @throws ResponseStatusException カテゴリが存在しないか、収入のカテゴリのとき（404）
     */
    public Category getExpenseCategory(long id) {
        return categoryService
                .find(id)
                .filter(category -> category.entryType() == EntryType.EXPENSE)
                .orElseThrow(NotFound::exception);
    }

    /**
     * 推移の1か月分を作る。
     *
     * @param record その月の合計。明細がなければ null で、0とする
     * @param hasIncome 収入を含めるか。カテゴリで絞り込んでいるときは含めない
     */
    private static TrendMonth toTrendMonth(YearMonth month, TrendRecord record, boolean hasIncome) {
        long income = record == null ? 0 : record.income();
        long expense = record == null ? 0 : record.expense();
        return new TrendMonth(month, hasIncome ? income : null, expense);
    }

    /** 翌月の初日を返す。期間の終わりに使うと、月によって違う末日を計算せずに済む。 */
    private static LocalDate firstDayAfter(YearMonth month) {
        return month.plusMonths(1).atDay(1);
    }
}
