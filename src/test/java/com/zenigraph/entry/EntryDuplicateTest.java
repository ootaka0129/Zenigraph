package com.zenigraph.entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EntryDuplicateTest extends WebTest {

    private static final String WARNING = "日付、金額、店名が同じ明細がすでにあります。別の明細として登録する場合は、備考を入力してください。";

    // T-E21。詳細設計の3章「同じ明細の検索」の表の順
    @ParameterizedTest
    @CsvSource({
        "手入力, 見本青果店, 見本青果店, '', true",
        "手入力, 見本青果店, 見本青果店, ' 　', true",
        "手入力, 見本青果店, 見本青果店, 2回目の買い物, false",
        "手入力, 見本青果店, '', '', false",
        "手入力, , '', '', true",
        "削除済み, , '', '', false",
        "CSV, 見本青果店, 見本青果店, '', true",
    })
    void 同じ明細があれば_備考を入力するまで登録しない(
            String existing, String existingShop, String shop, String note, boolean warned)
            throws Exception {
        if (existing.equals("CSV")) {
            long importId = data.importOf("カードA", "2030-05");
            data.imported(importId, "2030-04-13", "2030-05-20", 1350, existingShop, data.food());
        } else {
            long id = data.manual("2030-04-13", 1350, existingShop);
            if (existing.equals("削除済み")) {
                data.markDeleted(id);
            }
        }

        assertWarned(
                EntryRequest.expense(data.food()).with("shopName", shop).with("note", note),
                warned);
    }

    // T-E22
    @Test
    void 区分_日付_金額_店名のどれかが違えば_警告なしで登録する() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店");

        EntryRequest income = EntryRequest.income(data.salary()).with("shopName", "見本青果店");
        assertWarned(income, false);
        assertWarned(EntryRequest.expense(data.food()).with("usedOn", "2030-04-14"), false);
        assertWarned(EntryRequest.expense(data.food()).with("amount", "1351"), false);
        assertWarned(EntryRequest.expense(data.food()).with("shopName", "見本青果店２"), false);
    }

    @Test
    void 店名の全角と半角_大文字と小文字を区別し_前後の空白だけを除いて比べる() throws Exception {
        data.manual("2030-04-13", 1350, "Mihon");

        assertWarned(EntryRequest.expense(data.food()).with("shopName", "mihon"), false);
        assertWarned(EntryRequest.expense(data.food()).with("shopName", "Ｍｉｈｏｎ"), false);
        assertWarned(EntryRequest.expense(data.food()).with("shopName", "　Mihon "), true);
    }

    // T-E23
    @Test
    void 警告に_同じ明細をすべて_備考と入力元も付けて出し_入力を残す() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店", data.food(), "朝の買い物");
        data.manual("2030-04-13", 1350, "見本青果店");
        long importId = data.importOf("カードA", "2030-05");
        data.imported(importId, "2030-04-13", "2030-05-20", 1350, "見本青果店", data.food());

        String html = assertWarned(EntryRequest.expense(data.food()), true);

        assertThat(html)
                .contains("2030/04/13　1,350円　見本青果店（手入力）", "2030/04/13　1,350円　見本青果店（カードA）")
                .contains("備考: 朝の買い物", "備考: なし")
                .contains("value=\"2030-04-13\"", "value=\"1350\"", "value=\"見本青果店\"")
                .containsPattern("value=\"CASH\"[^>]*checked")
                .containsPattern("備考</label><span class=\"req\">必須");
    }

    // T-E24
    @Test
    void ほかの項目に誤りがあれば_項目の誤りだけを出す() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店");

        String html =
                mockMvc.perform(
                                EntryRequest.expense(data.food())
                                        .without("paymentMethod")
                                        .to("/entries"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        assertThat(html).contains("支払方法を選んでください。").doesNotContain(WARNING);
    }

    private String assertWarned(EntryRequest request, boolean warned) throws Exception {
        long before = data.count();
        String html =
                mockMvc.perform(request.to("/entries"))
                        .andExpect(warned ? status().isOk() : status().isFound())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(html.contains(WARNING)).isEqualTo(warned);
        assertThat(data.count()).isEqualTo(warned ? before : before + 1);
        return html;
    }
}
