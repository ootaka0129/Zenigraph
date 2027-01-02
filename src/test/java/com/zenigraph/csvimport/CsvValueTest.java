package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.zenigraph.csvimport.CsvResult.Detail;
import com.zenigraph.csvimport.CsvResult.Item;
import com.zenigraph.csvimport.CsvResult.ItemError;
import com.zenigraph.csvimport.CsvResult.ItemErrorReason;
import com.zenigraph.csvimport.CsvResult.UnreadableRow;
import com.zenigraph.source.ExpenseSign;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 日付、金額、店名の読み取り。 */
class CsvValueTest {

    // T-I18。詳細設計の2章の日付の表の順
    @ParameterizedTest
    @CsvSource({
        "2030/4/1, 2030-04-01",
        "2030/04/01, 2030-04-01",
        "2030-4-1, 2030-04-01",
        "20300401, 2030-04-01",
        "2030年4月1日, 2030-04-01",
        "' 　２０３０／４／１　', 2030-04-01",
        "２０３０－０４－０１, 2030-04-01",
        "2000/1/1, 2000-01-01",
        "2099/12/31, 2099-12-31",
        "2032/2/29, 2032-02-29",
        "2030/2/30, DATE_NOT_EXISTING",
        "2030/13/1, DATE_NOT_EXISTING",
        "1999/12/31, DATE_OUT_OF_RANGE",
        "2100/1/1, DATE_OUT_OF_RANGE",
        "30/4/1, DATE_UNREADABLE",
        "4月1日, DATE_UNREADABLE",
        "2030/4/1 10:20, DATE_UNREADABLE",
        "2030/4-1, DATE_UNREADABLE",
        "'', DATE_UNREADABLE",
    })
    void 日付を読み取る(String cell, String expected) {
        CsvResult result = CsvSetting.detailsOnly().read(cell + ",見本書店,1000");

        if (expected.startsWith("DATE_")) {
            assertOnlyError(result, Item.USED_ON, expected);
        } else {
            assertThat(onlyDetail(result).usedOn()).isEqualTo(LocalDate.parse(expected));
        }
    }

    // T-I19。詳細設計の2章の金額の表の順。プラスで書く設定と、マイナスで書く設定の結果を並べる
    @ParameterizedTest
    @CsvSource({
        "'1,000', 1000, -1000",
        "'¥1,000', 1000, -1000",
        "'\\1,000', 1000, -1000",
        "'1,000円', 1000, -1000",
        "'１，０００', 1000, -1000",
        "'￥１，０００', 1000, -1000",
        "'　1,234,567 ', 1234567, -1234567",
        "+500, 500, -500",
        "-500, -500, 500",
        "－500, -500, 500",
        "\u2212500, -500, 500",
        "0, 0, 0",
        "¥-500, -500, 500",
        "-¥500, -500, 500",
        "- 500, -500, 500",
        "'- ¥　1,500 円', -1500, 1500",
        "1000.5, AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'(1,000)', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'▲1,000', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "約1000, AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "-, AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'500-', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'--500', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'-¥-500', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1,000 500', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1 000', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1円50', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1,5', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1,0000', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1000,000', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "',500', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'1,000\n2,000', AMOUNT_UNREADABLE, AMOUNT_UNREADABLE",
        "'', AMOUNT_MISSING, AMOUNT_MISSING",
        "'　', AMOUNT_MISSING, AMOUNT_MISSING",
        "円, AMOUNT_MISSING, AMOUNT_MISSING",
        "¥, AMOUNT_MISSING, AMOUNT_MISSING",
        "'\\ 円', AMOUNT_MISSING, AMOUNT_MISSING",
        "'3,000,000,000', AMOUNT_TOO_LARGE, AMOUNT_TOO_LARGE",
        "12345678901234567890, AMOUNT_TOO_LARGE, AMOUNT_TOO_LARGE",
        "2147483647, 2147483647, -2147483647",
        "2147483648, AMOUNT_TOO_LARGE, -2147483648",
        "-2147483648, -2147483648, AMOUNT_TOO_LARGE",
    })
    void 金額を読み取る(String cell, String expectedForPlus, String expectedForMinus) {
        assertAmount(ExpenseSign.PLUS, cell, expectedForPlus);
        assertAmount(ExpenseSign.MINUS, cell, expectedForMinus);
    }

    // 1つの値だけで、取り込めるCSVの大きさの上限（1MB）に近い場合
    @ParameterizedTest
    @CsvSource({
        "'', 1, '', AMOUNT_TOO_LARGE",
        "'', 1, x, AMOUNT_UNREADABLE",
        "1, ',000', '', AMOUNT_TOO_LARGE",
        "1, ',000', ',', AMOUNT_UNREADABLE",
        "1, ' ', 1, AMOUNT_UNREADABLE",
        "-, ' ', ¥, AMOUNT_UNREADABLE",
        "'', ¥, '', AMOUNT_MISSING",
        "'', -, '', AMOUNT_UNREADABLE",
    })
    void とても長い金額でも_時間がかからず_例外にならない(String start, String repeated, String end, String reason) {
        String cell = start + repeated.repeat(1_000_000 / repeated.length()) + end;

        assertTimeoutPreemptively(
                Duration.ofSeconds(5), () -> assertAmount(ExpenseSign.PLUS, cell, reason));
    }

