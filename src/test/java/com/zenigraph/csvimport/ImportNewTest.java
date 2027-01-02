package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** CSVを選ぶ画面と、取り込めないときの理由の表示。 */
class ImportNewTest extends ImportTest {

    private static final String VALID_LINE = "2030/4/1,1000,見本書店";

    /** 読み取れない行の表の、行番号、項目、理由 */
    private static final Pattern ERROR_ROW =
            Pattern.compile("<tr>\\s*<td>(\\d+)</td>\\s*<td[^>]*>(.*?)</td>\\s*<td>(.*?)</td>");

    @Test
    void 取り込み元を登録した順に並べ_締め日のないものは選べなくする() throws Exception {
        long cardA = data.importableSource("カードA");
        long cardB = data.source("カードB");

        String html = open("/imports/new");

        assertThat(html)
                .contains("<option value=\"" + cardA + "\" data-closing=\"20日締め、翌月5日払い\">カードA<")
                .contains(
                        "<option value=\""
                                + cardB
                                + "\" disabled=\"disabled\">カードB（締め日なし。まだ取り込めません）<")
                .contains("<a href=\"/imports\" aria-current=\"page\">CSV取り込み</a>")
                .contains("<a href=\"/imports\">履歴に戻る</a>")
                .doesNotContain("role=\"alert\"><p>", "class=\"errbox\"");
    }

    // T-I04
    @Test
    void 取り込み元が1件もなければ_設定への案内を出す() throws Exception {
        assertThat(open("/imports/new"))
                .contains("取り込み元がまだありません。先に、CSVの読み取り方と締め日を設定してください。")
                .contains("href=\"/sources/new\"")
                .doesNotContain("<form", "import-new.js");
    }

    // T-I03
    @ParameterizedTest
    @ValueSource(strings = {"", "999999", "abc", "99999999999999999999"})
    void 取り込み元が選ばれていないか存在しなければ_選ぶように知らせる(String sourceId) throws Exception {
        data.importableSource("カードA");

        String html =
                html(
                        multipart("/imports/confirm")
                                .file("file", VALID_LINE.getBytes())
                                .param("sourceId", sourceId));

        assertOnlyError(html, "sourceId", "取り込み元を選んでください。");
    }

    // T-I03
    @Test
    void 締め日のない取り込み元では_まだ取り込めないことを知らせる() throws Exception {
        assertOnlyError(
                html(upload(data.source("カードA"), VALID_LINE)),
                "sourceId",
                "締め日のない取り込み元は、まだ取り込めません。");
    }

    // T-I01。大きさの確認は、実際のサーバー（ImportServerTest）で確かめる
    @Test
    void ファイルがなければ_選ぶように知らせ_選んだ取り込み元を残す() throws Exception {
        long sourceId = data.importableSource("カードA");

        String html =
                html(
                        multipart("/imports/confirm")
                                .file("file", new byte[0])
                                .param("sourceId", String.valueOf(sourceId)));

        assertOnlyError(html, "file", "CSVファイルを選んでください。");
        assertThat(html).containsPattern("<option value=\"" + sourceId + "\"[^>]* selected");
    }

    // T-I05。MockMvcでは、filename のない file と、urlencoded の file は、どちらも同じ文字の項目として届く
    @ParameterizedTest
    @ValueSource(strings = {"", "利用日,金額,店名"})
    void ファイルが文字として届いても_選ぶように知らせ_内部の情報を出さない(String text) throws Exception {
        String sourceId = String.valueOf(data.importableSource("カードA"));

        for (AbstractMockHttpServletRequestBuilder<?> request :
                List.of(multipart("/imports/confirm"), post("/imports/confirm"))) {
            String html = html(request.param("sourceId", sourceId).param("file", text));

            assertOnlyError(html, "file", "CSVファイルを選んでください。");
            assertThat(html).doesNotContain("Failed to convert", "MultipartFile");
        }
    }

    // T-I05
    @Test
    void 取り込み元がファイルとして届いても_選ぶように知らせる() throws Exception {
        data.importableSource("カードA");

        String html =
                html(
                        multipart("/imports/confirm")
                                .file("sourceId", "1".getBytes())
                                .file("file", VALID_LINE.getBytes()));

        assertOnlyError(html, "sourceId", "取り込み元を選んでください。");
    }

