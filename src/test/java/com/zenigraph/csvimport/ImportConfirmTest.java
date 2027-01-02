package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 取り込む内容の確認画面。 */
class ImportConfirmTest extends ImportTest {

    private static final String NOT_FOUND = "確認の内容が見つかりません。取り込みの履歴で登録済みでないか確認し、必要ならCSVを選び直してください。";

    private long sourceId;

    @BeforeEach
    void createSource() {
        sourceId = data.importableSource("カードA");
    }

    @Test
    void 読み取った内容と_割り当てたカテゴリ_登録する支払月と件数を表示し_まだ登録しない() throws Exception {
        data.shopCategory("見本書店", data.categoryId("EXPENSE", "娯楽"));

        String html = confirmHtml(sourceId, "2030/4/2,\"1,800\",見本書店", "2030年4月5日,-500,キャッシュバック");

        assertThat(rows(html))
                .containsExactly("✓ 2030/04/02 見本書店 1,800円 娯楽", "✓ 2030/04/05 キャッシュバック -500円 未分類");
        assertThat(summary(html)).contains("取り込み元 カードA", "登録する明細 2件　1,300円", "除外した行 0件");
        assertThat(shownMonth(html)).isEqualTo("2030-05");
        assertThat(textOf(html)).contains("2030年5月支払い分 として、2件を登録します。");
        assertThat(html).doesNotContain("重なる可能性", "明細が1件あります");
        assertThat(data.count()).isZero();
    }

    // T-I42
    @Test
    void 店名が同じ記録のカテゴリを割り当て_なければ未分類にする() throws Exception {
        data.shopCategory("見本書店", data.food());

        String html =
                confirmHtml(
                        sourceId,
                        "2030/4/1,100,　見本書店 ",
                        "2030/4/2,200,見本書店２",
                        "2030/4/3,300,",
                        "2030/4/4,400,見本書店");

        assertThat(rows(html))
                .containsExactly(
                        "✓ 2030/04/01 見本書店 100円 食費",
                        "✓ 2030/04/02 見本書店２ 200円 未分類",
                        "✓ 2030/04/03 （店名なし） 300円 未分類",
                        "✓ 2030/04/04 見本書店 400円 食費");
    }

    // T-I41。件数の数え方は、ImportReviewTest で確かめる
    @Test
    void 支払月が2100年になれば_空欄にして_選ぶように案内する() throws Exception {
        String html = confirmHtml(sourceId, "2099/12/1,100,見本書店");

        assertThat(shownMonth(html)).isEmpty();
        assertThat(html).contains("id=\"paymentMonth-error\">支払月を選んでください。</p>");
    }

    // T-I31。合計を1円変えると一致しない
    @ParameterizedTest
    @CsvSource({
        "'7,500', ✓ 合計が一致 登録しない明細と除外した行も含めた合計が、CSVの合計と同じです。",
        "'7,501', 合計が一致しないため、登録できません。 明細と除外した行を合わせた合計は7,500円、CSVの合計は7,501円です。",
    })
    void 合計の行があれば_明細と除外した行の合計と比べる(String total, String message) throws Exception {
        data.addTotalRow(sourceId);
        data.addKeyword(sourceId, "チャージ");

        String html =
                confirmHtml(
                        sourceId,
                        "2030/4/3,3000,見本スーパー",
                        "2030/4/4,5000,残高チャージ",
                        "2030/4/5,-500,キャッシュバック",
                        "合計,\"" + total + "\"");

        assertThat(summary(html))
                .contains("登録する明細 2件　2,500円", "除外した行 1件　5,000円", "CSVの合計 " + total + "円")
                .contains(message);
        assertThat(html).doesNotContain("残高チャージ");
    }

    // T-I35、T-I45
    @Test
    void 合計の行がなければ_除外した行は件数だけを表示し_確認していないと知らせる() throws Exception {
        data.addKeyword(sourceId, "チャージ");

        String html = confirmHtml(sourceId, "2030/4/3,3000,見本スーパー", "2030/4/4,5000,チャージ");

        assertThat(summary(html))
                .contains("除外した行 1件 CSVの合計 なし")
                .contains("合計の確認なし CSVに合計の行がないため、合計が正しいかは確認していません。")
                .doesNotContain("一致", " 0円", "　0円", "5,000円");
    }

