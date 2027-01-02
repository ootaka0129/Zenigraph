package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 確認した内容の登録。同時の登録は ImportServerTest、途中の失敗は ImportRegisterFailureTest で確かめる。 */
class ImportRegisterTest extends ImportTest {

    private long sourceId;

    @BeforeEach
    void createSource() {
        sourceId = data.importableSource("カードA");
    }

    // T-I67。登録した後は、確認の内容を破棄する
    @Test
    void JavaScriptを使わなくても_割り当てたカテゴリのまま登録し_履歴に移る() throws Exception {
        data.shopCategory("見本書店", data.food());
        String html = confirmHtml(sourceId, "2030/4/2,\"1,800\",見本書店", "2030/4/5,-500,");

        register(ImportRequest.of(html), "2030-05");

        assertThat(data.imports()).containsExactly("カードA|2030-05-01");
        assertThat(data.rows())
                .containsExactly(
                        "EXPENSE|2030-04-02|2030-05-05|1800|見本書店|NULL|食費|NULL|有効",
                        "EXPENSE|2030-04-05|2030-05-05|-500|NULL|NULL|未分類|NULL|有効");
        assertThat(data.shopCategories()).containsExactly("見本書店=食費");
        assertThat(open("/imports")).contains("2件の明細を取り込みました。");
        assertThat(open("/imports")).doesNotContain("件の明細を取り込みました。");
        assertThat(open("/entries?month=2030-05&basis=PAID")).contains("見本書店", "2件</p>");

        assertRejectedAsNotFound(ImportRequest.of(html));
        assertThat(data.count()).isEqualTo(2);
    }

    // T-I51
    @Test
    void 支払月を変えると_すべての明細の支払日が変わり_利用日は変わらない() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/2,1000,見本書店", "2030/4/25,2000,見本書店");

        register(ImportRequest.of(html).month("2031-01"), "2031-01");