    @Test
    void 何も送られなければ_両方の項目に理由を出す() throws Exception {
        data.importableSource("カードA");

        String html = html(multipart("/imports/confirm"));

        assertError(html, "sourceId", "取り込み元を選んでください。");
        assertError(html, "file", "CSVファイルを選んでください。");
        assertErrorCount(html, 2);
    }

    // T-I12、T-I13、T-I17、T-I34。詳細設計の2章「中止するときの表示」の文言
    @ParameterizedTest
    @CsvSource({
        "'2030/4/1,1000,見本\0', 文字を読み取れませんでした。取り込み元の設定で、文字コードを確認してください。",
        "'2030/4/1,1000,\"見本\"x', 2行目の引用符を読み取れません。CSVファイルを確認してください。",
        "'', CSVの行数が、読み飛ばす行数の設定より少なくなっています。取り込み元の設定を確認してください。",
        "'2030/4/1,1000,チャージ\n合計,1000', 取り込む明細が1件もありません。読み飛ばす行数と除外条件を確認してください。",
    })
    void CSV全体を取り込めない理由を表示する(String lines, String message) throws Exception {
        long sourceId = data.importableSource("カードA");
        data.addTotalRow(sourceId);
        data.addKeyword(sourceId, "チャージ");

        assertThat(html(upload(sourceId, lines)))
                .contains("<p>" + message + "</p>")
                .contains("href=\"/sources/" + sourceId + "/edit\"")
                .doesNotContain("<table");
    }

    // T-I22
    @ParameterizedTest
    @CsvSource({"1, 1, 0", "20, 20, 0", "21, 20, 1"})
    void 読み取れない行を20行まで表示し_残りは行数を示す(int count, int shownCount, int omittedCount) throws Exception {
        String[] lines =
                IntStream.rangeClosed(1, count)
                        .mapToObj(row -> "2030/4/1,不明,見本書店")
                        .toArray(String[]::new);

        String html = html(upload(data.importableSource("カードA"), lines));

        assertThat(html).contains("読み取れない行が" + count + "件あるため、取り込めません。", "CSVは登録されていません。");
        assertThat(ERROR_ROW.matcher(html).results()).hasSize(shownCount);
        if (omittedCount == 0) {
            assertThat(html).doesNotContain("ほかに");
        } else {
            assertThat(html).contains("ほかに" + omittedCount + "行あります。");
        }
        assertThat(data.count()).isZero();
    }

    // T-I21、T-I22、T-I25。1行に2つの誤りがある行も、1行と数える
    @Test
    void 行番号_項目名_理由を_行番号の順に表示する() throws Exception {
        String html =
                html(
                        upload(
                                data.importableSource("カードA"),
                                "2030/2/30,約100,見本書店",
                                VALID_LINE,
                                "1999/12/31,," + "あ".repeat(201),
                                "4月1日,3000000000",
                                "2030/4/1",
                                "4月1日,1,000,見本書店"));

        assertThat(html).contains("読み取れない行が5件あるため、取り込めません。");
        assertThat(
                        ERROR_ROW
                                .matcher(html)
                                .results()
                                .map(row ->
                                        String.join("|", row.group(1), row.group(2), row.group(3))))
                .containsExactly(
                        "2|利用日|存在しない日付です",
                        "2|金額|数字として読み取れません",
                        "4|利用日|2000年から2099年までの日付ではありません",
                        "4|店名|店名が200文字を超えています",
                        "4|金額|金額がありません",
                        "5|利用日|日付として読み取れません",
                        "5|店名|店名の列がありません",
                        "5|金額|金額が大きすぎます",
                        "6|店名|店名の列がありません",
                        "6|金額|金額の列がありません",
                        "7|列|列の数が見出しより多くなっています");
    }

    // T-I24
    @Test
    void 読み取りに失敗しても_確認中だった前の内容を残す() throws Exception {
        long sourceId = data.importableSource("カードA");
        String url = confirmUrl(sourceId, VALID_LINE);

        assertThat(html(upload(sourceId, "不明,不明,見本青果店"))).contains("読み取れない行が1件");
        html(multipart("/imports/confirm").session(session));

        assertThat(open(url)).contains("見本書店").doesNotContain("見本青果店");
    }

    @Test
    void ほかの画面のメニューからも開ける() throws Exception {
        assertThat(html(get("/entries"))).contains("<a href=\"/imports\">CSV取り込み</a>");
    }
}
