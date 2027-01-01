package com.zenigraph.entry;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.json.JsonCompareMode;

class ShopControllerTest extends WebTest {

    // T-E51、T-E52、T-E39
    @Test
    void 店名を区分ごとに_最後に使った日の新しい順に返す() throws Exception {
        data.manual("2030-04-01", 100, "B-shop");
        data.manual("2030-04-20", 100, "B-shop");
        data.manual("2030-04-10", 100, "C-shop");
        data.manual("2030-04-10", 100, "A-shop");
        data.manual("2030-04-25", 100, null);
        data.markDeleted(data.manual("2030-04-26", 100, "削除した店"));
        long importId = data.importOf("カードA", "2030-06");
        data.imported(importId, "2030-04-15", "2030-06-20", 100, "CSVの店", data.food());
        data.income("2030-04-25", 250000, "架空株式会社");

        assertShops("EXPENSE", "[\"B-shop\",\"CSVの店\",\"A-shop\",\"C-shop\"]");
        assertShops("INCOME", "[\"架空株式会社\"]");
    }

    @Test
    void 店名がなければ空の配列を返す() throws Exception {
        assertShops("EXPENSE", "[]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?type=", "?type=x"})
    void 区分が正しくなければ400にする(String query) throws Exception {
        mockMvc.perform(get("/api/shops" + query)).andExpect(status().isBadRequest());
    }

    private void assertShops(String type, String json) throws Exception {
        mockMvc.perform(get("/api/shops").param("type", type))
                .andExpect(status().isOk())
                .andExpect(content().json(json, JsonCompareMode.STRICT));
    }
}
