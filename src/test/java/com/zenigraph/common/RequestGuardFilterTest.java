package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class RequestGuardFilterTest extends WebTest {

    private static final String HOST = "localhost:8080";

    // T-C03
    @ParameterizedTest
    @ValueSource(strings = {"same-origin", "none"})
    void 同じ画面からの送信を受け付ける(String site) throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店");

        mockMvc.perform(delete(id).header("Sec-Fetch-Site", site))
                .andExpect(status().is3xxRedirection());

        assertThat(data.row(id)).endsWith("削除");
    }

    // T-C04
    @ParameterizedTest
    @ValueSource(strings = {"cross-site", "same-site", ""})
    void ほかのサイトからの送信を拒否する(String site) throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店");

        // Sec-Fetch-Site があるときは、Origin が正しくても受け付けない
        mockMvc.perform(
                        delete(id)
                                .header("Sec-Fetch-Site", site)
                                .header("Origin", "http://localhost:8080"))
                .andExpect(status().isForbidden());

        assertThat(data.row(id)).endsWith("有効");
    }

    // T-C05
    @Test
    void SecFetchSiteがなければ_Originが自分か_ないときだけ受け付ける() throws Exception {
        long first = data.manual("2030-04-13", 1350, "見本青果店");
        long second = data.manual("2030-04-14", 1350, "見本青果店");

        for (String origin :
                new String[] {
                    "http://localhost:3000", "https://localhost:8080", "http://example.com", "null"
                }) {
            mockMvc.perform(delete(first).header("Origin", origin))
                    .andExpect(status().isForbidden());
        }
        assertThat(data.row(first)).endsWith("有効");

        mockMvc.perform(delete(first).header("Origin", "http://" + HOST))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(delete(second)).andExpect(status().is3xxRedirection());
    }

    private static MockHttpServletRequestBuilder delete(long id) {
        return post("/entries/{id}/delete", id).header("Host", HOST);
    }
}
