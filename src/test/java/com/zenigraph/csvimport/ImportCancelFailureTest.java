package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.entry.EntryMapper;
import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 取り消しの途中で失敗する場合。 */
class ImportCancelFailureTest extends WebTest {

    @MockitoSpyBean private EntryMapper entryMapper;

    // T-I75
    @Test
    void 明細の論理削除に失敗したら_取り込みも取り消さない() throws Exception {
        long entry =
                data.importedFrom(
                        data.importableSource("カードA"), "2030-04-01", "2030-05-05", 1000, "見本書店");
        long importId = data.jdbc().sql("SELECT id FROM imports").query(Long.class).single();
        doThrow(new IllegalStateException()).when(entryMapper).deleteImported(anyLong());

        mockMvc.perform(post("/imports/" + importId + "/cancel"))
                .andExpect(status().isInternalServerError());

        assertThat(
                        data.jdbc()
                                .sql("SELECT canceled_at IS NULL FROM imports")
                                .query(Boolean.class)
                                .single())
                .isTrue();
        assertThat(data.row(entry)).endsWith("|有効");
    }
}
