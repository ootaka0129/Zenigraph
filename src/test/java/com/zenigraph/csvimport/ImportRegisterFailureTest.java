package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.category.CategoryService;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 確認を通った後に、登録で失敗する場合と、登録している間に別の操作が終わる場合。 */
class ImportRegisterFailureTest extends ImportTest {

    @MockitoSpyBean private ImportService importService;
    @MockitoSpyBean private CategoryService categoryService;

    private long sourceId;

    @BeforeEach
    void createSource() {
        sourceId = data.importableSource("カードA");
    }

    // T-I58
    @Test
    void 確認の後に同じ月が登録されたら_取り込み済みの月として表示し直す() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,1000,見本書店");
        doAnswer(
                        invocation -> {
                            inAnotherThread(() ->
                                    data.importedFrom(
                                            sourceId, "2030-04-02", "2030-05-05", 1, "見本商店"));
                            return invocation.callRealMethod();
                        })
                .when(importService)
                .register(any(), any(), any());

        String shownAgain =
                html(
                        ImportRequest.of(html)
                                .category(1, data.food())
                                .to("/imports")
                                .session(session));

        assertThat(shownAgain)
                .contains("id=\"paymentMonth-error\">2030年5月支払い分は取り込み済みです。")
                .contains("data-imported-months=\"2030-05\"");
        assertThat(rows(shownAgain)).containsExactly("✓ 2030/04/01 見本書店 1,000円 食費");
        assertThat(data.count()).isEqualTo(1);
        assertThat(data.shopCategories()).isEmpty();
    }

    // T-I61。取り込みと明細を登録した後の、最後の記録で失敗させる
    @Test
    void 途中で失敗したら_何も残さず_確認の内容は残して_もう一度登録できる() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,1000,見本書店", "2030/4/2,2000,見本青果店");
        ImportRequest request =
                ImportRequest.of(html).withAll("category", "1:" + data.food(), "2:" + data.food());
        doCallRealMethod()
                .doThrow(new IllegalStateException())
                .doCallRealMethod()
                .when(categoryService)
                .recordShopCategory(anyString(), anyLong());

        mockMvc.perform(request.to("/imports").session(session))
                .andExpect(status().isInternalServerError());

        assertThat(data.imports()).isEmpty();
        assertThat(data.count()).isZero();
        assertThat(data.shopCategories()).isEmpty();

        mockMvc.perform(request.to("/imports").session(session)).andExpect(status().isFound());
        assertThat(data.count()).isEqualTo(2);
        assertThat(data.shopCategories()).hasSize(2);
    }

    // T-I66
    @Test
    void 登録している間に別のCSVを読み取ったら_新しい確認の内容を残す() throws Exception {
        String html = confirmHtml(sourceId, "2030/4/1,1000,見本書店");
        AtomicReference<String> latestUrl = new AtomicReference<>();
        doAnswer(
                        invocation -> {
                            latestUrl.set(
                                    inAnotherThread(
                                            () -> confirmUrl(sourceId, "2030/4/2,2000,見本青果店")));
                            return invocation.callRealMethod();
                        })
                .when(importService)
                .register(any(), any(), any());

        mockMvc.perform(ImportRequest.of(html).to("/imports").session(session))
                .andExpect(status().isFound());

        assertThat(data.lastRow()).contains("見本書店");
        assertThat(open(latestUrl.get())).contains("見本青果店");
    }

    /** 別のタブや、別に起動したアプリの代わりに、別のスレッドで実行する。登録のトランザクションに含まれるのを防ぐため。 */
    private static <T> T inAnotherThread(Callable<T> operation) throws Exception {
        try (ExecutorService thread = Executors.newSingleThreadExecutor()) {
            return thread.submit(operation).get();
        }
    }
}
