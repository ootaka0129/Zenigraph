package com.zenigraph.csvimport;

import com.zenigraph.support.FormRequest;
import java.util.regex.Pattern;

/** 確認画面の「登録する」の送信。画面のHTMLにある値をそのまま送るため、変えなければ、JavaScriptを使わない送信と同じになる。 */
final class ImportRequest extends FormRequest<ImportRequest> {

    private static final Pattern TOKEN = Pattern.compile("name=\"token\" value=\"([^\"]*)\"");
    private static final Pattern OVERLAP = Pattern.compile("name=\"overlap\" value=\"([^\"]*)\"");
    private static final Pattern CHECKED_INCLUDE =
            Pattern.compile("name=\"include\" value=\"([^\"]*)\"[^>]* checked=\"checked\"");

    private ImportRequest() {}

    /** 表示中の確認画面の内容を、そのまま送る。 */
    static ImportRequest of(String html) {
        return new ImportRequest()
                .with("token", valuesOf(TOKEN, html)[0])
                .with("paymentMonth", ImportTest.shownMonth(html))
                .withAll("overlap", valuesOf(OVERLAP, html))
                .withAll("include", checkedRows(html));
    }

    /** 確認画面でチェックの付いた明細の番号を返す。 */
    static String[] checkedRows(String html) {
        return valuesOf(CHECKED_INCLUDE, html);
    }

    /** 変更したカテゴリを、JavaScriptが作るものと同じ形で送る。 */
    ImportRequest category(int row, long categoryId) {
        return with("category", row + ":" + categoryId);
    }

    /** 支払月を変える。 */
    ImportRequest month(String month) {
        return with("paymentMonth", month);
    }

    private static String[] valuesOf(Pattern pattern, String html) {
        return pattern.matcher(html)
                .results()
                .map(result -> result.group(1))
                .toArray(String[]::new);
    }
}
