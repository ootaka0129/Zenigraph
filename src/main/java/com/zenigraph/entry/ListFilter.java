package com.zenigraph.entry;

import com.zenigraph.common.Months;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.function.LongPredicate;
import java.util.regex.Pattern;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 編集や削除の後に戻る、一覧の絞り込み。
 *
 * <p>年月や数の型ではなく、文字列のまま受け取る。型を付けると、値が壊れているときに保存の前で400になり、入力した内容が失われるため。
 *
 * @param listMonth 年月（{@code yyyy-MM}）。送られなければ null
 * @param listBasis 基準（{@link Basis} の名前）。送られなければ null
 * @param listCategoryId カテゴリの番号。すべてのカテゴリなら、空文字か null
 */
public record ListFilter(String listMonth, String listBasis, String listCategoryId) {

    /** データベースの番号（{@code bigint}）に必ず入る桁数の数字 */
    private static final Pattern ID = Pattern.compile("[0-9]{1,18}");

    /**
     * 戻り先のURLを作る。値が1つでも正しくなければ、支払日の月の支払いベースの一覧とする。
     *
     * <p>絞り込みを保つのは、「未分類」だけに絞り込んで、続けて直せるようにするため。受け取った値は、確認してからURLに入れる。
     *
     * @param paidOn 保存した後か、削除した明細の支払日
     * @param categoryExists カテゴリが存在するかを調べる処理
     */
    public String toListUrl(LocalDate paidOn, LongPredicate categoryExists) {
        if (isValidMonth() && isValidBasis() && isValidCategory(categoryExists)) {
            return listUrl(listMonth, listBasis, hasCategory() ? listCategoryId : null);
        }
        return listUrl(YearMonth.from(paidOn).toString(), Basis.PAID.name(), null);
    }

    /** 年月があり、アプリで扱う範囲の中かを調べる。 */
    private boolean isValidMonth() {
        if (listMonth == null) {
            return false;
        }
        try {
            Months.parse(listMonth);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 基準があり、選択肢のどれかと一致するかを調べる。 */
    private boolean isValidBasis() {
        return Arrays.stream(Basis.values()).anyMatch(basis -> basis.name().equals(listBasis));
    }

    /** カテゴリの指定がないか、存在するカテゴリかを調べる。 */
    private boolean isValidCategory(LongPredicate categoryExists) {
        if (!hasCategory()) {
            return true;
        }
        return ID.matcher(listCategoryId).matches()
                && categoryExists.test(Long.parseLong(listCategoryId));
    }

    /** カテゴリの指定があるかを調べる。「すべてのカテゴリ」では、空文字が送られる。 */
    private boolean hasCategory() {
        return listCategoryId != null && !listCategoryId.isEmpty();
    }

    /**
     * 一覧のURLを作る。
     *
     * @param categoryId null なら、URLに付けない
     */
    private static String listUrl(String month, String basis, String categoryId) {
        UriComponentsBuilder url =
                UriComponentsBuilder.fromPath(EntryController.LIST_URL)
                        .queryParam("month", month)
                        .queryParam("basis", basis);
        if (categoryId != null) {
            url.queryParam("categoryId", categoryId);
        }
        return url.toUriString();
    }
}