    // T-I20
    @ParameterizedTest
    @CsvSource({
        "'', ",
        "'　 ', ",
        "'\u00A0　見本 書店 ', 見本 書店",
        "12345678901234, 12345678901234",
    })
    void 店名の前後の空白を除き_空ならnullにする(String cell, String expected) {
        CsvResult result = CsvSetting.detailsOnly().read("2030/4/1," + cell + ",1000");

        assertThat(onlyDetail(result).shopName()).isEqualTo(expected);
    }

    // T-I20
    @Test
    void 店名は200文字まで受け付ける() {
        String longest = "あ".repeat(200);

        CsvResult accepted = CsvSetting.detailsOnly().read("2030/4/1,　" + longest + ",1000");
        CsvResult rejected = CsvSetting.detailsOnly().read("2030/4/1,い" + longest + ",1000");

        assertThat(onlyDetail(accepted).shopName()).isEqualTo(longest);
        assertOnlyError(rejected, Item.SHOP_NAME, "SHOP_NAME_TOO_LONG");
    }

    private static void assertAmount(ExpenseSign expenseSign, String cell, String expected) {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .expenseSign(expenseSign)
                        .read("2030/4/1,見本書店,\"" + cell + "\"");

        if (expected.startsWith("AMOUNT_")) {
            assertOnlyError(result, Item.AMOUNT, expected);
        } else {
            assertThat(onlyDetail(result).amount()).isEqualTo(Integer.parseInt(expected));
        }
    }

    // T-I26。列は「利用日,店名,金額」の順のため、金額の後ろの列が次の列になる
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "1,000             | 1    | true",
                "500,123           | 500  | true",
                "¥1,000円          | 1    | true",
                "-12, 345          | -12  | true",
                "１,０００         | 1    | true",
                "1,000,            | 1    | true",
                "1,000 円          | 1    | true",
                "000               | 0    | true",
                "012円,備考        | 12   | true",
                "0,備考            | 0    | false",
                "00001000          | 1000 | false",
                "500円,123         | 500  | false",
                "1000,123          | 1000 | false",
                "'\"1,000\",123' | 1000 | false",
                "1,00              | 1    | false",
                "1,0000            | 1    | false",
                "1,000回           | 1    | false",
                "1,備考            | 1    | false",
                "1,                | 1    | false",
                "1                 | 1    | false",
            })
    void 金額が次の列に分かれているおそれがあれば_つなげずに印を付ける(String amountAndNext, int amount, boolean isMaybeSplit) {
        String line = "2030/4/1,見本書店," + amountAndNext;

        Detail withoutHeader = onlyDetail(CsvSetting.detailsOnly().read(line));
        Detail withHeader =
                onlyDetail(CsvSetting.detailsOnly().withHeaderRow().read("利用日,店名,金額,備考,メモ", line));

        assertThat(withoutHeader.amount()).isEqualTo(amount);
        assertThat(withoutHeader.isAmountMaybeSplit()).isEqualTo(isMaybeSplit);
        assertThat(withHeader).isEqualTo(withoutHeader);
    }

    // T-I26。利用金額の次に、支払金額が並ぶ例
    @ParameterizedTest
    @CsvSource({"999, true", "-999, true", "1000, false", "-1000, false"})
    void 千円以上の明細が1件でもあれば_どの明細にも印を付けない(int otherAmount, boolean isMaybeSplit) {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .read("2030/4/1,見本書店,500,500", "2030/4/2,見本青果店," + otherAmount + ",備考");

        assertThat(result.details())
                .extracting(Detail::isAmountMaybeSplit)
                .containsExactly(isMaybeSplit, false);
    }

    @Test
    void 店名の中の改行は_種類が違っても同じ店名にする() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .read("2030/4/1,\"見本\r\n書店\",100", "2030/4/2,\"見本\n書店\",200");

        assertThat(result.details()).extracting(Detail::shopName).containsOnly("見本\n書店");
    }

    private static Detail onlyDetail(CsvResult result) {
        assertThat(result.isReadable()).isTrue();
        assertThat(result.details()).hasSize(1);
        return result.details().getFirst();
    }

    private static void assertOnlyError(CsvResult result, Item item, String reason) {
        ItemError error = new ItemError(item, ItemErrorReason.valueOf(reason));
        assertThat(result.unreadableRows()).containsExactly(new UnreadableRow(1, List.of(error)));
    }
}
