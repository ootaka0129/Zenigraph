package com.zenigraph.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/** MockMvcとテスト用のデータベースを使うテストの共通部分。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestData.class, FixedClock.class})
public abstract class WebTest {

    private static final Pattern FIELD_ERROR = Pattern.compile("class=\"error fielderror\"");

    @Autowired protected MockMvc mockMvc;

    @Autowired protected TestData data;

    @BeforeEach
    void cleanDatabase() {
        data.clean();
    }

    /** 要求を送り、状態コードが200であることを確かめて、画面のHTMLを返す。 */
    protected String html(RequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    /** 画面に出た入力の誤りが、その項目の1つだけであることを確かめる。 */
    protected static void assertOnlyError(String html, String field, String message) {
        assertError(html, field, message);
        assertErrorCount(html, 1);
    }

    /** 項目の下に、理由が出ていることを確かめる。 */
    protected static void assertError(String html, String field, String message) {
        assertThat(html).contains("id=\"" + field + "-error\">" + message + "</span>");
    }

    /** 画面に出た入力の誤りの数を確かめる。 */
    protected static void assertErrorCount(String html, int count) {
        assertThat(FIELD_ERROR.matcher(html).results().count()).isEqualTo(count);
    }
}
