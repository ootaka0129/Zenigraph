package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.nio.charset.StandardCharsets;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.RequestBuilder;

/** CSVを送るテストの共通部分。1つのテストの間は、同じセッションを使う。 */
abstract class ImportTest extends WebTest {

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
}
