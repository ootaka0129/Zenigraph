package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.RequestBuilder;

/** CSVを送るテストの共通部分。1つのテストの間は、同じセッションを使う。 */
abstract class ImportTest extends WebTest {

    private static final Pattern TAG_AND_SPACES = Pattern.compile("(?:<[^>]*>|\\s)+");
    private static final Pattern DETAIL_ROW =
            Pattern.compile("<tbody[^>]*>(.*)</tbody>", Pattern.DOTALL);
    private static final Pattern MONTH_INPUT =
            Pattern.compile("name=\"paymentMonth\" value=\"([^\"]*)\"");

    /** 確認画面から履歴を開くリンク。選んだ内容が消えないよう、別のタブで開く */
    protected static final String HISTORY_LINK = "<a target=\"_blank\" href=\"/imports\">";

    protected MockHttpSession session = new MockHttpSession();

    /**
     * 見出しを付けたCSVを、UTF-8で送る要求を作る。
     *
     * @param lines 見出しの後の行。{@code TestData.importableSource} の設定に合わせて、「利用日,金額,店名」の順で書く
     */
    protected RequestBuilder upload(long sourceId, String... lines) {
        String csv = "利用日,金額,店名\n" + String.join("\n", lines);
        MockMultipartFile file =
                new MockMultipartFile(
                        "file", "sample.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        return multipart("/imports/confirm")
                .file(file)
                .param("sourceId", String.valueOf(sourceId))
                .session(session);
    }

    /** 読み取れるCSVを送り、移動先の確認画面のURLを返す。 */
    protected String confirmUrl(long sourceId, String... lines) throws Exception {
        String url =
                mockMvc.perform(upload(sourceId, lines))
                        .andExpect(status().isFound())
                        .andReturn()
                        .getResponse()
                        .getRedirectedUrl();
        assertThat(url).matches("/imports/confirm\\?token=[0-9a-f-]{36}");
        return url;
    }

    /** 読み取れるCSVを送り、移動先の確認画面のHTMLを返す。 */
    protected String confirmHtml(long sourceId, String... lines) throws Exception {
        return open(confirmUrl(sourceId, lines));
    }

    /** 同じセッションで画面を開き、HTMLを返す。 */
    protected String open(String url) throws Exception {
        return html(get(url).session(session));
    }

    /** 送った内容が、選んだ支払月の取り込みとして登録され、取り込みの履歴に移ることを確かめる。 */
    protected void register(ImportRequest request, String paymentMonth) throws Exception {
        int before = data.imports().size();
        mockMvc.perform(request.to("/imports").session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/imports"));
        assertThat(data.imports())
                .hasSize(before + 1)
                .last()
                .asString()
                .endsWith("|" + paymentMonth + "-01");
    }

    /** 表の行を、タグを除いた文字で返す。 */
    protected static List<String> rows(String html) {
        String tableBody =
                DETAIL_ROW.matcher(html).results().map(body -> body.group(1)).findFirst().get();
        return Pattern.compile("</tr>")
                .splitAsStream(tableBody)
                .map(ImportTest::textOf)
                .filter(text -> !text.isEmpty())
                .toList();
    }

    /** 明細の表より前の部分を、タグを除いた文字で返す。 */
    protected static String summary(String html) {
        return textOf(html.substring(html.indexOf("<main"), html.indexOf("<table")));
    }

    /** タグと改行を、1つの空白に置き換える。 */
    protected static String textOf(String html) {
        return TAG_AND_SPACES.matcher(html).replaceAll(" ").strip();
    }

    /** 明細の行にある、import-confirm.js に渡す値を返す。なければ null を返す。 */
    protected static String dataOf(String html, int row, String name) {
        String rowHtml = html.substring(html.indexOf("data-row=\"" + row + "\""));
        Matcher data =
                Pattern.compile("data-" + name + "=\"([^\"]*)\"")
                        .matcher(rowHtml.substring(0, rowHtml.indexOf("</tr>")));
        return data.find() ? data.group(1) : null;
    }

    /** 支払月の欄に入っている値を返す。空欄なら空文字を返す。 */
    protected static String shownMonth(String html) {
        Matcher input = MONTH_INPUT.matcher(html);
        assertThat(input.find()).isTrue();
        return input.group(1);
    }
}
