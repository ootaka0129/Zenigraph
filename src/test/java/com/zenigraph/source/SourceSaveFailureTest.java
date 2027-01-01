package com.zenigraph.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 入力の確認を通った後に、保存で失敗する場合。 */
class SourceSaveFailureTest extends WebTest {

    /** PostgreSQLに保存できない文字（文字コードの番号が0）を含む除外条件。取り込み元を保存した後の、除外条件の登録だけを失敗させる */
    private static final String UNSAVABLE_KEYWORD = "見本\0";

    @MockitoSpyBean private SourceService sourceService;

    // T-S15
    @Test
    void 確認の後に同じ名前が登録されたら_名前の誤りとして表示する() throws Exception {
        long editing = data.source("カードA");
        doAnswer(this::saveAfterOtherTab).when(sourceService).create(any());
        doAnswer(this::saveAfterOtherTab).when(sourceService).update(anyLong(), any());

        for (String url : new String[] {"/sources", "/sources/" + editing}) {
            data.jdbc().sql("DELETE FROM import_sources WHERE name = 'カードB'").update();

            String html = html(SourceRequest.named("カードB").keywords("チャージ").to(url));

            assertOnlyError(html, "name", "同じ名前の取り込み元があります。");
            assertThat(html).contains("value=\"チャージ\"");
        }
        assertThat(data.sourceRow(editing)).startsWith("カードA|");
        assertThat(data.keywords(editing)).isEmpty();
    }

    // T-S36
    @Test
    void 除外条件の登録に失敗したら_新しい登録では何も残らない() throws Exception {
        mockMvc.perform(
                        SourceRequest.named("カードA")
                                .keywords("チャージ", UNSAVABLE_KEYWORD)
                                .to("/sources"))
                .andExpect(status().isInternalServerError());

        assertThat(data.sourceCount()).isZero();
    }

    // T-S36
    @Test
    void 除外条件の登録に失敗したら_変更では前の設定と除外条件が残る() throws Exception {
        mockMvc.perform(SourceRequest.named("カードA").keywords("前の条件").to("/sources"))
                .andExpect(status().isFound());
        long id = data.lastSourceId();
        String before = data.sourceRow(id);

        mockMvc.perform(
                        SourceRequest.named("カードB")
                                .keywords("新しい条件", UNSAVABLE_KEYWORD)
                                .to("/sources/" + id))
                .andExpect(status().isInternalServerError());

        assertThat(data.sourceRow(id)).isEqualTo(before);
        assertThat(data.keywords(id)).containsExactly("前の条件");
    }

    /** 確認が終わった後に、別のタブで「カードB」が登録された状態を作ってから、本来の保存をする。 */
    private Object saveAfterOtherTab(InvocationOnMock invocation) throws Throwable {
        data.source("カードB");
        return invocation.callRealMethod();
    }
}