    // T-I43。詳細設計の4章「手入力との重なり」の表の順
    @Test
    void 店名が違っても_利用日と金額が同じ手入力の支出を並べる() throws Exception {
        data.manual("2030-04-05", 3000, "見本スーパー");

        assertThat(rows(confirmHtml(sourceId, "2030/4/5,3000,ミホンスーパー")))
                .containsExactly(
                        "2030/04/05 ミホンスーパー "
                                + "⚠ 手入力の明細と重なる可能性があります: 2030/04/05　3,000円　見本スーパー（手入力） "
                                + "同じ支出なら、チェックを外してください。 3,000円 未分類");
    }

    // T-I43
    @Test
    void 手入力の1件に重なるCSVの明細を_すべて示す() throws Exception {
        data.manual("2030-04-05", 3000, null);

        List<String> rows =
                rows(
                        confirmHtml(
                                sourceId,
                                "2030/4/5,3000,見本スーパー",
                                "2030/4/5,3000,見本書店",
                                "2030/4/5,3001,見本書店",
                                "2030/4/6,3000,見本書店"));

        assertThat(rows.get(0)).contains("重なる可能性", "2030/04/05　3,000円　（手入力）");
        assertThat(rows.get(1)).contains("重なる可能性");
        assertThat(rows.get(2)).doesNotContain("重なる可能性");
        assertThat(rows.get(3)).doesNotContain("重なる可能性");
    }

    // T-I43
    @Test
    void CSVの1件に重なる手入力を_すべて並べる() throws Exception {
        data.manual("2030-04-05", 3000, "見本スーパー");
        data.manual("2030-04-05", 3000, "見本青果店");

        assertThat(rows(confirmHtml(sourceId, "2030/4/5,3000,見本書店")).getFirst())
                .contains("2030/04/05　3,000円　見本スーパー（手入力） 2030/04/05　3,000円　見本青果店（手入力）");
    }

    // T-I43
    @Test
    void 収入_削除済み_取り込み済みの明細とは_手入力として重ならない() throws Exception {
        data.income("2030-04-05", 3000, "見本商店");
        data.markDeleted(data.manual("2030-04-05", 3000, "見本スーパー"));
        data.importedFrom(sourceId, "2030-04-05", "2030-05-05", 3000, "見本青果店");

        assertThat(confirmHtml(sourceId, "2030/4/5,3000,見本書店")).doesNotContain("重なる可能性");
    }

    // T-I44
    @Test
    void 同じ取り込み元の_日付_金額_店名が同じ明細の件数を知らせる() throws Exception {
        data.importedFrom(sourceId, "2030-04-01", "2030-05-05", 1000, "見本書店");
        data.importedFrom(sourceId, "2030-04-30", "2030-06-05", 2000, null);

        String html =
                confirmHtml(
                        sourceId,
                        "2030/4/1,1000,見本書店",
                        "2030/4/1,1000,見本書店",
                        "2030/4/30,2000,",
                        "2030/4/1,1000,見本青果店",
                        "2030/4/1,1001,見本書店",
                        "2030/4/2,1000,見本書店");

        assertThat(html).contains("カードAに、日付、金額、店名が同じ明細が3件あります。");
    }

    // T-I44
    @Test
    void 別の取り込み元_取り消した明細_手入力は_同じ明細の件数に数えない() throws Exception {
        long other = data.importableSource("カードB");
        data.importedFrom(other, "2030-04-01", "2030-05-05", 1000, "見本書店");
        data.markDeleted(data.importedFrom(sourceId, "2030-04-01", "2030-05-05", 1000, "見本書店"));
        data.manual("2030-04-01", 1000, "見本書店");

        assertThat(confirmHtml(sourceId, "2030/4/1,1000,見本書店")).doesNotContain("店名が同じ明細が");
    }

