package com.zenigraph.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.zenigraph.support.WebTest;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.json.JsonCompareMode;

/** ホームの3つの集計のJSON。取り込みと取り消しの後の集計は、CSVを使うため ImportHistoryTest で確かめる。 */
class SummaryControllerTest extends WebTest {

    /** 明細の一覧の1行から、区分と金額を取り出す */
    private static final Pattern LISTED_ENTRY =
            Pattern.compile(
                    "<td><span class=\"tag[^>]*>(収入|支出)</span>.*?<td class=\"num amt\">([-0-9,]+)円</td>",
                    Pattern.DOTALL);

    private static final List<String> BASES = List.of("PAID", "USED");

    // T-H11
    @Test
    void 支払いベースでは_支払日の月に数える() throws Exception {
        createExampleEntries();

        assertJson(
                balanceUrl("2030-04", "PAID"),
                """
                {"month": "2030-04", "basis": "PAID",
                    "income": 250000, "expense": 1500, "difference": 248500}
                """);
        assertJson(
                categoriesUrl("2030-04", "PAID"),
                """
                {"month": "2030-04", "basis": "PAID", "categories": [
                    {"categoryId": %d, "name": "食費", "total": 1000},
                    {"categoryId": %d, "name": "日用品", "total": 500}]}
                """
                        .formatted(data.food(), dailyGoods()));
        assertThat(trendMonths("2030-04", "PAID", null)).last().isEqualTo("2030-04 250000 1500");
    }

    // T-H11
    @Test
    void 利用ベースでは_利用日の月に数える() throws Exception {
        createExampleEntries();

        assertJson(
                balanceUrl("2030-04", "USED"),
                """
                {"month": "2030-04", "basis": "USED",
                    "income": 250000, "expense": -500, "difference": 250500}
                """);
        assertJson(
                categoriesUrl("2030-04", "USED"),
                """
                {"month": "2030-04", "basis": "USED", "categories": [
                    {"categoryId": %d, "name": "食費", "total": 4000},
                    {"categoryId": %d, "name": "日用品", "total": -4500}]}
                """
                        .formatted(data.food(), dailyGoods()));
        assertThat(trendMonths("2030-04", "USED", null)).last().isEqualTo("2030-04 250000 -500");
    }

    // T-H12
    @Test
    void 明細がない月は_収支と推移を0にし_カテゴリ別を空の配列にする() throws Exception {
        assertJson(
                balanceUrl("2030-04", "PAID"),
                """
                {"month": "2030-04", "basis": "PAID", "income": 0, "expense": 0, "difference": 0}
                """);
        assertJson(
                categoriesUrl("2030-04", "USED"),
                """
                {"month": "2030-04", "basis": "USED", "categories": []}
                """);
        assertThat(trendMonths("2030-04", "PAID", null))
                .hasSize(12)
                .allMatch(month -> month.endsWith(" 0 0"));
    }

    // T-H13
    @ParameterizedTest
    @ValueSource(strings = {"PAID", "USED"})
    void 月の初日から末日までを数える(String basis) throws Exception {
        data.manual("2030-11-30", 1, "前月の末日");
        data.manual("2030-12-01", 20, "初日");
        data.manual("2030-12-31", 300, "末日");
        data.manual("2031-01-01", 4000, "翌月の初日");

        assertThat(number(balanceUrl("2030-12", basis), "$.expense")).isEqualTo(320);
        assertThat(number(categoriesUrl("2030-12", basis), "$.categories[0].total")).isEqualTo(320);
        assertThat(trendMonths("2030-12", basis, null))
                .endsWith("2030-10 0 0", "2030-11 0 1", "2030-12 0 320");
    }

    // T-H13。12か月の期間の初めと終わり
    @Test
    void 推移は_11か月前の初日から_最後の月の末日までを数える() throws Exception {
        data.manual("2029-04-30", 1, "期間の前日");
        data.manual("2029-05-01", 20, "期間の初日");
        data.manual("2030-04-30", 300, "期間の末日");
        data.manual("2030-05-01", 4000, "期間の翌日");

        assertThat(trendMonths("2030-04", "PAID", null))
                .hasSize(12)
                .startsWith("2029-05 0 20")
                .endsWith("2030-04 0 300");
    }

