package com.zenigraph.support;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
}
