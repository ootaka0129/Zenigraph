package com.zenigraph.entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 編集や削除の後に、元の一覧に戻る。 */
class ListReturnTest extends WebTest {

    private long manual;
    private long imported;

    @BeforeEach
    void createEntries() {
        manual = data.manual("2030-04-13", 1350, "見本青果店");
        long importId = data.importOf("カードA", "2030-05");
        imported = data.imported(importId, "2030-04-20", "2030-05-20", 980, "架空書店", data.food());
    }

    // T-E41
    @Test
    void 絞り込みを保って一覧に戻る() throws Exception {
        long category = data.uncategorized();
        String list = "/entries?month=2030-03&basis=USED&categoryId=" + category;

        assertReturnsTo(list, filter(edit(), "2030-03", "USED", category), "/entries/" + manual);
        assertReturnsTo(
                list,
                filter(edit(), "2030-03", "USED", category),
                "/entries/" + imported + "/imported");
        assertReturnsTo(
                list,
                filter(EntryRequest.empty(), "2030-03", "USED", category),
                "/entries/" + manual + "/delete");
    }

    // T-E41
    @Test
    void 一覧の編集と削除に_今の絞り込みが付いている() throws Exception {
        String query = "month=2030-04&basis=USED&categoryId=" + data.food();
        String html =
                mockMvc.perform(get("/entries?" + query))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        assertThat(html)
                .contains(
                        "/entries/%d/edit?listMonth=2030-04&amp;listBasis=USED&amp;listCategoryId=%d\""
                                .formatted(imported, data.food()))
                .contains(
                        "name=\"listMonth\" value=\"2030-04\"",
                        "name=\"listBasis\" value=\"USED\"",
                        "name=\"listCategoryId\" value=\"" + data.food() + "\"");

        mockMvc.perform(
                        get("/entries/" + manual + "/edit")
                                .param("listMonth", "2030-04")
                                .param("listBasis", "USED")
                                .param("listCategoryId", "" + data.food()))
                .andExpect(
                        content()
                                .string(
                                        containsString(
                                                "href=\"/entries?"
                                                        + query.replace("&", "&amp;")
                                                        + "\"")));
    }

    @Test
    void カテゴリを指定していなければ_すべてのカテゴリの一覧に戻る() throws Exception {
        assertReturnsTo(
                "/entries?month=2030-03&basis=USED",
                filter(edit(), "2030-03", "USED", ""),
                "/entries/" + manual);
    }

    // T-E42
    @Test
    void 入力の誤りをはさんでも_絞り込みを保つ() throws Exception {
        for (String url :
                new String[] {"/entries/" + manual, "/entries/" + imported + "/imported"}) {
            EntryRequest request = filter(edit(), "2030-03", "USED", data.food());
            mockMvc.perform(request.with("categoryId", "").to(url))
                    .andExpect(status().isOk())
                    .andExpect(
                            content()
                                    .string(containsString("name=\"listMonth\" value=\"2030-03\"")))
                    .andExpect(
                            content().string(containsString("name=\"listBasis\" value=\"USED\"")))
                    .andExpect(
                            content()
                                    .string(
                                            containsString(
                                                    "name=\"listCategoryId\" value=\""
                                                            + data.food()
                                                            + "\"")));
        }
    }

    // T-E43、T-E44
    @ParameterizedTest
    @CsvSource({
        ", USED, ",
        "x, USED, ",
        "1999-12, USED, ",
        "2030-03, , ",
        "2030-03, x, ",
        "2030-03, USED, 999999",
        "2030-03, USED, x",
        "https://example.com/, USED, ",
        "//example.com, PAID, ",
    })
    void 絞り込みの値が正しくなければ_保存して支払日の月に戻る(String month, String basis, String categoryId)
            throws Exception {
        EntryRequest request = edit().with("usedOn", "2030-06-01");
        if (month != null) {
            request.with("listMonth", month);
        }
        if (basis != null) {
            request.with("listBasis", basis);
        }
        if (categoryId != null) {
            request.with("listCategoryId", categoryId);
        }

        // 手入力は保存した後の支払日、CSVの明細と削除は、その明細の支払日を使う
        assertReturnsTo("/entries?month=2030-06&basis=PAID", request, "/entries/" + manual);
        assertThat(data.row(manual)).contains("2030-06-01");
        assertReturnsTo(
                "/entries?month=2030-05&basis=PAID", request, "/entries/" + imported + "/imported");
        assertReturnsTo(
                "/entries?month=2030-06&basis=PAID", request, "/entries/" + manual + "/delete");
    }

    private EntryRequest edit() {
        return EntryRequest.expense(data.food());
    }

    private static EntryRequest filter(
            EntryRequest request, String month, String basis, Object categoryId) {
        return request.with("listMonth", month)
                .with("listBasis", basis)
                .with("listCategoryId", categoryId);
    }

    private void assertReturnsTo(String list, EntryRequest request, String url) throws Exception {
        mockMvc.perform(request.to(url))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(list));
    }
}
