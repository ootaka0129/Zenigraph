package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 取り込みの履歴と取り消し。途中の失敗は ImportCancelFailureTest で確かめる。 */
class ImportHistoryTest extends ImportTest {

    private static final String SAME_IMPORTED = "日付、金額、店名が同じ明細が";

    private long sourceId;

    @BeforeEach
    void createSource() {
        sourceId = data.importableSource("カードA");
    }

    @Test
    void まだ取り込んでいなければ_案内だけを出す() throws Exception {
        assertThat(open("/imports"))
                .contains("まだ取り込んでいません。「CSVを取り込む」から始めてください。")
                .contains("<a class=\"btn\" href=\"/imports/new\">CSVを取り込む</a>")
                .contains("<a href=\"/imports\" aria-current=\"page\">CSV取り込み</a>")
                .doesNotContain("<table", "<noscript");
    }

    // T-I71
    @Test
    void 新しい順に並べ_取り消した行にも件数と合計を出し_取り消すは出さない() throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店", "2030/4/2,-300,");
        long canceled = lastImportId();
        cancel(canceled);
        register("2030-05", "2030/4/1,1200,見本書店");
        long active = lastImportId();
        setImportedAt(canceled, "2030-05-08T21:02:00+09");
        setImportedAt(active, "2030-05-08T21:14:00+09");

        String html = open("/imports");