        assertThat(data.imports()).containsExactly("カードA|2031-01-01");
        assertThat(data.rows())
                .containsExactly(
                        "EXPENSE|2030-04-02|2031-01-05|1000|見本書店|NULL|未分類|NULL|有効",
                        "EXPENSE|2030-04-25|2031-01-05|2000|見本書店|NULL|未分類|NULL|有効");
    }

    // T-I52
    @Test
    void 重なる明細のチェックを外すと_その明細だけを登録しない() throws Exception {
        long manual = data.manual("2030-04-05", 3000, "見本スーパー");
        String html =
                confirmHtml(
                        sourceId, "2030/4/5,3000,店名1", "2030/4/5,3000,店名2", "2030/4/6,1000,店名3");
        assertThat(html).contains("value=\"1:" + manual + "\"", "value=\"2:" + manual + "\"");

        register(ImportRequest.of(html).withAll("include", "2"), "2030-05");

        assertThat(data.rows())
                .extracting(row -> row.split("\\|")[4])
                .containsExactly("見本スーパー", "店名2", "店名3");
    }

    // T-I53
    @Test
    void カテゴリを変えると_同じ店名のすべてに反映し_店名を記録する() throws Exception {
        data.shopCategory("見本青果店", data.food());
        String html =
                confirmHtml(
                        sourceId, "2030/4/1,100,見本書店", "2030/4/2,200,見本青果店", "2030/4/3,300,見本書店");

        register(ImportRequest.of(html).category(3, data.categoryId("EXPENSE", "娯楽")), "2030-05");

        assertThat(data.rows())
                .extracting(row -> row.split("\\|")[6])
                .containsExactly("娯楽", "食費", "娯楽");
        assertThat(data.shopCategories()).containsExactlyInAnyOrder("見本書店=娯楽", "見本青果店=食費");
    }

    // T-I54
    @Test
    void カテゴリを変えた店名を_1件も登録しなければ_店名を記録しない() throws Exception {
        data.manual("2030-04-05", 3000, null);
        String html = confirmHtml(sourceId, "2030/4/5,3000,見本書店", "2030/4/6,1000,見本青果店");

        register(ImportRequest.of(html).category(1, data.food()).without("include"), "2030-05");

        assertThat(data.shopCategories()).isEmpty();
    }

    // T-I54。一部でも登録すれば記録する
    @Test
    void カテゴリを変えた店名の一部だけを登録しても_店名を記録する() throws Exception {
        data.manual("2030-04-05", 3000, null);
        String html = confirmHtml(sourceId, "2030/4/5,3000,見本書店", "2030/4/6,1000,見本書店");

        register(ImportRequest.of(html).category(1, data.food()).without("include"), "2030-05");

        assertThat(data.shopCategories()).containsExactly("見本書店=食費");
    }

    // T-I55
    @Test
    void 店名のない明細のカテゴリは_その1件だけを変え_記録しない() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,100,", "2030/4/2,200,");

        register(ImportRequest.of(html).category(2, data.food()), "2030-05");

        assertThat(data.rows()).extracting(row -> row.split("\\|")[6]).containsExactly("未分類", "食費");
        assertThat(data.shopCategories()).isEmpty();
    }

    // T-I56。F は支出のカテゴリ、I は収入のカテゴリ、M は重なる手入力の明細の番号に置き換える
    @ParameterizedTest
    @CsvSource({
        "category, ''",
        "category, 1",
        "category, 1:",
        "category, 1:x",
        "category, 0:F",
        "category, 01:F",
        "category, -1:F",
        "category, 4:F",
        "category, 999999999999999999:F",
        "category, 1:I",
        "category, 1:999999",
        "category, 1:9999999999999999999",
        "category, '1:F,3:F'",
        "category, 1:F|2:F",
        "category, 3:F|3:F",
        "overlap, 1",
        "overlap, 1:x",
        "overlap, 4:M",
        "include, x",
        "include, 4",
        "include, 01",
        "include, 2",
        "include, '1,1'",
    })
    void 画面の操作では起こらない値は_400にして登録しない(String name, String values) throws Exception {
        long manual = data.manual("2030-04-01", 100, null);
        String html =
                confirmHtml(sourceId, "2030/4/1,100,見本書店", "2030/4/2,200,見本書店", "2030/4/3,300,");
        String[] sent =
                values.replace("F", String.valueOf(data.food()))
                        .replace("I", String.valueOf(data.salary()))
                        .replace("M", String.valueOf(manual))
                        .split("\\|", -1);

        mockMvc.perform(ImportRequest.of(html).withAll(name, sent).to("/imports").session(session))
                .andExpect(status().isBadRequest());

        assertThat(data.imports()).isEmpty();
        assertThat(data.count()).isEqualTo(1);
        register(ImportRequest.of(html), "2030-05");
    }

    // T-I57
    @Test
    void 取り込み済みの月なら登録せず_入力を残し_新しく重なった明細にも印を付ける() throws Exception {
        data.importedFrom(sourceId, "2030-03-01", "2030-06-05", 1, "見本商店");
        data.manual("2030-04-01", 100, null);
        String html =
                confirmHtml(
                        sourceId, "2030/4/1,100,見本書店", "2030/4/2,200,見本書店", "2030/4/3,300,見本青果店");
        data.manual("2030-04-03", 300, null);

        String shownAgain =
                registerAgain(
                        ImportRequest.of(html)
                                .month("2030-06")
                                .category(1, data.food())
                                .without("include"));

        assertThat(shownAgain)
                .contains("id=\"paymentMonth-error\">2030年6月支払い分は取り込み済みです。")
                .containsPattern(
                        "<p class=\"hint\" id=\"imported-month-link\">\\s*" + HISTORY_LINK);
        assertThat(ImportRequest.checkedRows(shownAgain)).containsExactly("3");
        assertThat(shownMonth(shownAgain)).isEqualTo("2030-06");
        assertThat(rows(shownAgain).get(0)).endsWith("100円 食費").doesNotContain("新しく重なりました");
        assertThat(rows(shownAgain).get(1)).endsWith("200円 食費");
        assertThat(rows(shownAgain).get(2)).contains("見本青果店 新しく重なりました");
        assertThat(summary(shownAgain)).contains("登録する明細 2件　500円 登録しない明細 1件　100円");
        assertThat(data.imports()).hasSize(1);

        // 割り当てた値が変わると、次に送るときに、変更したカテゴリが送られなくなる
        String food = String.valueOf(data.food());
        assertThat(dataOf(shownAgain, 1, "assigned"))
                .isEqualTo(dataOf(html, 1, "assigned"))
                .isNotEqualTo(food);
        assertThat(dataOf(shownAgain, 1, "category")).isEqualTo(food);
        assertThat(dataOf(shownAgain, 1, "amount")).isEqualTo("100");

        // 印の付いた画面からは、そのまま登録できる
        register(ImportRequest.of(shownAgain).month("2030-05").category(1, data.food()), "2030-05");
        assertThat(data.shopCategories()).containsExactly("見本書店=食費");
    }

    // T-I57。別の取り込み元と、取り消した取り込みの月は、登録できる
    @Test
    void 別の取り込み元か_取り消した取り込みと同じ月なら_登録できる() throws Exception {
        data.importedFrom(data.importableSource("カードB"), "2030-04-01", "2030-05-05", 1, "見本商店");
        data.importedFrom(sourceId, "2030-04-01", "2030-05-05", 1, "見本商店");
        data.jdbc()
                .sql("UPDATE imports SET canceled_at = now() WHERE import_source_id = ?")
                .param(sourceId)
                .update();

        register(ImportRequest.of(confirmHtml(sourceId, "2030/4/1,100,見本書店")), "2030-05");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1999-12", "2100-01", "2030-5", "2030年5月"})
    void 支払月が空欄か正しくなければ_登録せずに_選ぶように案内する(String month) throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,100,見本書店");

        assertThat(registerAgain(ImportRequest.of(html).month(month)))
                .contains("id=\"paymentMonth-error\">支払月を選んでください。</p>")
                .contains("id=\"imported-month-link\" hidden=");
        assertThat(data.count()).isZero();
    }

    // T-I59。詳細設計の5章「重なりの違い」の表の順。番号は、明細の順と同じにする
    @Test
    void 確認中に重なりが変われば_登録せずに_変わった明細に印を付ける() throws Exception {
        long removed = data.manual("2030-04-02", 200, null);
        long replaced = data.manual("2030-04-03", 300, "前の店名");
        data.manual("2030-04-04", 400, null);
        data.manual("2030-04-05", 500, null);
        String html =
                confirmHtml(
                        sourceId,
                        "2030/4/1,100,店名1",
                        "2030/4/2,200,店名2",
                        "2030/4/3,300,店名3",
                        "2030/4/4,400,店名4",
                        "2030/4/5,500,店名5");
        data.manual("2030-04-01", 100, null);
        data.markDeleted(removed);
        data.markDeleted(replaced);
        data.manual("2030-04-03", 300, "後の店名");

        // 2件目から4件目のチェックを外して送る
        String shownAgain = registerAgain(ImportRequest.of(html).withAll("include", "5"));

        assertThat(rows(shownAgain).get(0)).contains("店名1 新しく重なりました");
        assertThat(rows(shownAgain).get(1)).startsWith("✓").contains("店名2 重ならなくなったため、登録します");
        assertThat(rows(shownAgain).get(2)).contains("店名3 重なる相手が変わりました", "後の店名");
        assertThat(rows(shownAgain).get(3)).contains("店名4 ⚠ 手入力の明細と");
        assertThat(ImportRequest.checkedRows(shownAgain)).containsExactly("1", "5");
        assertThat(summary(shownAgain))
                .contains("重なりが1件増えました。", "重なりが1件なくなりました。", "重なる手入力の明細が1件変わりました。")
                .contains("登録する明細 3件　800円 登録しない明細 2件　700円");
        assertThat(data.imports()).isEmpty();
        assertThat(dataOf(shownAgain, 2, "change")).isEqualTo("REMOVED");
        assertThat(dataOf(shownAgain, 4, "change")).isNull();

        register(ImportRequest.of(shownAgain), "2030-05");
    }

    // T-I44
    @Test
    void 同じCSVを_支払月を変えて取り込める() throws Exception {
        String[] lines = {"2030/4/1,1000,見本書店", "2030/4/2,2000,"};
        register(ImportRequest.of(confirmHtml(sourceId, lines)), "2030-05");

        String html = confirmHtml(sourceId, lines);
        assertThat(html)
                .contains("カードAに、日付、金額、店名が同じ明細が2件あります。")
                .containsPattern("二重に取り込もうとしていないか[^/]*</span>\\s*" + HISTORY_LINK);

        register(ImportRequest.of(html).month("2030-06"), "2030-06");
        assertThat(data.imports()).containsExactly("カードA|2030-05-01", "カードA|2030-06-01");
    }

    // T-I45、T-I65
    @Test
    void 合計が一致しなければ_登録せずに確認画面を表示する() throws Exception {
        data.addTotalRow(sourceId);
        String html = confirmHtml(sourceId, "2030/4/1,1000,見本書店", "合計,1001");

        assertThat(registerAgain(ImportRequest.of(html))).contains("合計が一致しないため、登録できません。");
        assertThat(data.count()).isZero();
        assertThat(data.imports()).isEmpty();
    }

    // T-I45。登録しない明細と除外した行も、検算に含める
    @Test
    void 合計が一致すれば_一部を登録しなくても登録できる() throws Exception {
        data.addTotalRow(sourceId);
        data.addKeyword(sourceId, "チャージ");
        data.manual("2030-04-01", 1000, null);
        String html =
                confirmHtml(
                        sourceId,
                        "2030/4/1,1000,見本書店",
                        "2030/4/2,2000,見本書店",
                        "2030/4/3,5000,チャージ",
                        "合計,8000");

        register(ImportRequest.of(html).without("include"), "2030-05");

        assertThat(data.count()).isEqualTo(2);
    }

    // T-I65
    @Test
    void 登録する明細が1件もなければ_登録せずに理由を出す() throws Exception {
        data.manual("2030-04-01", 1000, null);
        String html = confirmHtml(sourceId, "2030/4/1,1000,見本書店");

        assertThat(registerAgain(ImportRequest.of(html).without("include")))
                .contains("登録する明細がありません。");
        assertThat(data.imports()).isEmpty();
    }

    // T-I47
    @Test
    void 別のタブで新しいCSVを読み取った後に_前の画面から登録しても_登録しない() throws Exception {
        String previous = confirmHtml(sourceId, "2030/4/1,1000,見本書店");
        String latest = confirmHtml(sourceId, "2030/4/2,2000,見本青果店");

        assertRejectedAsNotFound(ImportRequest.of(previous));
        assertRejectedAsNotFound(ImportRequest.of(latest).without("token"));
        assertThat(data.count()).isZero();

        register(ImportRequest.of(latest), "2030-05");
        assertThat(data.lastRow()).contains("見本青果店");
    }

    // T-I62
    @ParameterizedTest
    @ValueSource(ints = {1, 500, 501, 1500})
    void まとめて登録する件数の境目でも_すべて登録する(int count) throws Exception {
        String[] lines =
                IntStream.rangeClosed(1, count)
                        .mapToObj(number -> "2030/4/1," + number + ",見本書店")
                        .toArray(String[]::new);

        register(ImportRequest.of(confirmHtml(sourceId, lines)), "2030-05");

        assertThat(data.jdbc().sql("SELECT amount FROM entries ORDER BY id").query().singleColumn())
                .isEqualTo(IntStream.rangeClosed(1, count).boxed().toList());
    }

    // T-I63
    @Test
    void 日付_金額_店名が同じ明細も_すべて登録する() throws Exception {
        register(
                ImportRequest.of(confirmHtml(sourceId, "2030/4/1,1000,見本書店", "2030/4/1,1000,見本書店")),
                "2030-05");

        assertThat(data.rows()).hasSize(2);
    }

    // T-I26
    @Test
    void 金額が分かれているおそれがあっても_つなげずに登録できる() throws Exception {
        register(ImportRequest.of(confirmHtml(sourceId, "2030/4/1,1,000")), "2030-05");

        assertThat(data.lastRow()).contains("|1|000|");
    }

    // T-I64
    @Test
    void 確認中に取り込み元の設定を変えても_読み取ったときの設定で登録する() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,1000,見本書店");
        data.jdbc()
                .sql(
                        "UPDATE import_sources SET payment_day = 25, closing_day = 1, expense_sign = 'MINUS'")
                .update();

        register(ImportRequest.of(html), "2030-05");

        assertThat(data.lastRow()).startsWith("EXPENSE|2030-04-01|2030-05-05|1000|");
    }

    /** 登録されずに表示し直された、確認画面のHTMLを返す。 */
    private String registerAgain(ImportRequest request) throws Exception {
        String html = html(request.to("/imports").session(session));
        assertThat(html).contains("取り込み内容の確認</h1>");
        return html;
    }

    /** 登録されず、CSVを選ぶ画面に移って案内が出ることを確かめる。 */
    private void assertRejectedAsNotFound(ImportRequest request) throws Exception {
        mockMvc.perform(request.to("/imports").session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/imports/new"));
        assertThat(open("/imports/new")).contains("確認の内容が見つかりません。");
    }
}
