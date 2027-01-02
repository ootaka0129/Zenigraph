package com.zenigraph.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ホームのHTML。3つの表の中身は SummaryControllerTest で、画面の動きはブラウザで確かめる。 */
class HomeControllerTest extends WebTest {

    private static final String GUIDE = "まだ明細がありません</h2>";

    private static final Pattern CHECKED_BASIS =
            Pattern.compile("name=\"(\\w+)\" value=\"(\\w+)\" checked");
    private static final Pattern IMPORT_STATUS =
            Pattern.compile("<td class=\"shop\">(.*?)</td>\\s*<td>(.*?)</td>");

    // T-H01（時計は日本時間の2030-04-01 0:30。UTCでは3月）
    @Test
    void 何も指定しなければ_日本時間の今月を_表ごとの初めの基準で表示する() throws Exception {
        data.source("カードA");

        String html = home("");

        assertThat(html)
                .contains("<title>ホーム - Zenigraph</title>", "value=\"2030-04\"", "4月の明細を見る")
                .contains("href=\"/?month=2030-03\"", "href=\"/?month=2030-05\"")
                .contains("id=\"balance\"", "id=\"category\"", "id=\"trend\"", "/js/home.js");
        assertThat(checkedBases(html))
                .containsExactly("balance=PAID", "category=USED", "trend=PAID");
    }

    @Test
    void 指定した月と基準で表示する() throws Exception {
        data.source("カードA");

        String html =
                home(
                        "?month=2029-12&balance=USED&category=PAID&trend=USED&trendBefore=PAID&trendCategoryId="
                                + data.food());

        assertThat(html).contains("value=\"2029-12\"", "12月の明細を見る");
        assertThat(checkedBases(html))
                .containsExactly("balance=USED", "category=PAID", "trend=USED");
    }

    // T-H02
    @Test
    void 明細も取り込み元もなければ_案内だけを表示し_集計を取得しない() throws Exception {
        assertThat(home(""))
                .contains(GUIDE, "href=\"/entries/new\"", "href=\"/sources/new\"")
                .doesNotContain(
                        "id=\"balance\"", "type=\"month\"", "取り込みの状況", "home.js", "chart.umd");
    }

    // T-H02、T-H05
    @Test
    void 明細か取り込み元の_片方だけでもあれば_通常の表示にする() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店");
        assertThat(home("")).contains("id=\"balance\"").doesNotContain(GUIDE, "取り込みの状況");

        data.clean();
        data.source("カードA");
        assertThat(home("")).contains("id=\"balance\"", "取り込みの状況").doesNotContain(GUIDE);
    }

    // T-H06
    @Test
    void 表はJavaScriptが動くまで隠し_動かないときのための案内を入れる() throws Exception {
        data.source("カードA");

        assertThat(home(""))
                .containsPattern("<div id=\"summary\" data-needs-script hidden")
                .containsPattern(
                        "<noscript><p[^>]*>集計とグラフを表示するには、ブラウザのJavaScriptを有効にしてください。</p></noscript>");
    }

    // T-H02
    @Test
    void 削除済みの明細だけなら_案内だけを表示する() throws Exception {
        data.markDeleted(data.manual("2030-04-13", 1350, "見本青果店"));

        assertThat(home("")).contains(GUIDE).doesNotContain("id=\"balance\"");
    }

    // T-H03
    @Test
    void 絞り込むカテゴリが_数字でなければ400_存在しないか収入なら404にする() throws Exception {
        assertStatus("trendCategoryId", "x", 400);
        assertStatus("trendCategoryId", "999999", 404);
        assertStatus("trendCategoryId", String.valueOf(data.salary()), 404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"month", "balance", "category", "trend", "trendBefore"})
    void 年月と基準が正しくなければ400にする(String name) throws Exception {
        assertStatus(name, "x", 400);
    }

    @Test
    void 空文字は指定なしとして扱う() throws Exception {
        data.source("カードA");

        String html = home("?month=&balance=&category=&trend=&trendCategoryId=&trendBefore=");

        assertThat(html).contains("value=\"2030-04\"");
        assertThat(checkedBases(html))
                .containsExactly("balance=PAID", "category=USED", "trend=PAID");
    }

    @Test
    void 扱える範囲の端では_前後の月へのボタンを押せない() throws Exception {
        data.source("カードA");

        assertThat(home("?month=2000-01"))
                .contains("disabled aria-label=\"前の月\"", "month=2000-02")
                .doesNotContain("disabled aria-label=\"次の月\"", "1999-12");
        assertThat(home("?month=2099-12"))
                .contains("disabled aria-label=\"次の月\"", "month=2099-11")
                .doesNotContain("disabled aria-label=\"前の月\"", "2100-01");
    }

    // T-H04
    @Test
    void 取り込み元ごとに_取り消していない最も新しい支払月を表示する() throws Exception {
        long active = data.source("カードA");
        data.importedFrom(active, "2030-03-10", "2030-04-05", 1000, "見本書店");
        data.importedFrom(active, "2030-04-10", "2030-05-05", 1000, "見本書店");
        data.importedFrom(active, "2030-05-10", "2030-06-05", 1000, "見本書店");
        cancelImport(active, "2030-06-01");
        long canceled = data.source("カードB");
        data.importedFrom(canceled, "2030-04-10", "2030-05-05", 1000, "見本書店");
        cancelImport(canceled, "2030-05-01");
        data.source("コード決済C");

        assertThat(importStatuses(home("")))
                .containsExactly("カードA: 2030年5月支払い分まで", "カードB: まだ取り込んでいません", "コード決済C: まだ取り込んでいません");
    }

    @Test
    void 取り込み元の名前を_HTMLとして扱わない() throws Exception {
        data.source("<b>カードB</b>");

        assertThat(home("")).contains("&lt;b&gt;カードB&lt;/b&gt;").doesNotContain("<b>カードB");
    }

    private String home(String query) throws Exception {
        return html(get("/" + query));
    }

    private void assertStatus(String name, String value, int expected) throws Exception {
        mockMvc.perform(get("/").param(name, value)).andExpect(status().is(expected));
    }

    /** 選ばれている基準を、表の順に「項目の名前=基準」で返す。 */
    private static List<String> checkedBases(String html) {
        return CHECKED_BASIS
                .matcher(html)
                .results()
                .map(basis -> basis.group(1) + "=" + basis.group(2))
                .toList();
    }

    /** 取り込みの状況を、表示した順に「取り込み元の名前: 状況」で返す。 */
    private static List<String> importStatuses(String html) {
        return IMPORT_STATUS
                .matcher(html)
                .results()
                .map(row -> row.group(1) + ": " + row.group(2))
                .toList();
    }

    private void cancelImport(long sourceId, String paymentMonth) {
        data.jdbc()
                .sql(
                        """
                        UPDATE imports SET canceled_at = now()
                        WHERE import_source_id = ? AND payment_month = ?::date
                        """)
                .params(sourceId, paymentMonth)
                .update();
    }
}
