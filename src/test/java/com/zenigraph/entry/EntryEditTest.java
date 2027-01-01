package com.zenigraph.entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class EntryEditTest extends WebTest {

    private static final String WARNING = "日付、金額、店名が同じ明細がすでにあります。";

    @Test
    void 手入力の明細の編集画面に_今の内容を表示する() throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店", data.food(), "架空の備考");

        String html = html(id);

        assertThat(html)
                .contains("action=\"/entries/" + id + "\"", "明細の編集</h1>")
                .contains("value=\"2030-04-13\"", "value=\"1350\"", "value=\"見本青果店\"", ">架空の備考<")
                .containsPattern("value=\"EXPENSE\"[^>]*checked")
                .containsPattern("value=\"CASH\"[^>]*checked")
                .containsPattern("value=\"" + data.food() + "\" checked");
    }

    @Test
    void CSVの明細の編集画面は_カテゴリと備考だけを編集できる() throws Exception {
        long id = imported("2030-04-13", 1350, "見本青果店");

        assertThat(html(id))
                .contains("action=\"/entries/" + id + "/imported\"")
                .contains("カテゴリと備考だけを変更できます。", "<td>カードA</td>", "<td>2030/05/20</td>")
                .contains("name=\"categoryId\"", "name=\"note\"")
                .doesNotContain("name=\"amount\"", "name=\"shopName\"", "給与");
    }

    // T-E25
    @Test
    void 内容を変えずに保存できる() throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店");

        assertSaved(EntryRequest.expense(data.food()), "/entries/" + id);
    }

    // T-E26
    @Test
    void ほかの明細と同じ内容にすると警告する() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店");
        long id = data.manual("2030-04-14", 1350, "見本青果店");
        String before = data.row(id);

        mockMvc.perform(EntryRequest.expense(data.food()).to("/entries/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(WARNING)));
        assertThat(data.row(id)).isEqualTo(before);

        assertSaved(EntryRequest.expense(data.food()).with("note", "2回目"), "/entries/" + id);
    }

    // T-E31
    @Test
    void 利用日を変えると_支払日と更新日時も変わる() throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店");

        assertSaved(
                EntryRequest.expense(data.food()).with("usedOn", "2030-06-01"), "/entries/" + id);

        assertThat(data.row(id))
                .isEqualTo("EXPENSE|2030-06-01|2030-06-01|1350|見本青果店|CASH|食費|NULL|有効");
        assertThat(updated(id)).isTrue();
    }

    // T-E32
    @Test
    void 支出を収入に変えると_支払方法が空になる() throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店");
        EntryRequest request = EntryRequest.expense(data.food()).with("entryType", "INCOME");

        mockMvc.perform(request.to("/entries/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("カテゴリを選んでください。")));

        assertSaved(request.with("categoryId", data.salary()), "/entries/" + id);
        assertThat(data.row(id))
                .isEqualTo("INCOME|2030-04-13|2030-04-13|1350|見本青果店|NULL|給与|NULL|有効");
    }

    // T-E33
    @Test
    void CSVの明細は_ほかの項目が送られても_カテゴリと備考だけを変える() throws Exception {
        long id = imported("2030-04-13", 1350, "見本青果店");

        assertSaved(
                EntryRequest.expense(data.food())
                        .with("usedOn", "2030-01-01")
                        .with("amount", "9")
                        .with("shopName", "別の店")
                        .with("note", "架空の備考"),
                "/entries/" + id + "/imported");

        assertThat(data.row(id))
                .isEqualTo("EXPENSE|2030-04-13|2030-05-20|1350|見本青果店|NULL|食費|架空の備考|有効");
    }

    // T-E34
    @Test
    void 種類の違う明細の送り先では404にする() throws Exception {
        long manual = data.manual("2030-04-13", 1350, "見本青果店");
        long imported = imported("2030-04-20", 1350, "見本青果店");
        String manualRow = data.row(manual);
        String importedRow = data.row(imported);
        EntryRequest request = EntryRequest.expense(data.uncategorized()).with("note", "変更されない備考");

        assertNotFound(request, "/entries/" + manual + "/imported");
        assertNotFound(request, "/entries/" + imported);
        assertNotFound(request, "/entries/" + imported + "/delete");

        assertThat(data.row(manual)).isEqualTo(manualRow);
        assertThat(data.row(imported)).isEqualTo(importedRow);
    }

    // T-E35、T-C13
    @Test
    void 削除済みと_存在しない明細は404にする() throws Exception {
        long manual = data.manual("2030-04-13", 1350, "見本青果店");
        long imported = imported("2030-04-20", 1350, "見本青果店");
        data.markDeleted(manual);
        data.markDeleted(imported);

        for (String id :
                List.of("" + manual, "" + imported, "999999", "abc", "1234567890123456789")) {
            mockMvc.perform(get("/entries/" + id + "/edit")).andExpect(status().isNotFound());
            // 入力に誤りがあっても、対象がないことを先に知らせる
            assertNotFound(EntryRequest.empty(), "/entries/" + id);
            assertNotFound(EntryRequest.expense(data.food()), "/entries/" + id);
            assertNotFound(EntryRequest.expense(data.food()), "/entries/" + id + "/imported");
            assertNotFound(EntryRequest.empty(), "/entries/" + id + "/delete");
        }
        assertThat(data.shopCategories()).isEmpty();
    }

    // T-E36。詳細設計の4章「店名とカテゴリの記録」の表の順
    @ParameterizedTest
    @CsvSource({
        "見本青果店, 未分類, 見本青果店, 食費, 見本青果店=食費",
        "見本青果店, 未分類, 架空書店, 娯楽, 架空書店=娯楽",
        "見本青果店, 食費, 架空書店, 食費, ",
        ", 未分類, '', 食費, ",
    })
    void 支出のカテゴリを変えたときだけ_店名とカテゴリを記録する(
            String shopBefore, String before, String shopAfter, String after, String recorded)
            throws Exception {
        long id =
                data.manual(
                        "2030-04-13", 1350, shopBefore, data.categoryId("EXPENSE", before), null);

        assertSaved(
                EntryRequest.expense(data.categoryId("EXPENSE", after)).with("shopName", shopAfter),
                "/entries/" + id);

        assertThat(data.shopCategories())
                .isEqualTo(recorded == null ? List.of() : List.of(recorded));
    }

    // T-E36（5例目）
    @Test
    void 収入を支出に変えても_店名とカテゴリを記録しない() throws Exception {
        long id = data.income("2030-04-13", 1350, "見本青果店");

        assertSaved(EntryRequest.expense(data.food()), "/entries/" + id);

        assertThat(data.shopCategories()).isEmpty();
    }

    // T-E37
    @Test
    void 同じ店名のカテゴリを2回変えると_最後のカテゴリが残り_ほかの明細は変わらない() throws Exception {
        long manual = data.manual("2030-04-13", 1350, "見本青果店", data.uncategorized(), null);
        long imported = imported("2030-04-20", 980, "見本青果店");
        long other = imported("2030-04-21", 500, "見本青果店");

        assertSaved(EntryRequest.expense(data.food()), "/entries/" + manual);
        assertThat(data.shopCategories()).containsExactly("見本青果店=食費");
        assertSaved(
                EntryRequest.empty().with("categoryId", data.categoryId("EXPENSE", "日用品")),
                "/entries/" + imported + "/imported");

        assertThat(data.shopCategories()).containsExactly("見本青果店=日用品");
        assertThat(data.row(other)).contains("|未分類|");
    }

    // T-E39（候補に出ないことは ShopControllerTest で確かめる）
    @Test
    void 手入力の明細を削除すると_一覧と重複の確認に出ず_行は残る() throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店", data.food(), "架空の備考");

        mockMvc.perform(EntryRequest.empty().to("/entries/" + id + "/delete"))
                .andExpect(status().isFound())
                .andExpect(flash().attribute("messageKey", "entry.message.deleted"));

        assertThat(data.row(id))
                .isEqualTo("EXPENSE|2030-04-13|2030-04-13|1350|見本青果店|CASH|食費|架空の備考|削除");
        assertThat(updated(id)).isTrue();
        mockMvc.perform(get("/entries?month=2030-04"))
                .andExpect(content().string(containsString("この条件の明細はありません。")));
        mockMvc.perform(EntryRequest.expense(data.food()).to("/entries"))
                .andExpect(status().isFound());
    }

    // T-E40
    @Test
    void CSVの明細の備考も確認し_同じ内容の明細があっても警告しない() throws Exception {
        long id = imported("2030-04-13", 1350, "見本青果店");
        data.manual("2030-04-13", 1350, "見本青果店");
        String url = "/entries/" + id + "/imported";
        EntryRequest request = EntryRequest.empty().with("categoryId", data.food());

        mockMvc.perform(request.with("note", "備".repeat(501)).to(url))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("備考は500文字以内で入力してください。")));
        mockMvc.perform(request.with("note", "12345678901234").to(url))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("カード番号のような長い数字は入力できません。")));
        assertThat(data.row(id)).contains("|未分類|NULL|");

        assertSaved(request.with("note", ""), url);
        assertThat(data.row(id)).contains("|食費|NULL|");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x", "999999", "給与"})
    void CSVの明細に_支出のカテゴリ以外を保存しない(String category) throws Exception {
        long id = imported("2030-04-13", 1350, "見本青果店");
        String value = category.equals("給与") ? "" + data.salary() : category;

        mockMvc.perform(
                        EntryRequest.empty()
                                .with("categoryId", value)
                                .to("/entries/" + id + "/imported"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("カテゴリを選んでください。")));

        assertThat(data.row(id)).contains("|未分類|");
    }

    private long imported(String usedOn, int amount, String shopName) {
        long importId =
                data.jdbc()
                        .sql("SELECT max(id) FROM imports")
                        .query(Long.class)
                        .optional()
                        .orElseGet(() -> data.importOf("カードA", "2030-05"));
        return data.imported(
                importId, usedOn, "2030-05-20", amount, shopName, data.uncategorized());
    }

    private String html(long id) throws Exception {
        return mockMvc.perform(get("/entries/" + id + "/edit"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private boolean updated(long id) {
        return data.jdbc()
                .sql("SELECT updated_at > created_at FROM entries WHERE id = ?")
                .param(id)
                .query(Boolean.class)
                .single();
    }

    private void assertSaved(EntryRequest request, String url) throws Exception {
        mockMvc.perform(request.to(url))
                .andExpect(status().isFound())
                .andExpect(flash().attribute("messageKey", "entry.message.saved"));
    }

    private void assertNotFound(EntryRequest request, String url) throws Exception {
        mockMvc.perform(request.to(url)).andExpect(status().isNotFound());
    }
}
