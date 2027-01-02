package com.zenigraph.csvimport;

import com.zenigraph.category.Category;
import com.zenigraph.entry.ManualExpense;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 登録する内容。確認中の明細に、利用者が選んだ内容と、今の手入力の明細との重なりを合わせたもの。
 *
 * <p>画面に表示した内容と登録する内容がずれないよう、確認画面の表示と登録の両方で使う。
 *
 * @param rows すべての明細。登録しないものも含む
 */
public record ImportPlan(List<Row> rows) {

    /**
     * 明細1件分。
     *
     * @param detail CSVから読み取った内容
     * @param category 変更を反映したカテゴリ
     * @param manualExpenses 重なる手入力の明細。なければ空の一覧
     * @param isIncluded 登録するか
     * @param change 画面に表示した重なりからの変化。変わっていなければ null
     */
    public record Row(
            ImportReview.Row detail,
            Category category,
            List<ManualExpense> manualExpenses,
            boolean isIncluded,
            OverlapChange change) {

        /** 手入力の明細と重なるかを調べる。重なる明細だけ、登録するかを選べる。 */
        public boolean hasOverlap() {
            return !manualExpenses.isEmpty();
        }
    }

    /**
     * 確認中に変わった、手入力の明細との重なりの種類。文言は、{@code messages.properties} の {@code import.overlapChange.} に書く。
     */
    public enum OverlapChange {
        /** 重ならなかった明細が、重なるようになった */
        ADDED,
        /** 重なっていた明細が、重ならなくなった */
        REMOVED,
        /** 重なる手入力の明細が、別のものに変わった */
        REPLACED
    }

    /**
     * 登録する内容を作る。
     *
     * @param overlaps 明細の番号ごとの、今の重なる手入力の明細。重ならない明細の番号は含まない
     */
    static ImportPlan of(
            ImportReview review,
            ImportSelection selection,
            Map<Integer, List<ManualExpense>> overlaps) {
        List<Row> rows = new ArrayList<>();
        for (ImportReview.Row detail : review.rows()) {
            List<ManualExpense> manualExpenses = overlaps.getOrDefault(detail.row(), List.of());
            OverlapChange change =
                    changeBetween(
                            selection.shownOverlaps().getOrDefault(detail.row(), Set.of()),
                            ImportSelection.idsOf(manualExpenses));
            // 新しく重なった明細は、画面で選べなかったため、チェックを付けて表示する
            boolean isIncluded =
                    manualExpenses.isEmpty()
                            || change == OverlapChange.ADDED
                            || selection.includedRows().contains(detail.row());
            rows.add(
                    new Row(
                            detail,
                            selection.categoryOf(detail),
                            manualExpenses,
                            isIncluded,
                            change));
        }
        return new ImportPlan(List.copyOf(rows));
    }

    /**
     * 1件の明細の、画面に表示した重なりと、今の重なりの違いを調べる。
     *
     * @param shownIds 画面に表示した、手入力の明細の番号
     * @param currentIds 今の、手入力の明細の番号
     * @return 同じなら null
     */
    private static OverlapChange changeBetween(Set<Long> shownIds, Set<Long> currentIds) {
        if (shownIds.equals(currentIds)) {
            return null;
        }
        if (shownIds.isEmpty()) {
            return OverlapChange.ADDED;
        }
        return currentIds.isEmpty() ? OverlapChange.REMOVED : OverlapChange.REPLACED;
    }

    /** 登録する明細を返す。 */
    public List<Row> includedRows() {
        return rows.stream().filter(Row::isIncluded).toList();
    }

    /** 重なるため、利用者が登録しないことにした明細を返す。 */
    public List<Row> leftOutRows() {
        return rows.stream().filter(row -> !row.isIncluded()).toList();
    }

    /** 明細の金額の合計。 */
    public static long totalOf(List<Row> rows) {
        return rows.stream().mapToLong(row -> row.detail().amount()).sum();
    }

    /** 手入力の明細と重なる明細を数える。 */
    public long overlapCount() {
        return rows.stream().filter(Row::hasOverlap).count();
    }

    /** 確認中に重なりが変わった明細を、変わり方ごとに数える。変わっていなければ空を返す。 */
    public Map<OverlapChange, Integer> countChanges() {
        Map<OverlapChange, Integer> counts = new EnumMap<>(OverlapChange.class);
        for (Row row : rows) {
            if (row.change() != null) {
                counts.merge(row.change(), 1, Integer::sum);
            }
        }
        return counts;
    }
}