    // T-I26
    @Test
    void 金額が分かれているおそれのある明細に印を付け_件数を知らせる() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,1,000", "2030/4/2,900,見本書店");

        assertThat(rows(html))
                .containsExactly(
                        "✓ 2030/04/01 000 ⚠ 金額が「,」で分かれているおそれ 1円 未分類", "✓ 2030/04/02 見本書店 900円 未分類");
        assertThat(summary(html))
                .contains("金額が「,」で2つの列に分かれているおそれのある明細が1件あります。")
                .contains("元のCSVの金額と同じか確かめてください。");
        assertThat(dataOf(html, 1, "split-amount")).isEqualTo("true");
        assertThat(dataOf(html, 2, "split-amount")).isNull();
    }

    @Test
    void 支払月の初期値が取り込み済みなら_開いたときに知らせる() throws Exception {
        data.importedFrom(sourceId, "2030-04-01", "2030-05-05", 1000, "見本書店");

        assertThat(confirmHtml(sourceId, "2030/4/2,2000,見本青果店"))
                .contains("id=\"paymentMonth-error\">2030年5月支払い分は取り込み済みです。")
                .contains("取り消した後は、この画面を再読み込みしてください。</p>")
                .contains("data-imported-months=\"2030-05\"")
                .containsPattern(
                        "<p class=\"hint\" id=\"imported-month-link\">\\s*" + HISTORY_LINK);
    }

    // T-I46。30分たった後は、実際のサーバー（ImportServerTest）で確かめる
    @ParameterizedTest
    @CsvSource({"/imports/confirm", "/imports/confirm?token=", "/imports/confirm?token=chigau"})
    void 確認番号がないか違えば_選ぶ画面に移って案内する(String url) throws Exception {
        confirmUrl(sourceId, "2030/4/1,1000,見本書店");

        assertNotFound(url);
    }

    @Test
    void 新しいCSVを読み取ると_前の確認番号は使えなくなる() throws Exception {
        String previousUrl = confirmUrl(sourceId, "2030/4/1,1000,見本書店");
        String url = confirmUrl(sourceId, "2030/4/2,2000,見本青果店");

        assertNotFound(previousUrl);
        assertThat(open(url)).contains("見本青果店");
    }

    // T-I50
    @Test
    void やり直すと_確認番号が一致したときだけ_内容を破棄する() throws Exception {
        String url = confirmUrl(sourceId, "2030/4/1,1000,見本書店");
        String token = url.substring(url.indexOf('=') + 1);
        assertThat(open(url)).contains("name=\"token\" value=\"" + token + "\"");

        discard("chigau");
        assertThat(open(url)).contains("見本書店");

        discard(token);
        assertNotFound(url);
    }

    @Test
    void CSVと取り込み元の値を_HTMLとして扱わない() throws Exception {
        long id = data.importableSource("<b>カードB</b>");
        data.importedFrom(id, "2030-04-01", "2030-05-05", 1000, "<script>alert(1)</script>");
        data.manual("2030-04-01", 1000, "<i>手入力</i>${7*7}");

        assertThat(confirmHtml(id, "2030/4/1,1000,<script>alert(1)</script>"))
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;")
                .contains("&lt;b&gt;カードB&lt;/b&gt;", "&lt;i&gt;手入力&lt;/i&gt;${7*7}")
                .doesNotContain("<script>alert", "<b>カードB", "<i>手入力");
    }

    /** 「やり直す」を押し、選ぶ画面に移ることを確かめる。 */
    private void discard(String token) throws Exception {
        mockMvc.perform(post("/imports/confirm/discard").param("token", token).session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/imports/new"));
    }

    /** 確認画面の代わりに、選ぶ画面へ移り、案内が1回だけ出ることを確かめる。 */
    private void assertNotFound(String url) throws Exception {
        mockMvc.perform(get(url).session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/imports/new"));

        assertThat(open("/imports/new"))
                .containsPattern(NOT_FOUND + "</p>\\s*<a href=\"/imports\">取り込みの履歴を開く</a>");
        assertThat(open("/imports/new")).doesNotContain(NOT_FOUND);
    }
}
