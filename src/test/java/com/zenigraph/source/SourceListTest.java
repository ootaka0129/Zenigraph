package com.zenigraph.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SourceListTest extends WebTest {

    private static final Pattern NAME = Pattern.compile("<td><b>(.*?)</b></td>");

    // T-S01。詳細設計の2章の表の順
    @ParameterizedTest
    @CsvSource({
        "true, 20, 1, 5, '20日締め、翌月5日払い'",
        "true, 31, 1, 20, '月末締め、翌月20日払い'",
        "true, 20, 0, 31, '20日締め、当月末日払い'",
        "true, 31, 2, 31, '月末締め、2か月後の末日払い'",
        "false, '', '', '', 締め日なし（まだ取り込めません）",
    })
    void 締め日と支払日を文で表示する(
            boolean hasClosingDay,
            String closingDay,
            String paymentMonthOffset,
            String paymentDay,
            String text)
            throws Exception {
        save(
                SourceRequest.named("カードA")
                        .with("hasClosingDay", hasClosingDay)
                        .closing(closingDay, paymentMonthOffset, paymentDay),
                "/sources");

        assertThat(list()).contains("<td>" + text + "</td>", ">Shift_JIS</td>");
    }

    // T-S02
    @Test
    void 登録した順に並べ_編集へのリンクを出す() throws Exception {
        long first = data.source("んの取り込み元");
        long second = data.source("あの取り込み元");
        save(SourceRequest.named("名前を変えた取り込み元"), "/sources/" + first);

        String html = list();

        assertThat(NAME.matcher(html).results().map(result -> result.group(1)))
                .containsExactly("名前を変えた取り込み元", "あの取り込み元");
        assertThat(html)
                .contains("/sources/" + first + "/edit", "/sources/" + second + "/edit")
                .doesNotContain("取り込み元がまだありません。");
    }

    // T-S02
    @Test
    void 取り込み元がなければ_追加への案内を出す() throws Exception {
        assertThat(list())
                .contains("取り込み元がまだありません。", "href=\"/sources/new\"")
                .doesNotContain("<table");
    }

    @Test
    void 名前をHTMLとして扱わない() throws Exception {
        data.source("<b>見本</b>${7*7}");

        assertThat(list()).contains("&lt;b&gt;見本&lt;/b&gt;${7*7}").doesNotContain("<b>見本");
    }

    @Test
    void どの画面のメニューにも_取り込み元を出す() throws Exception {
        assertThat(html(get("/entries"))).contains("<a href=\"/sources\">取り込み元</a>");
        assertThat(list()).contains("<a href=\"/sources\" aria-current=\"page\">取り込み元</a>");
    }

    private String list() throws Exception {
        return html(get("/sources"));
    }

    private void save(SourceRequest request, String url) throws Exception {
        mockMvc.perform(request.to(url)).andExpect(status().isFound());
    }
}
