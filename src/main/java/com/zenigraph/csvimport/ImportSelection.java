package com.zenigraph.csvimport;

import com.zenigraph.category.Category;
import com.zenigraph.entry.ManualExpense;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 確認画面で利用者が選んだ内容。カテゴリの変更と、重なる明細を登録するか。
 *
 * @param categoriesByShopName 店名ごとの、変更したカテゴリ
 * @param categoriesByRow 店名のない明細の番号ごとの、変更したカテゴリ
 * @param shownOverlaps 明細の番号ごとの、画面に表示した、重なる手入力の明細の番号
 * @param includedRows 重なる明細のうち、登録するものの番号
 */
public record ImportSelection(
        Map<String, Category> categoriesByShopName,
        Map<Integer, Category> categoriesByRow,
        Map<Integer, Set<Long>> shownOverlaps,
        Set<Integer> includedRows) {

    /** データベースの番号（{@code bigint}）に必ず入る桁数の、1以上の整数 */
    private static final String NUMBER = "[1-9][0-9]{0,17}";

    private static final Pattern ROW = Pattern.compile(NUMBER);
    private static final Pattern ROW_AND_ID = Pattern.compile("(" + NUMBER + "):(" + NUMBER + ")");

    /** 明細と、それに組み合わせて送られた番号。 */
    private record RowAndId(ImportReview.Row row, long id) {}

    /** 確認画面を初めて開いたときの内容を作る。カテゴリは変更せず、重なる明細もすべて登録する。 */
    static ImportSelection initial(Map<Integer, List<ManualExpense>> overlaps) {
        Map<Integer, Set<Long>> shownOverlaps =
                overlaps.entrySet().stream()
                        .collect(
                                Collectors.toMap(
                                        Map.Entry::getKey, overlap -> idsOf(overlap.getValue())));
        return new ImportSelection(Map.of(), Map.of(), shownOverlaps, overlaps.keySet());
    }

    /**
     * 送られた文字列を、確認中の内容と照らし合わせて読み取る。
     *
     * @param expenseCategories 番号ごとの、支出のカテゴリ
     * @throws IllegalArgumentException 形式の誤りや、存在しない明細など、画面の操作では送られない値があるとき。送られた値は、メッセージに含めない
     */
    static ImportSelection parse(
            ImportForm form, ImportReview review, Map<Long, Category> expenseCategories) {
        Map<String, Category> categoriesByShopName = new HashMap<>();
        Map<Integer, Category> categoriesByRow = new HashMap<>();
        for (String text : form.getCategoryChanges()) {
            RowAndId change = parseRowAndId(text, review);
            Category category = expenseCategories.get(change.id());
            require(category != null, "支出のカテゴリではありません");
            String shopName = change.row().shopName();
            Category previous =
                    shopName == null
                            ? categoriesByRow.put(change.row().row(), category)
                            : categoriesByShopName.put(shopName, category);
            require(previous == null, "同じ店名のカテゴリが2つ以上あります");
        }

        Map<Integer, Set<Long>> shownOverlaps = new HashMap<>();
        for (String text : form.getShownOverlaps()) {
            RowAndId overlap = parseRowAndId(text, review);
            shownOverlaps
                    .computeIfAbsent(overlap.row().row(), row -> new HashSet<>())
                    .add(overlap.id());
        }

        Set<Integer> includedRows = new HashSet<>();
        for (String text : form.getIncludedRows()) {
            require(ROW.matcher(text).matches(), "明細の番号の形式が正しくありません");
            int row = findRow(text, review).row();
            require(shownOverlaps.containsKey(row), "重ならない明細が選ばれています");
            includedRows.add(row);
        }
        return new ImportSelection(
                categoriesByShopName, categoriesByRow, shownOverlaps, includedRows);
    }

    /** 明細に付けるカテゴリを返す。同じ店名の明細には、そのうち1件で変更したカテゴリを付ける。変更がなければ、割り当てたカテゴリとする。 */
    Category categoryOf(ImportReview.Row row) {
        if (row.shopName() == null) {
            return categoriesByRow.getOrDefault(row.row(), row.category());
        }
        return categoriesByShopName.getOrDefault(row.shopName(), row.category());
    }

    /** 手入力の明細から、番号だけを取り出す。 */
    static Set<Long> idsOf(List<ManualExpense> manualExpenses) {
        return manualExpenses.stream().map(ManualExpense::id).collect(Collectors.toSet());
    }

    /** 「明細の番号:番号」を読み取る。 */
    private static RowAndId parseRowAndId(String text, ImportReview review) {
        Matcher matcher = ROW_AND_ID.matcher(text);
        require(matcher.matches(), "明細の番号と番号の組の形式が正しくありません");
        return new RowAndId(findRow(matcher.group(1), review), Long.parseLong(matcher.group(2)));
    }

    /** 番号の明細を返す。明細は、番号の順に1から並んでいる。 */
    private static ImportReview.Row findRow(String number, ImportReview review) {
        long row = Long.parseLong(number);
        require(row <= review.rows().size(), "明細がありません");
        return review.rows().get(Math.toIntExact(row) - 1);
    }

    /** 条件に合わなければ、{@link IllegalArgumentException} にする。 */
    private static void require(boolean isValid, String reason) {
        if (!isValid) {
            throw new IllegalArgumentException(reason);
        }
    }
}
