package com.zenigraph.entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

class EntryCreateTest extends WebTest {

    private static final Pattern FIELD_ERROR = Pattern.compile("class=\"error fielderror\"");

    @Test
    void 登録の画面は_支出と今日の日付で始まる() throws Exception {
        String html =
                mockMvc.perform(get("/entries/new"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        assertThat(html)
                .contains("value=\"2030-04-01\"")
                .contains("カードや後払いの支出と引き落とし額、チャージ、CSVで取り込む支出は入力しないでください。")
                .containsPattern("value=\"EXPENSE\"[^>]*checked")
                .doesNotContain("fielderror", "same-entries");
    }

    // T-E11、T-E20
    @Test
    void 支出を登録すると_利用日の月の一覧に移り_メッセージが1回だけ出る() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                EntryRequest.expense(data.food())
                                        .with("shopName", "　見本青果店 ")
                                        .with("usedOn", "2030-05-13")
                                        .to("/entries"))
                        .andExpect(status().isFound())
                        .andExpect(redirectedUrl("/entries?month=2030-05"))
                        .andReturn();

        assertThat(data.lastRow())
                .isEqualTo("EXPENSE|2030-05-13|2030-05-13|1350|見本青果店|CASH|食費|NULL|有効");
        assertThat(data.shopCategories()).isEmpty();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession();
        String url = result.getResponse().getRedirectedUrl();
        String message = "明細を登録しました。";
        assertThat(html(url, session)).contains(message);
        assertThat(html(url, session)).doesNotContain(message);
    }

    // T-E12
    @ParameterizedTest
    @ValueSource(strings = {"CASH", "x"})
    void 収入では_送られた支払方法を無視する(String paymentMethod) throws Exception {
        mockMvc.perform(
                        EntryRequest.income(data.salary())
                                .with("paymentMethod", paymentMethod)
                                .to("/entries"))
                .andExpect(status().isFound());

        assertThat(data.lastRow())
                .isEqualTo("INCOME|2030-04-13|2030-04-13|1350|架空株式会社|NULL|給与|NULL|有効");
    }

    // T-E13
    @ParameterizedTest
    @CsvSource({
        "entryType, 区分を選んでください。",
        "usedOn, 日付を正しく入力してください。",
        "amount, 金額は1円以上の整数で入力してください。",
        "paymentMethod, 支払方法を選んでください。",
        "categoryId, カテゴリを選んでください。",
    })
    void 必須の項目がなければ_その項目の下に理由を出す(String field, String message) throws Exception {
        String missing = rejected(EntryRequest.expense(data.food()).without(field));
        assertOnlyError(missing, field, message);

        String empty = rejected(EntryRequest.expense(data.food()).with(field, ""));
        assertOnlyError(empty, field, message);

        String broken = rejected(EntryRequest.expense(data.food()).with(field, "x"));
        assertOnlyError(broken, field, message);
    }

    // T-E14
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "0|false",
                "-1|false",
                "1|true",
                "2147483647|true",
                "2147483648|false",
                "1,350|false",
                "13.5|false",
                "1e3|false",
                "１３５０|true",
            })
    void 金額は1円以上の整数だけを登録する(String amount, boolean accepted) throws Exception {
        assertAccepted(EntryRequest.expense(data.food()).with("amount", amount), accepted);
    }

    // T-E15
    @ParameterizedTest
    @CsvSource({
        "1999-12-31, false",
        "2000-01-01, true",
        "2099-12-31, true",
        "2100-01-01, false",
        "2030-02-30, false",
        "2030/04/13, false",
        "2030-4-1, false",
    })
    void 実在する日付で_範囲の中だけを登録する(String usedOn, boolean accepted) throws Exception {
        assertAccepted(EntryRequest.expense(data.food()).with("usedOn", usedOn), accepted);
    }

    // T-E16
    @Test
    void 店名は200文字_備考は500文字まで登録する() throws Exception {
        long food = data.food();
        assertAccepted(EntryRequest.expense(food).with("shopName", "店".repeat(200)), true);
        assertAccepted(EntryRequest.expense(food).with("note", "備".repeat(500)), true);

        assertOnlyError(
                rejected(EntryRequest.expense(food).with("shopName", "店".repeat(201))),
                "shopName",
                "店名は200文字以内で入力してください。");
        assertOnlyError(
                rejected(EntryRequest.expense(food).with("note", "備".repeat(501))),
                "note",
                "備考は500文字以内で入力してください。");
    }

    // T-E17
    @Test
    void 改行を1文字と数えて500文字の備考を登録できる() throws Exception {
        String note = "あ".repeat(249) + "\r\n" + "い".repeat(250);

        assertAccepted(EntryRequest.expense(data.food()).with("note", note), true);

        assertThat(data.lastRow()).contains("あ\nい");
    }

    // T-E18
    @ParameterizedTest
    @ValueSource(strings = {"shopName", "note"})
    void 長い数字を登録しない(String field) throws Exception {
        assertOnlyError(
                rejected(EntryRequest.expense(data.food()).with(field, "1234-5678-9012-34")),
                field,
                "カード番号のような長い数字は入力できません。");
    }

    // T-E19
    @Test
    void 区分の違うカテゴリと_存在しないカテゴリを登録しない() throws Exception {
        for (long categoryId : new long[] {data.salary(), 999999}) {
            assertOnlyError(
                    rejected(EntryRequest.expense(categoryId)), "categoryId", "カテゴリを選んでください。");
        }
    }

    // T-C33
    @Test
    void 一つの項目に複数の誤りがあっても_理由は1つだけ出す() throws Exception {
        assertOnlyError(
                rejected(EntryRequest.expense(data.food()).with("shopName", "1".repeat(201))),
                "shopName",
                "店名は200文字以内で入力してください。");
    }

    @Test
    void 複数の項目の誤りをまとめて出し_入力を残す() throws Exception {
        String html =
                rejected(
                        EntryRequest.expense(data.food())
                                .with("amount", "0")
                                .with("paymentMethod", "")
                                .with("shopName", "<b>見本</b>")
                                .with("note", "架空の備考"));

        assertThat(FIELD_ERROR.matcher(html).results().count()).isEqualTo(2);
        assertThat(html)
                .contains("value=\"2030-04-13\"", "value=\"&lt;b&gt;見本&lt;/b&gt;\"", ">架空の備考<")
                .containsPattern("value=\"" + data.food() + "\" checked");
    }

    private void assertAccepted(EntryRequest request, boolean accepted) throws Exception {
        long before = data.count();
        if (accepted) {
            mockMvc.perform(request.to("/entries"))
                    .andExpect(status().isFound())
                    .andExpect(flash().attribute("messageKey", "entry.message.created"));
            assertThat(data.count()).isEqualTo(before + 1);
        } else {
            rejected(request);
        }
    }

    /** 登録されずに画面が表示し直されることを確かめ、そのHTMLを返す。 */
    private String rejected(EntryRequest request) throws Exception {
        long before = data.count();
        String html =
                mockMvc.perform(request.to("/entries"))
                        .andExpect(status().isOk())
                        .andExpect(model().attributeHasErrors("entryForm"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(data.count()).isEqualTo(before);
        return html;
    }

    private static void assertOnlyError(String html, String field, String message) {
        assertThat(html).contains("id=\"" + field + "-error\">" + message + "</span>");
        assertThat(FIELD_ERROR.matcher(html).results().count()).isEqualTo(1);
    }

    private String html(String url, MockHttpSession session) throws Exception {
        return mockMvc.perform(get(url).session(session))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }
}
