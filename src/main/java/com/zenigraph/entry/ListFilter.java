package com.zenigraph.entry;

import com.zenigraph.common.Months;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.function.LongPredicate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 編集や削除の後に戻る、一覧の絞り込み。
 *
 * <p>値が壊れていても、入力した内容を失わずに保存できるよう、文字列のまま受け取る。
 */
public record ListFilter(String listMonth, String listBasis, String listCategoryId) {

    /** 戻り先のURLを作る。値が正しくなければ、支払日の月の支払いベースの一覧とする。 */
    public String toListUrl(LocalDate paidOn, LongPredicate categoryExists) {
        if (isValid(categoryExists)) {
            return listUrl(listMonth, listBasis, hasCategory() ? listCategoryId : null);
        }
        return listUrl(YearMonth.from(paidOn).toString(), Basis.PAID.name(), null);
    }

    private boolean isValid(LongPredicate categoryExists) {
        return isValidMonth()
                && Arrays.stream(Basis.values()).anyMatch(basis -> basis.name().equals(listBasis))
                && (!hasCategory()
                        || (listCategoryId.matches("[0-9]{1,18}")
                                && categoryExists.test(Long.parseLong(listCategoryId))));
    }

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

    private boolean hasCategory() {
        return listCategoryId != null && !listCategoryId.isEmpty();
    }

    private static String listUrl(String month, String basis, String categoryId) {
        UriComponentsBuilder url =
                UriComponentsBuilder.fromPath("/entries")
                        .queryParam("month", month)
                        .queryParam("basis", basis);
        if (categoryId != null) {
            url.queryParam("categoryId", categoryId);
        }
        return url.toUriString();
    }
}