    // T-H14
    @Test
    void カテゴリ別は_合計の大きい順_同じならカテゴリの表示順に_0以下も返す() throws Exception {
        // 表示順は、食費、日用品、住居費、交通費の順
        expense("交通費", 500);
        expense("住居費", 2000);
        expense("日用品", 500);
        imported("食費", 300);
        imported("食費", -300);
        imported("医療", -1200);

        List<String> names = read(categoriesUrl("2030-04", "PAID"), "$.categories[*].name");
        List<Number> totals = read(categoriesUrl("2030-04", "PAID"), "$.categories[*].total");

        assertThat(names).containsExactly("住居費", "日用品", "交通費", "食費", "医療");
        assertThat(totals).extracting(Number::intValue).containsExactly(2000, 500, 500, 0, -1200);
    }

    // T-H15
    @Test
    void 推移は_年をまたいで古い順に12か月を返し_明細がない月を0にする() throws Exception {
        data.manual("2029-12-31", 700, "見本青果店");
        data.income("2030-02-01", 250000, "架空株式会社");

        assertThat(trendMonths("2030-03", "PAID", null))
                .containsExactly(
                        "2029-04 0 0",
                        "2029-05 0 0",
                        "2029-06 0 0",
                        "2029-07 0 0",
                        "2029-08 0 0",
                        "2029-09 0 0",
                        "2029-10 0 0",
                        "2029-11 0 0",
                        "2029-12 0 700",
                        "2030-01 0 0",
                        "2030-02 250000 0",
                        "2030-03 0 0");
    }

    // T-H16
    @Test
    void 扱える最初の月の推移では_それより前の月を0で返す() throws Exception {
        data.manual("2000-01-01", 800, "見本青果店");

        assertThat(trendMonths("2000-01", "PAID", null))
                .hasSize(12)
                .startsWith("1999-02 0 0")
                .endsWith("1999-12 0 0", "2000-01 0 800");
    }

    @Test
    void 扱える最後の月も集計できる() throws Exception {
        data.manual("2099-12-31", 800, "見本青果店");

        assertThat(number(balanceUrl("2099-12", "PAID"), "$.expense")).isEqualTo(800);
        assertThat(trendMonths("2099-12", "PAID", null)).last().isEqualTo("2099-12 0 800");
    }

    // T-H17
    @Test
    void カテゴリで絞り込むと_その支出だけを数え_カテゴリを返し_収入は返さない() throws Exception {
        createExampleEntries();

        String json = html(get(trendUrl("2030-05", "PAID", data.food())));

        assertThat(json)
                .startsWith(
                        "{\"basis\":\"PAID\",\"category\":{\"categoryId\":%d,\"name\":\"食費\"},\"months\":["
                                .formatted(data.food()))
                .endsWith(
                        "{\"month\":\"2030-04\",\"expense\":1000},{\"month\":\"2030-05\",\"expense\":3000}]}")
                .doesNotContain("income");
        assertThat(html(get(trendUrl("2030-05", "PAID", null)))).doesNotContain("category");
    }

    // T-H18
    @Test
    void 絞り込んだカテゴリの明細がなくても_12か月の0と_カテゴリを返す() throws Exception {
        expense("食費", 1000);

        assertThat(trendMonths("2030-04", "PAID", dailyGoods()))
                .hasSize(12)
                .allMatch(month -> month.endsWith(" null 0"));
        assertThat((String) read(trendUrl("2030-04", "PAID", dailyGoods()), "$.category.name"))
                .isEqualTo("日用品");
    }

    // T-H19
    @Test
    void 合計が整数の上限を超えても_正しく数える() throws Exception {
        data.manual("2030-04-01", Integer.MAX_VALUE, "見本商店");
        data.manual("2030-04-02", Integer.MAX_VALUE, "見本商店");
        data.income("2030-04-25", 1, "架空株式会社");
        long expense = 4_294_967_294L;

        assertThat(number(balanceUrl("2030-04", "PAID"), "$.expense")).isEqualTo(expense);
        assertThat(number(balanceUrl("2030-04", "PAID"), "$.difference")).isEqualTo(1 - expense);
        assertThat(number(categoriesUrl("2030-04", "PAID"), "$.categories[0].total"))
                .isEqualTo(expense);
        assertThat(trendMonths("2030-04", "PAID", null)).last().isEqualTo("2030-04 1 " + expense);
    }

