package com.zenigraph.entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.category.CategoryService;
import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class EntryRollbackTest extends WebTest {

    @MockitoSpyBean private CategoryService categoryService;

    // T-E38
    @Test
    void 店名とカテゴリの記録に失敗したら_明細の変更も取り消す() throws Exception {
        long manual = data.manual("2030-04-13", 1350, "見本青果店", data.uncategorized(), null);
        long importId = data.importOf("カードA", "2030-05");
        long imported =
                data.imported(
                        importId, "2030-04-20", "2030-05-20", 980, "架空書店", data.uncategorized());
        String manualRow = data.row(manual);
        String importedRow = data.row(imported);
        doThrow(new IllegalStateException())
                .when(categoryService)
                .recordShopCategory(anyString(), anyLong());

        EntryRequest request = EntryRequest.expense(data.food()).with("note", "取り消される備考");
        mockMvc.perform(request.to("/entries/" + manual))
                .andExpect(status().isInternalServerError());
        mockMvc.perform(request.to("/entries/" + imported + "/imported"))
                .andExpect(status().isInternalServerError());

        assertThat(data.row(manual)).isEqualTo(manualRow);
        assertThat(data.row(imported)).isEqualTo(importedRow);
    }
}
