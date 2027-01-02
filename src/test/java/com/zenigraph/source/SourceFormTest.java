package com.zenigraph.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SourceFormTest extends WebTest {

    private static final String CLOSING_REQUIRED = "締め日、支払月、支払日をすべて選んでください。";
    private static final String COLUMN_DUPLICATED = "日付、金額、店名には、違う列を指定してください。";
    private static final Pattern KEYWORD =
            Pattern.compile("name=\"keyword\"[^>]* value=\"([^\"]+)\"");
    private static final Pattern OPTION = Pattern.compile("<option[^>]*>([^<]*)</option>");

    @Test
    void 登録の画面は_決められた初期値で始まる() throws Exception {
        String html = html(get("/sources/new"));

        assertChecked(html, "charset", "UTF-8");
        assertChecked(html, "hasHeaderRow", "true");
        assertChecked(html, "hasTotalRow", "false");
        assertChecked(html, "expenseSign", "PLUS");
        assertChecked(html, "hasClosingDay", "true");
        assertInput(html, "skipHeadRows", "0");
        assertInput(html, "skipTailRows", "0");
        for (String field : List.of("name", "dateColumn", "amountColumn", "shopColumn")) {
            assertInput(html, field, "");
        }
        assertThat(html).doesNotContain("selected=\"selected\"", "設定を変えても、");
        assertErrorCount(html, 0);
    }

    // T-S03
    @Test
    void 選択肢の31を_締め日は月末_支払日は末日と表示する() throws Exception {
        String html = html(get("/sources/new"));

        assertThat(optionTexts(html, "closingDay")).hasSize(32).endsWith("30日", "月末");
        assertThat(optionTexts(html, "paymentDay")).hasSize(32).endsWith("30日", "末日");
    }

    // T-S37のうち、自動で確かめられる部分。復元させると、「戻る」で条件が入れ替わる
    @Test
    void 除外条件の入力をブラウザに復元させない() throws Exception {
        assertThat(html(get("/sources/new")))
                .containsPattern("name=\"keyword\"[^>]* autocomplete=\"off\"");
    }

    // T-S11
    @Test
    void 登録した内容が_編集の画面に表示される() throws Exception {
        mockMvc.perform(SourceRequest.named("　カードA ").keywords("チャージ", "<b>見本</b>").to("/sources"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/sources"))
                .andExpect(flash().attribute("messageKey", "source.message.saved"));

        long id = data.lastSourceId();
        assertThat(data.sourceRow(id))
                .isEqualTo("カードA|Shift_JIS|1|false|2|true|3|5|4|MINUS|20|1|5");
        String html = html(get("/sources/" + id + "/edit"));
        assertInput(html, "name", "カードA");
        assertChecked(html, "charset", "Shift_JIS");
        assertInput(html, "skipHeadRows", "1");
        assertChecked(html, "hasHeaderRow", "false");
        assertInput(html, "skipTailRows", "2");
        assertChecked(html, "hasTotalRow", "true");
        assertInput(html, "dateColumn", "3");
        assertInput(html, "amountColumn", "5");
        assertInput(html, "shopColumn", "4");
        assertChecked(html, "expenseSign", "MINUS");
        assertChecked(html, "hasClosingDay", "true");
        assertThat(html)
                .contains(
                        "selected=\"selected\">20日<",
                        "selected=\"selected\">翌月<",
                        "selected=\"selected\">5日<",
                        "設定を変えても、取り込み済みの明細の日付や金額は変わりません。",
                        "action=\"/sources/" + id + "\"");
        assertThat(shownKeywords(html)).containsExactly("チャージ", "&lt;b&gt;見本&lt;/b&gt;");
    }

    // T-S12
    @ParameterizedTest
    @CsvSource({
        "name, 名前を入力してください。",
        "charset, 文字コードを選んでください。",
        "skipHeadRows, 行数は0以上の整数で入力してください。",
        "hasHeaderRow, 見出しの行の有無を選んでください。",
        "skipTailRows, 行数は0以上の整数で入力してください。",
        "hasTotalRow, 合計の行の有無を選んでください。",
        "dateColumn, 列の番号は1以上の整数で入力してください。",
        "amountColumn, 列の番号は1以上の整数で入力してください。",
        "shopColumn, 列の番号は1以上の整数で入力してください。",
        "expenseSign, 支出の符号を選んでください。",
        "hasClosingDay, 締め日の有無を選んでください。",
    })
    void 必須の項目がなければ_その項目の下に理由を出す(String field, String message) throws Exception {
        assertOnlyError(rejected(SourceRequest.named("カードA").without(field)), field, message);
        assertOnlyError(rejected(SourceRequest.named("カードA").with(field, "")), field, message);
    }

    @ParameterizedTest
    @CsvSource({
        "charset, EUC-JP, 文字コードを選んでください。",
        "skipHeadRows, x, 行数は0以上の整数で入力してください。",
        "hasHeaderRow, x, 見出しの行の有無を選んでください。",
        "skipTailRows, 1.5, 行数は0以上の整数で入力してください。",
        "hasTotalRow, x, 合計の行の有無を選んでください。",
        "dateColumn, x, 列の番号は1以上の整数で入力してください。",
        "amountColumn, 2147483648, 列の番号は1以上の整数で入力してください。",
        "shopColumn, x, 列の番号は1以上の整数で入力してください。",
        "expenseSign, x, 支出の符号を選んでください。",
        "hasClosingDay, x, 締め日の有無を選んでください。",
        "closingDay, x, 締め日、支払月、支払日をすべて選んでください。",
        "paymentMonthOffset, x, 締め日、支払月、支払日をすべて選んでください。",
        "paymentDay, x, 締め日、支払月、支払日をすべて選んでください。",
    })
    void 変換できない値にも_項目ごとの理由を出す(String field, String value, String message) throws Exception {
        assertOnlyError(rejected(SourceRequest.named("カードA").with(field, value)), field, message);
    }

    // T-S13
    @Test
    void 名前は50文字まで登録し_長い数字は登録しない() throws Exception {
        assertSaved(SourceRequest.named("名".repeat(50)));

        assertOnlyError(rejected(SourceRequest.named("　 ")), "name", "名前を入力してください。");
        assertOnlyError(
                rejected(SourceRequest.named("名".repeat(51))), "name", "名前は50文字以内で入力してください。");
        assertOnlyError(
                rejected(SourceRequest.named("カード1234-5678-9012-34")),
                "name",
                "カード番号のような長い数字は入力できません。");
    }

    // T-S14
    @Test
    void ほかの取り込み元と同じ名前にはできず_自身の名前のままなら変更できる() throws Exception {
        long id = data.source("カードA");
        long other = data.source("カードB");
        String duplicated = "同じ名前の取り込み元があります。";

        assertOnlyError(rejected(SourceRequest.named("カードA ")), "name", duplicated);
        assertOnlyError(
                rejected(SourceRequest.named("カードA"), "/sources/" + other), "name", duplicated);

        assertSaved(SourceRequest.named("カードA"), "/sources/" + id);
        assertThat(data.sourceRow(id))
                .isEqualTo("カードA|Shift_JIS|1|false|2|true|3|5|4|MINUS|20|1|5");
    }

    // T-S16
    @ParameterizedTest
    @CsvSource({
        "skipHeadRows, -1, 0, 行数は0以上の整数で入力してください。",
        "skipTailRows, -1, 0, 行数は0以上の整数で入力してください。",
        "dateColumn, 0, 1, 列の番号は1以上の整数で入力してください。",
        "amountColumn, 0, 1, 列の番号は1以上の整数で入力してください。",
        "shopColumn, 0, 1, 列の番号は1以上の整数で入力してください。",
    })
    void 行数は0以上_列の番号は1以上だけを登録する(String field, int tooSmall, int smallest, String message)
            throws Exception {
        assertOnlyError(
                rejected(SourceRequest.named("カードA").with(field, tooSmall)), field, message);
        assertSaved(SourceRequest.named("カードA").with(field, smallest));
    }

    // T-S17
    @Test
    void 列の番号が重なれば_画面で後に並ぶ項目に理由を出す() throws Exception {
        assertOnlyError(rejected(columns(1, 1, 2)), "shopColumn", COLUMN_DUPLICATED);
        assertOnlyError(rejected(columns(1, 2, 1)), "amountColumn", COLUMN_DUPLICATED);
        assertOnlyError(rejected(columns(1, 2, 2)), "amountColumn", COLUMN_DUPLICATED);

        String html = rejected(columns(1, 1, 1));
        assertError(html, "shopColumn", COLUMN_DUPLICATED);
        assertError(html, "amountColumn", COLUMN_DUPLICATED);
        assertErrorCount(html, 2);
    }

    // T-S18
    @ParameterizedTest
    @CsvSource({
        "'', 1, 5, closingDay",
        "20, '', 5, paymentMonthOffset",
        "20, 1, '', paymentDay",
        "'', '', 5, closingDay",
        "'', 1, '', closingDay",
        "20, '', '', paymentMonthOffset",
        "'', '', '', closingDay",
    })
    void 締め日があるのに空の項目があれば_理由を1つ出す(
            String closingDay, String paymentMonthOffset, String paymentDay, String firstEmpty)
            throws Exception {
        String html =
                rejected(
                        SourceRequest.named("カードA")
                                .closing(closingDay, paymentMonthOffset, paymentDay));

        assertOnlyError(html, firstEmpty, CLOSING_REQUIRED);
    }

    // T-S19
    @Test
    void 締め日がないなら_送られた締め日と支払日を保存しない() throws Exception {
        SourceRequest noClosing = SourceRequest.named("カードA").with("hasClosingDay", false);
        String expected = "カードA|Shift_JIS|1|false|2|true|3|5|4|MINUS|NULL|NULL|NULL";

        assertSaved(noClosing.closing(20, 1, 5));
        long id = data.lastSourceId();
        assertThat(data.sourceRow(id)).isEqualTo(expected);

        // 範囲の外の値や、変換できない値が残っていても、誤りにしない
        assertSaved(noClosing.closing(99, "x", 0), "/sources/" + id);
        assertThat(data.sourceRow(id)).isEqualTo(expected);
        assertChecked(html(get("/sources/" + id + "/edit")), "hasClosingDay", "false");
    }

    // T-S20
    @Test
    void 当月払いでは_締め日より前の支払日だけを誤りにする() throws Exception {
        assertOnlyError(
                rejected(SourceRequest.named("カードA").closing(20, 0, 19)),
                "paymentDay",
                "当月払いの支払日は、締め日以降にしてください。");

        assertSaved(SourceRequest.named("カードB").closing(20, 0, 20));
        assertSaved(SourceRequest.named("カードC").closing(20, 0, 21));
    }

    // T-S21
    @Test
    void 支払月は0か月後から12か月後まで_日は1日から31日まで登録する() throws Exception {
        assertSaved(SourceRequest.named("カードA").closing(1, 0, 31));
        assertSaved(SourceRequest.named("カードB").closing(31, 12, 1));

        for (int offset : new int[] {-1, 13}) {
            assertOnlyError(
                    rejected(SourceRequest.named("カードC").closing(20, offset, 5)),
                    "paymentMonthOffset",
                    CLOSING_REQUIRED);
        }
        for (int day : new int[] {0, 32}) {
            assertOnlyError(
                    rejected(SourceRequest.named("カードC").closing(day, 1, 5)),
                    "closingDay",
                    CLOSING_REQUIRED);
            assertOnlyError(
                    rejected(SourceRequest.named("カードC").closing(20, 1, day)),
                    "paymentDay",
                    CLOSING_REQUIRED);
        }
    }

    // T-S22
    @Test
    void 複数の項目の誤りを1回ですべて出し_入力を残す() throws Exception {
        String tooLong = "あ".repeat(101);
        SourceRequest request =
                columns(7, 7, 8)
                        .with("name", "<b>1234567890123456</b>")
                        .with("skipHeadRows", "-3")
                        .closing(25, 0, 24)
                        .keywords("チャージ", tooLong);

        String html = rejected(request);

        assertError(html, "name", "カード番号のような長い数字は入力できません。");
        assertError(html, "skipHeadRows", "行数は0以上の整数で入力してください。");
        assertError(html, "shopColumn", COLUMN_DUPLICATED);
        assertError(html, "paymentDay", "当月払いの支払日は、締め日以降にしてください。");
        assertError(html, "keywords", "除外条件は100文字以内で入力してください。");
        assertErrorCount(html, 5);

        assertInput(html, "name", "&lt;b&gt;1234567890123456&lt;/b&gt;");
        assertInput(html, "skipHeadRows", "-3");
        assertInput(html, "dateColumn", "7");
        assertChecked(html, "expenseSign", "MINUS");
        assertThat(html)
                .contains("selected=\"selected\">25日<", "selected=\"selected\">24日<")
                .contains("selected=\"selected\">当月<");
        assertThat(shownKeywords(html)).containsExactly("チャージ", tooLong);
    }

    // T-S23
    @ParameterizedTest
    @ValueSource(strings = {"999999", "abc", "1234567890123456789"})
    void 存在しない取り込み元は404にする(String id) throws Exception {
        mockMvc.perform(get("/sources/" + id + "/edit")).andExpect(status().isNotFound());
        mockMvc.perform(SourceRequest.named("カードA").to("/sources/" + id))
                .andExpect(status().isNotFound());
        // 入力に誤りがあっても、対象がないことを先に知らせる
        mockMvc.perform(SourceRequest.named("").to("/sources/" + id))
                .andExpect(status().isNotFound());
        assertThat(data.sourceCount()).isZero();
    }

    // T-S31
    @Test
    void カンマを含む除外条件を_1件のまま登録する() throws Exception {
        assertSaved(SourceRequest.named("カードA").keywords("a,b"));

        assertThat(data.keywords(data.lastSourceId())).containsExactly("a,b");
    }

    // T-S32
    @Test
    void 除外条件の空欄を除き_同じものをまとめ_入力の順に登録する() throws Exception {
        assertSaved(
                SourceRequest.named("カードA")
                        .keywords("ん", "", "チャージ", " 　\u00a0", "　ん ", "a,b", "あ", "チャージ"));

        assertThat(data.keywords(data.lastSourceId())).containsExactly("ん", "チャージ", "a,b", "あ");
    }

    // T-S33
    @Test
    void 除外条件は100文字まで登録する() throws Exception {
        assertSaved(SourceRequest.named("カードA").keywords("あ".repeat(100)));
        assertThat(data.keywords(data.lastSourceId())).containsExactly("あ".repeat(100));

        assertOnlyError(
                rejected(SourceRequest.named("カードB").keywords("あ".repeat(101), "い".repeat(101))),
                "keywords",
                "除外条件は100文字以内で入力してください。");
    }

    // T-S34
    @Test
    void 除外条件を_送った内容に入れ替える() throws Exception {
        assertSaved(SourceRequest.named("カードA").keywords("1番目", "2番目", "3番目"));
        long id = data.lastSourceId();
        assertSaved(SourceRequest.named("カードB").keywords("ほかの条件"));
        long other = data.lastSourceId();

        assertSaved(SourceRequest.named("カードA").keywords("3番目", "追加", "1番目"), "/sources/" + id);

        assertThat(data.keywords(id)).containsExactly("3番目", "追加", "1番目");
        assertThat(data.keywords(other)).containsExactly("ほかの条件");
    }

    // T-S35
    @Test
    void 除外条件がなくても_登録と変更ができる() throws Exception {
        assertSaved(SourceRequest.named("カードA"));
        long id = data.lastSourceId();
        assertThat(data.keywords(id)).isEmpty();

        assertSaved(SourceRequest.named("カードA").keywords("チャージ"), "/sources/" + id);
        assertSaved(SourceRequest.named("カードA").keywords(""), "/sources/" + id);
        assertThat(data.keywords(id)).isEmpty();
    }

    // T-S41、T-S42
    @Test
    void 設定を変えても取り込み済みの明細は変わらず_名前だけが新しくなる() throws Exception {
        long entry = data.imported("2030-04-12", "2030-05-20", 4980, "残高チャージ", data.food());
        long source = data.lastSourceId();
        String before = data.row(entry);

        assertSaved(
                SourceRequest.named("カードB").closing(10, 2, 15).keywords("チャージ"),
                "/sources/" + source);

        assertThat(data.row(entry)).isEqualTo(before);
        assertThat(html(get("/entries?month=2030-05")))
                .contains(">残高チャージ</td>", ">カードB</td>")
                .doesNotContain("カードA");
        assertThat(html(get("/imports"))).contains(">カードB</td>").doesNotContain("カードA");
    }

    /** 日付、店名、金額の列の番号だけを変えた内容を作る。順番は画面と同じ。 */
    private static SourceRequest columns(int date, int shop, int amount) {
        return SourceRequest.named("カードA")
                .with("dateColumn", date)
                .with("shopColumn", shop)
                .with("amountColumn", amount);
    }

    private void assertSaved(SourceRequest request) throws Exception {
        long before = data.sourceCount();
        assertSaved(request, "/sources");
        assertThat(data.sourceCount()).isEqualTo(before + 1);
    }

    private void assertSaved(SourceRequest request, String url) throws Exception {
        mockMvc.perform(request.to(url))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/sources"));
    }

    private String rejected(SourceRequest request) throws Exception {
        return rejected(request, "/sources");
    }

    /** 保存されずに画面が表示し直されることを確かめ、そのHTMLを返す。 */
    private String rejected(SourceRequest request, String url) throws Exception {
        List<String> before = allRows();
        String html =
                mockMvc.perform(request.to(url))
                        .andExpect(status().isOk())
                        .andExpect(model().attributeHasErrors("sourceForm"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(allRows()).isEqualTo(before);
        return html;
    }

    /** すべての取り込み元の内容。1件も増えず、変わってもいないことを比べるために使う。 */
    private List<String> allRows() {
        return data
                .jdbc()
                .sql("SELECT id FROM import_sources ORDER BY id")
                .query(Long.class)
                .list()
                .stream()
                .map(data::sourceRow)
                .toList();
    }

    private static List<String> shownKeywords(String html) {
        return KEYWORD.matcher(html).results().map(result -> result.group(1)).toList();
    }

    /** 選択肢の文言を、画面に並ぶ順に返す。まだ選んでいないことを表す、はじめの選択肢も含む。 */
    private static List<String> optionTexts(String html, String field) {
        String fromSelect = html.substring(html.indexOf("name=\"" + field + "\""));
        String options = fromSelect.substring(0, fromSelect.indexOf("</select>"));
        return OPTION.matcher(options).results().map(result -> result.group(1)).toList();
    }

    /** 入力欄に、値が入っていることを確かめる。値は、HTMLの書き方で渡す。 */
    private static void assertInput(String html, String field, String value) {
        assertThat(html)
                .containsPattern(
                        "<input[^>]* name=\""
                                + field
                                + "\" value=\""
                                + Pattern.quote(value)
                                + "\"");
    }

    /** ボタンの並びのうち、値の1つが選ばれていることを確かめる。 */
    private static void assertChecked(String html, String field, String value) {
        assertThat(html)
                .containsPattern(
                        "value=\"" + value + "\"[^>]* name=\"" + field + "\" checked=\"checked\"");
    }
}