    // T-H20
    @Test
    void 三つの集計と_明細の一覧の合計が一致する() throws Exception {
        createExampleEntries();
        expense("交通費", 640);
        data.imported("2030-04-12", "2030-05-05", 1800, "見本書店", data.categoryId("EXPENSE", "娯楽"));

        for (String basis : BASES) {
            for (String month : List.of("2030-04", "2030-05")) {
                long income = number(balanceUrl(month, basis), "$.income");
                long expense = number(balanceUrl(month, basis), "$.expense");

                assertThat(categorySum(month, basis)).isEqualTo(expense);
                assertThat(trendMonths(month, basis, null))
                        .last()
                        .isEqualTo("%s %d %d".formatted(month, income, expense));
                assertThat(listedTotal(month, basis, "収入")).isEqualTo(income);
                assertThat(listedTotal(month, basis, "支出")).isEqualTo(expense);
            }
            assertThat(sumOfFilteredTrends("2030-05", basis))
                    .isEqualTo(expenses("2030-05", basis, null));
        }
    }

    // T-H21。取り込みと取り消しは ImportHistoryTest で確かめる
    @Test
    void 編集と削除が_集計に反映される() throws Exception {
        long id = data.manual("2030-04-13", 1350, "見本青果店");

        mockMvc.perform(
                        post("/entries/" + id)
                                .param("entryType", "EXPENSE")
                                .param("usedOn", "2030-05-01")
                                .param("amount", "2000")
                                .param("shopName", "見本青果店")
                                .param("paymentMethod", "CASH")
                                .param("categoryId", String.valueOf(dailyGoods())))
                .andExpect(status().isFound());

        for (String basis : BASES) {
            assertThat(trendMonths("2030-05", basis, null))
                    .endsWith("2030-04 0 0", "2030-05 0 2000");
            assertThat((List<String>) read(categoriesUrl("2030-05", basis), "$.categories[*].name"))
                    .containsExactly("日用品");
        }

        mockMvc.perform(post("/entries/" + id + "/delete")).andExpect(status().isFound());

        for (String basis : BASES) {
            assertThat(number(balanceUrl("2030-05", basis), "$.expense")).isZero();
            assertThat(categorySum("2030-05", basis)).isZero();
            assertThat(trendMonths("2030-05", basis, null)).last().isEqualTo("2030-05 0 0");
        }
    }

    // T-H22
    @ParameterizedTest
    @CsvSource({
        "basis=PAID",
        "month=2030-04",
        "month=&basis=PAID",
        "month=2030-04&basis=",
        "month=2030-13&basis=PAID",
        "month=1999-12&basis=PAID",
        "month=2100-01&basis=PAID",
        "month=2030-04&basis=x",
    })
    void 年月か基準がないか正しくなければ400にする(String query) throws Exception {
        for (String path : List.of("balance", "categories", "trend")) {
            mockMvc.perform(get("/api/summary/" + path + "?" + query))
                    .andExpect(status().isBadRequest());
        }
    }

    // T-H23
    @Test
    void 絞り込むカテゴリが_数字でなければ400_存在しないか収入なら404にする() throws Exception {
        String url = trendUrl("2030-04", "PAID", null) + "&categoryId=";

        mockMvc.perform(get(url + "x")).andExpect(status().isBadRequest());
        mockMvc.perform(get(url + "999999")).andExpect(status().isNotFound());
        mockMvc.perform(get(url + data.salary())).andExpect(status().isNotFound());
    }