        assertThat(rows(html))
                .containsExactly(
                        "カードA 2030年5月 1件 1,200円 2030/05/08 21:14 取り込み済み 取り消す",
                        "カードA 2030年5月 2件 700円 2030/05/08 21:02 取り消し済み");
        assertThat(html)
                .contains("action=\"/imports/" + active + "/cancel\"")
                .doesNotContain("action=\"/imports/" + canceled + "/cancel\"");
    }

    // T-I71。登録した順とは違う日時と、同じ日時。UTCでは前日になる日時も、日本時間で表示する
    @Test
    void 取り込んだ日時の新しい順に並べ_同じ日時なら後に登録したものを先にする() throws Exception {
        long first = importOf("2030-05-05", 1);
        long second = importOf("2030-06-05", 2);
        long third = importOf("2030-07-05", 3);
        setImportedAt(first, "2030-04-30T15:00:00Z");
        setImportedAt(second, "2030-04-30T14:59:00Z");
        setImportedAt(third, "2030-04-30T14:59:00Z");

        assertThat(rows(open("/imports")))
                .containsExactly(
                        "カードA 2030年5月 1件 1円 2030/05/01 00:00 取り込み済み 取り消す",
                        "カードA 2030年7月 1件 3円 2030/04/30 23:59 取り込み済み 取り消す",
                        "カードA 2030年6月 1件 2円 2030/04/30 23:59 取り込み済み 取り消す");
    }

    // 2件の合計が、integer の範囲を超える
    @Test
    void 合計が大きくても_正しく表示する() throws Exception {
        register("2030-05", "2030/4/1,2147483647,見本書店", "2030/4/2,2147483647,見本書店");

        assertThat(rows(open("/imports")).get(0)).contains(" 2件 4,294,967,294円 ");
    }

    @Test
    void 取り消す前の確認に_対象と件数と_編集も失われることを示す() throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店", "2030/4/2,2000,見本書店");

        assertThat(open("/imports"))
                .containsPattern(
                        "data-confirm=\"cancel-dialog\"\\s+data-summary=\"カードA　2030年5月支払い分　2件\"")
                .contains("<dialog id=\"cancel-dialog\"", "この取り込みを取り消しますか？")
                .contains("明細がまとめて一覧と集計から消えます。変更したカテゴリや備考も元に戻せません。")
                .contains("aria-label=\"カードA　2030年5月支払い分を取り消す\"");
    }

    // T-I77。JavaScriptが動かないと確認を出せないため、確認なしでは取り消せないようにする
    @Test
    void 取り消すは_JavaScriptが動くまで隠しておく() throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店");

        assertThat(open("/imports"))
                .containsPattern("<form method=\"post\" data-needs-script hidden[^>]*/cancel\"")
                .containsPattern("<noscript><p[^>]*>取り込みを取り消すには、ブラウザのJavaScriptを有効にしてください。");
    }

    @Test
    void 取り込み元の名前を_HTMLとして扱わない() throws Exception {
        long id = data.importableSource("<b>カードB</b>${7*7}");
        data.importedFrom(id, "2030-04-01", "2030-05-05", 1000, "見本書店");

        assertThat(open("/imports"))
                .contains("<td class=\"shop\">&lt;b&gt;カードB&lt;/b&gt;${7*7}</td>")
                .doesNotContain("<b>カードB");
    }

    // T-I72。集計は、次のテストで確かめる
    @Test
    void 取り消すと_明細が一覧_候補_重複の確認から消え_店名の記録は残る() throws Exception {
        long manual = data.manual("2030-04-09", 500, "見本青果店");
        importOf("2030-06-05", 600);
        String line = "2030/4/1,1000,見本書店";
        register(ImportRequest.of(confirmHtml(sourceId, line)).category(1, data.food()), "2030-05");
        long entry = lastEntryId();
        editImportedNote(entry, "架空の備考");
        assertThat(confirmHtml(sourceId, line)).contains(SAME_IMPORTED);
        assertThat(open("/imports")).contains("1件の明細を取り込みました。");

        cancel(lastImportId());

        assertThat(open("/imports")).contains("取り込みを取り消しました。</p>");
        assertThat(data.row(entry))
                .isEqualTo("EXPENSE|2030-04-01|2030-05-05|1000|見本書店|NULL|食費|架空の備考|削除");
        assertThat(open("/entries?month=2030-05")).contains("この条件の明細はありません。");
        assertThat(html(get("/api/shops?type=EXPENSE"))).contains("見本青果店").doesNotContain("見本書店");
        assertThat(confirmHtml(sourceId, line)).doesNotContain(SAME_IMPORTED);
        createSameManually();
        assertThat(data.shopCategories()).containsExactly("見本書店=食費");

        // 手入力と、ほかの取り込みの明細は変わらない
        assertThat(data.row(manual)).endsWith("|有効");
        assertThat(open("/entries?month=2030-06")).contains("1件</p>", "600円");
    }

    // T-I72、T-H21
    @Test
    void 取り込むと集計に加わり_取り消すと集計から消える() throws Exception {
        data.manual("2030-05-09", 500, "見本青果店");

        register("2030-05", "2030/4/1,1000,見本書店", "2030/4/2,-300,見本書店");

        assertExpense("2030-05", "PAID", 1200);
        assertExpense("2030-04", "USED", 700);

        cancel(lastImportId());

        assertExpense("2030-05", "PAID", 500);
        assertExpense("2030-04", "USED", 0);
    }

    // T-I73
    @Test
    void 取り消した月を_もう一度取り込め_記録したカテゴリを割り当てる() throws Exception {
        String line = "2030/4/1,1000,見本書店";
        register(ImportRequest.of(confirmHtml(sourceId, line)).category(1, data.food()), "2030-05");
        cancel(lastImportId());

        register("2030-05", line);

        assertThat(data.lastRow())
                .isEqualTo("EXPENSE|2030-04-01|2030-05-05|1000|見本書店|NULL|食費|NULL|有効");
        assertThat(rows(open("/imports"))).hasSize(2);
    }

    // T-I78。取り消す前に開いた確認画面から、そのまま登録する
    @Test
    void 確認中に別のタブで取り消しても_確認の内容は残り_同じ月を登録できる() throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店");
        String url = confirmUrl(sourceId, "2030/4/2,2000,見本青果店");
        String html = open(url);
        assertThat(html).contains("data-imported-months=\"2030-05\"");

        cancel(lastImportId());

        assertThat(open(url)).contains("見本青果店").doesNotContain("data-imported-months");
        register(ImportRequest.of(html), "2030-05");
        assertThat(data.lastRow()).contains("見本青果店", "|有効");
    }

    // T-I74
    @Test
    void 取り消し済みの取り込みを取り消すと_404になり_何も変わらない() throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店");
        long canceled = lastImportId();
        cancel(canceled);
        String before = timesOf(canceled);

        mockMvc.perform(post("/imports/" + canceled + "/cancel")).andExpect(status().isNotFound());

        assertThat(timesOf(canceled)).isEqualTo(before);
    }

    // T-I74
    @ParameterizedTest
    @ValueSource(strings = {"0", "999999999999999999", "9999999999999999999", "abc", "-1"})
    void 存在しない取り込みを取り消すと_404になる(String id) throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店");

        mockMvc.perform(post("/imports/" + id + "/cancel")).andExpect(status().isNotFound());

        assertThat(data.rows()).allMatch(row -> row.endsWith("|有効"));
    }

    // 画面では1件ずつ削除できないが、データとしては起こり得る状態
    @Test
    void 削除済みの明細があっても_履歴の件数と合計に含め_取り消しでは削除した日時を変えない() throws Exception {
        register("2030-05", "2030/4/1,1000,見本書店", "2030/4/2,2000,見本書店");
        long deleted = lastEntryId();
        data.jdbc()
                .sql("UPDATE entries SET deleted_at = '2030-05-10Z' WHERE id = ?")
                .param(deleted)
                .update();
        assertThat(rows(open("/imports")).get(0)).contains(" 2件 3,000円 ");

        cancel(lastImportId());

        assertThat(rows(open("/imports")).get(0)).contains(" 2件 3,000円 ");
        assertThat(data.rows()).allMatch(row -> row.endsWith("|削除"));
        assertThat(
                        data.jdbc()
                                .sql("SELECT deleted_at = '2030-05-10Z' FROM entries WHERE id = ?")
                                .param(deleted)
                                .query(Boolean.class)
                                .single())
                .isTrue();
    }

    /** CSVを、選んだ支払月の取り込みとして登録する。 */
    private void register(String paymentMonth, String... lines) throws Exception {
        register(ImportRequest.of(confirmHtml(sourceId, lines)).month(paymentMonth), paymentMonth);
    }

    /** ホームの3つの集計で、その月の支出の合計が、どれも同じ額になることを確かめる。 */
    private void assertExpense(String month, String basis, int expected) throws Exception {
        String query = "?month=" + month + "&basis=" + basis;
        String balance = html(get("/api/summary/balance" + query));
        String categories = html(get("/api/summary/categories" + query));
        String trend = html(get("/api/summary/trend" + query));

        assertThat((Integer) JsonPath.read(balance, "$.expense")).isEqualTo(expected);
        List<Integer> totals = JsonPath.read(categories, "$.categories[*].total");
        assertThat(totals.stream().mapToInt(Integer::intValue).sum()).isEqualTo(expected);
        assertThat((Integer) JsonPath.read(trend, "$.months[11].expense")).isEqualTo(expected);
    }

    /** 取り込みを取り消し、履歴に移ることを確かめる。 */
    private void cancel(long importId) throws Exception {
        mockMvc.perform(post("/imports/" + importId + "/cancel").session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/imports"));
    }

    /** 画面を使わずに、明細が1件の取り込みを用意する。 */
    private long importOf(String paidOn, int amount) {
        data.importedFrom(sourceId, "2030-04-01", paidOn, amount, "見本商店");
        return lastImportId();
    }

    /** 取り込んだ明細の備考を、編集の画面と同じ送信で変える。 */
    private void editImportedNote(long entryId, String note) throws Exception {
        mockMvc.perform(
                        post("/entries/" + entryId + "/imported")
                                .param("categoryId", String.valueOf(data.food()))
                                .param("note", note))
                .andExpect(status().isFound());
    }

    /** 取り消した明細と、日付、金額、店名が同じ支出を、備考なしで手入力できることを確かめる。 */
    private void createSameManually() throws Exception {
        mockMvc.perform(
                        post("/entries")
                                .param("entryType", "EXPENSE")
                                .param("usedOn", "2030-04-01")
                                .param("amount", "1000")
                                .param("shopName", "見本書店")
                                .param("paymentMethod", "CASH")
                                .param("categoryId", String.valueOf(data.food())))
                .andExpect(status().isFound());
    }

    private void setImportedAt(long importId, String importedAt) {
        data.jdbc()
                .sql("UPDATE imports SET imported_at = ?::timestamptz WHERE id = ?")
                .params(List.of(importedAt, importId))
                .update();
    }

    /** 取り込みの取り消しと、明細の削除と更新の日時を、1つの文字列で返す。 */
    private String timesOf(long importId) {
        return data.jdbc()
                .sql(
                        """
                        SELECT concat_ws('|', i.canceled_at, e.deleted_at, e.updated_at)
                        FROM imports i INNER JOIN entries e ON e.import_id = i.id
                        WHERE i.id = ?
                        """)
                .param(importId)
                .query(String.class)
                .single();
    }

    private long lastImportId() {
        return data.jdbc().sql("SELECT max(id) FROM imports").query(Long.class).single();
    }

    private long lastEntryId() {
        return data.jdbc().sql("SELECT max(id) FROM entries").query(Long.class).single();
    }
}
