package com.zenigraph.csvimport;

import com.zenigraph.category.Category;
import com.zenigraph.common.Months;
import com.zenigraph.source.ImportSource;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 確認中の取り込みの内容。CSVを読み取ってから登録するまで、セッションに1件だけ置く。
 *
 * <p>除外した行の店名など、登録に使わないCSVの内容は持たない。
 *
 * @param token 確認番号。画面に表示した内容と、セッションの内容が同じかを確かめるために使う
 * @param source 読み取りに使った取り込み元の設定。確認中に設定が変わっても、この値を使う
 * @param rows 明細。1件以上あり、番号の順に並ぶ
 * @param excludedCount 除外した行の件数
 * @param excludedTotal 除外した行の金額の合計。CSVに合計の行がなければ null
 * @param csvTotal CSVに書かれた合計。合計の行がなければ null
 */
public record ImportReview(
        String token,
        ImportSource source,
        List<Row> rows,
        int excludedCount,
        Long excludedTotal,
        Long csvTotal) {

    /**
     * 確認中の明細1件分。
     *
     * @param row 明細だけを1から数えた番号。CSVの行番号とは違う
     * @param shopName 店名。なければ null
     * @param category 割り当てたカテゴリ
     * @param isAmountMaybeSplit 金額が「,」で2つの列に分かれ、一部だけを読み取ったおそれがあるか
     */
    public record Row(
            int row,
            LocalDate usedOn,
            int amount,
            String shopName,
            Category category,
            boolean isAmountMaybeSplit) {}

    /** 明細の金額の合計。 */
    public long detailTotal() {
        return rows.stream().mapToLong(Row::amount).sum();
    }

    /** 明細と除外した行を合わせた、CSVの合計と比べる金額。合計の行があるときだけ使う。 */
    public long checkedTotal() {
        return detailTotal() + excludedTotal;
    }

    /** CSVに合計の行があるかを調べる。なければ、合計を確かめられない。 */
    public boolean hasCsvTotal() {
        return csvTotal != null;
    }

    /** 読み取った金額の合計が、CSVの合計と同じかを調べる。合計の行があるときだけ使う。 */
    public boolean isTotalMatched() {
        return checkedTotal() == csvTotal;
    }

    /** CSVに合計の行があり、読み取った金額の合計と違うかを調べる。違えば、登録できない。 */
    public boolean isTotalMismatched() {
        return hasCsvTotal() && !isTotalMatched();
    }

    /** 金額が「,」で分かれているおそれのある明細を数える。 */
    public long splitAmountCount() {
        return rows.stream().filter(Row::isAmountMaybeSplit).count();
    }

    /** 最も古い利用日。 */
    public LocalDate firstUsedOn() {
        return rows.stream().map(Row::usedOn).min(Comparator.naturalOrder()).orElseThrow();
    }

    /** 最も新しい利用日。 */
    public LocalDate lastUsedOn() {
        return rows.stream().map(Row::usedOn).max(Comparator.naturalOrder()).orElseThrow();
    }

    /**
     * 支払月の初期値を求める。明細ごとに計算した支払月のうち、最も件数の多い月とし、同じ件数なら新しい月とする。
     *
     * @return アプリで扱う範囲の外の月になれば null
     */
    public YearMonth initialPaymentMonth() {
        Map<YearMonth, Long> countsByMonth =
                rows.stream()
                        .map(row -> source.paymentSchedule().paymentMonthOf(row.usedOn()))
                        .collect(Collectors.groupingBy(month -> month, Collectors.counting()));
        Comparator<Map.Entry<YearMonth, Long>> byCountThenMonth =
                Map.Entry.<YearMonth, Long>comparingByValue()
                        .thenComparing(Map.Entry.comparingByKey());
        YearMonth month =
                countsByMonth.entrySet().stream().max(byCountThenMonth).orElseThrow().getKey();
        return Months.contains(month) ? month : null;
    }
}