    /** 詳細設計の3章「計算の例」の明細を用意する。 */
    private void createExampleEntries() {
        data.income("2030-04-25", 250000, "架空株式会社");
        data.manual("2030-04-01", 1000, "見本青果店");
        data.manual("2030-04-30", 500, "見本雑貨店", dailyGoods(), null);
        data.imported("2030-04-10", "2030-05-05", 3000, "見本スーパー", data.food());
        data.imported("2030-04-10", "2030-05-05", -5000, "見本雑貨店", dailyGoods());
        data.markDeleted(data.manual("2030-04-02", 9999, "見本青果店"));
    }

    private long dailyGoods() {
        return data.categoryId("EXPENSE", "日用品");
    }

    /** 2030年4月の手入力の支出を用意する。 */
    private void expense(String category, int amount) {
        data.manual("2030-04-13", amount, "見本商店", data.categoryId("EXPENSE", category), null);
    }

    /** 利用日も支払日も2030年4月の、CSVの支出を用意する。返品など、0以下の金額に使う。 */
    private void imported(String category, int amount) {
        data.imported(
                "2030-04-02", "2030-04-20", amount, "見本商店", data.categoryId("EXPENSE", category));
    }

    private static String balanceUrl(String month, String basis) {
        return "/api/summary/balance?month=" + month + "&basis=" + basis;
    }

    private static String categoriesUrl(String month, String basis) {
        return "/api/summary/categories?month=" + month + "&basis=" + basis;
    }

    /** {@code categoryId} が null なら、絞り込まない。 */
    private static String trendUrl(String month, String basis, Long categoryId) {
        String url = "/api/summary/trend?month=" + month + "&basis=" + basis;
        return categoryId == null ? url : url + "&categoryId=" + categoryId;
    }

    private void assertJson(String url, String expected) throws Exception {
        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().json(expected, JsonCompareMode.STRICT));
    }

    private <T> T read(String url, String path) throws Exception {
        return JsonPath.read(html(get(url)), path);
    }

    private long number(String url, String path) throws Exception {
        Number value = read(url, path);
        return value.longValue();
    }

    /** 推移を、古い順に「年月 収入 支出」で返す。収入が返らなければ「null」とする。 */
    private List<String> trendMonths(String month, String basis, Long categoryId) throws Exception {
        List<Map<String, Object>> months = read(trendUrl(month, basis, categoryId), "$.months");
        return months.stream()
                .map(values ->
                        "%s %s %s"
                                .formatted(
                                        values.get("month"),
                                        values.get("income"),
                                        values.get("expense")))
                .toList();
    }

    private long categorySum(String month, String basis) throws Exception {
        List<Number> totals = read(categoriesUrl(month, basis), "$.categories[*].total");
        return totals.stream().mapToLong(Number::longValue).sum();
    }

    /** 推移の12か月の支出を、古い順に返す。 */
    private List<Long> expenses(String month, String basis, Long categoryId) throws Exception {
        List<Number> expenses = read(trendUrl(month, basis, categoryId), "$.months[*].expense");
        return expenses.stream().map(Number::longValue).toList();
    }

    /** 支出のカテゴリを1つずつ絞り込んだ推移を、月ごとに足した12か月の支出を返す。 */
    private List<Long> sumOfFilteredTrends(String month, String basis) throws Exception {
        long[] sums = new long[12];
        List<Long> categoryIds =
                data.jdbc()
                        .sql("SELECT id FROM categories WHERE entry_type = 'EXPENSE'")
                        .query(Long.class)
                        .list();
        for (long categoryId : categoryIds) {
            List<Long> expenses = expenses(month, basis, categoryId);
            for (int i = 0; i < sums.length; i++) {
                sums[i] += expenses.get(i);
            }
        }
        return Arrays.stream(sums).boxed().toList();
    }

    /** 明細の一覧に表示された、収入か支出の金額の合計を返す。 */
    private long listedTotal(String month, String basis, String entryType) throws Exception {
        String html = html(get("/entries?month=" + month + "&basis=" + basis));
        List<MatchResult> entries = LISTED_ENTRY.matcher(html).results().toList();
        return entries.stream()
                .filter(entry -> entry.group(1).equals(entryType))
                .mapToLong(entry -> Long.parseLong(entry.group(2).replace(",", "")))
                .sum();
    }
}
