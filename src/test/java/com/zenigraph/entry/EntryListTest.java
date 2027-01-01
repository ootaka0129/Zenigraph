package com.zenigraph.entry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zenigraph.support.WebTest;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EntryListTest extends WebTest {

    private static final Pattern SHOP = Pattern.compile("<td class=\"shop\">(.*?)</td>");

    // T-E01
    @Test
    void 支払いベースと利用ベースで違う月に出る() throws Exception {
        long importId = data.importOf("カードA", "2030-05");
        data.imported(importId, "2030-04-12", "2030-05-20", 4980, "架空モバイル", data.food());

        assertThat(shops("?month=2030-05&basis=PAID")).containsExactly("架空モバイル");
        assertThat(shops("?month=2030-04&basis=PAID")).isEmpty();
        assertThat(shops("?month=2030-04&basis=USED")).containsExactly("架空モバイル");
        assertThat(shops("?month=2030-05&basis=USED")).isEmpty();
    }

    // T-E02、T-C34（時計は日本時間の2030-04-01 0:30。UTCでは3月）
    @Test
    void 何も指定しなければ_日本時間の今月を支払いベースで_すべてのカテゴリを出す() throws Exception {
        long importId = data.importOf("カードA", "2030-04");
        data.imported(importId, "2030-03-12", "2030-04-20", 4980, "架空モバイル", data.uncategorized());
        data.manual("2030-04-13", 1350, "見本青果店");
        data.income("2030-04-25", 250000, "架空株式会社");
        data.manual("2030-03-31", 500, "先月の店");

        assertThat(shops("")).containsExactly("架空株式会社", "見本青果店", "架空モバイル");
        assertThat(html("")).contains("value=\"2030-04\"", "value=\"PAID\" checked", "3件");
    }

    // T-C12
    @Test
    void 空文字は指定なしとして扱う() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店");

        assertThat(shops("?month=&basis=&categoryId=")).containsExactly("見本青果店");
    }

    // T-E03
    @Test
    void カテゴリで絞り込む() throws Exception {
        data.manual("2030-04-13", 1350, "見本青果店", data.food(), null);
        data.manual("2030-04-14", 1800, "サンプル書店", data.categoryId("EXPENSE", "娯楽"), null);

        assertThat(shops("?categoryId=" + data.food())).containsExactly("見本青果店");
        assertThat(html("?categoryId=" + data.food())).contains("selected=\"selected\">食費<");
        mockMvc.perform(get("/entries?categoryId=999999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/entries?categoryId=abc")).andExpect(status().isBadRequest());
    }

    // T-E04
    @Test
    void 利用日の新しい順_同じ日は後から登録した順に並べる() throws Exception {
        data.manual("2030-04-13", 100, "1番目に登録");
        data.manual("2030-04-20", 100, "2番目に登録");
        data.manual("2030-04-13", 100, "3番目に登録");

        assertThat(shops("")).containsExactly("2番目に登録", "3番目に登録", "1番目に登録");
    }

    // T-E05
    @Test
    void 削除した明細と_取り消した取り込みの明細は出ない() throws Exception {
        data.markDeleted(data.manual("2030-04-13", 1350, "見本青果店"));
        long importId = data.importOf("カードA", "2030-04");
        long imported =
                data.imported(importId, "2030-04-12", "2030-04-20", 4980, "架空モバイル", data.food());
        data.jdbc().sql("UPDATE imports SET canceled_at = now()").update();
        data.markDeleted(imported);

        assertThat(shops("?basis=PAID")).isEmpty();
        assertThat(shops("?basis=USED")).isEmpty();
    }

    // T-E06
    @Test
    void 入力元を表示し_手入力の明細だけに削除のボタンを出す() throws Exception {
        long manual = data.manual("2030-04-13", 1350, "見本青果店");
        long importId = data.importOf("カードA", "2030-04");
        long imported =
                data.imported(importId, "2030-04-12", "2030-04-20", -1200, "見本雑貨店", data.food());

        String html = html("");

        assertThat(html)
                .contains(">手入力</td>", ">カードA</td>")
                .contains("/entries/" + manual + "/delete", "/entries/" + manual + "/edit")
                .contains("/entries/" + imported + "/edit")
                .doesNotContain("/entries/" + imported + "/delete")
                .contains(">2030/04/13</td>", ">1,350円</td>", ">-1,200円</td>");
    }

    // T-E07、T-C12
    @Test
    void 扱える範囲の端では_前後の月へのボタンを押せない() throws Exception {
        assertThat(html("?month=2000-01"))
                .contains("disabled aria-label=\"前の月\"", "month=2000-02&amp;")
                .doesNotContain("disabled aria-label=\"次の月\"", "1999-12");
        assertThat(html("?month=2099-12"))
                .contains("disabled aria-label=\"次の月\"", "month=2099-11&amp;")
                .doesNotContain("disabled aria-label=\"前の月\"", "2100-01");
    }

    // T-E08
    @Test
    void 明細がない月は_ないことを表示する() throws Exception {
        assertThat(html("")).contains("この条件の明細はありません。").doesNotContain("<table");
    }

    // T-E09
    @Test
    void 店名と備考をHTMLとして扱わない() throws Exception {
        data.manual(
                "2030-04-13", 1350, "<b>店</b>\"'", data.food(), "<script>alert(1)</script>${7*7}");

        assertThat(html(""))
                .contains("&lt;b&gt;店&lt;/b&gt;", "&lt;script&gt;alert(1)&lt;/script&gt;${7*7}")
                .doesNotContain("<b>店", "<script>alert");
    }

    // T-C11
    @ParameterizedTest
    @ValueSource(strings = {"x", "2030-13", "2030-4", "1999-12", "2100-01"})
    void 年月の形式が違うか_範囲の外なら400にする(String month) throws Exception {
        mockMvc.perform(get("/entries").param("month", month)).andExpect(status().isBadRequest());
    }

    @Test
    void 基準が正しくなければ400にする() throws Exception {
        mockMvc.perform(get("/entries?basis=x")).andExpect(status().isBadRequest());
    }

    // T-C35
    @ParameterizedTest
    @ValueSource(strings = {"PAID", "USED"})
    void 月の初日から末日までを出す(String basis) throws Exception {
        data.manual("2030-11-30", 100, "前月の末日");
        data.manual("2030-12-01", 100, "初日");
        data.manual("2030-12-31", 100, "末日");
        data.manual("2031-01-01", 100, "翌月の初日");

        assertThat(shops("?month=2030-12&basis=" + basis)).containsExactly("末日", "初日");
    }

    private String html(String query) throws Exception {
        return mockMvc.perform(get("/entries" + query))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private List<String> shops(String query) throws Exception {
        return SHOP.matcher(html(query)).results().map(result -> result.group(1)).toList();
    }
}
