package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.csvimport.CsvResult.Detail;
import com.zenigraph.csvimport.CsvResult.FailureReason;
import com.zenigraph.csvimport.CsvResult.Item;
import com.zenigraph.csvimport.CsvResult.ItemError;
import com.zenigraph.csvimport.CsvResult.ItemErrorReason;
import com.zenigraph.csvimport.CsvResult.UnreadableRow;
import com.zenigraph.source.ExpenseSign;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 除外条件と、合計の行の読み取り。合計が一致するかの判定と表示は、確認画面のテスト（ImportConfirmTest）で確かめる。 */
class CsvTotalTest {

    // T-I31、T-I32。詳細設計の2章「検算」の例。符号を反転したCSVでも、同じ結果になる
    @ParameterizedTest
    @CsvSource({
        "PLUS, '3,000', '5,000', -500, '7,500'",
        "MINUS, '-3,000', '-5,000', 500, '-7,500'",
    })
    void 明細_除外した行_CSVの合計を分けて読み取る(
            ExpenseSign expenseSign, String shop, String charge, String refund, String total) {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .expenseSign(expenseSign)
                        .withTotalRow()
                        .keywords("使わない条件", "チャージ")
                        .read(
                                "2030/4/3,見本スーパー,\"" + shop + "\"",
                                "2030/4/4,残高チャージ,\"" + charge + "\"",
                                "2030/4/5,キャッシュバック," + refund,
                                "合計,,\"" + total + "\"");

        assertThat(result.details()).extracting(Detail::amount).containsExactly(3000, -500);
        assertThat(result.excludedCount()).isEqualTo(1);
        assertThat(result.excludedTotal()).isEqualTo(5000);
        assertThat(result.csvTotal()).isEqualTo(7500);
    }

    @Test
    void 除外条件は_大文字と小文字_全角と半角を区別する() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .keywords("Charge")
                        .read(
                                "2030/4/1,Mihon Charge 1,100",
                                "2030/4/1,Mihon charge 2,100",
                                "2030/4/1,Ｃｈａｒｇｅ 3,100",
                                "2030/4/1,,100");

        assertThat(result.details())
                .extracting(Detail::shopName)
                .containsExactly("Mihon charge 2", "Ｃｈａｒｇｅ 3", null);
        assertThat(result.excludedCount()).isEqualTo(1);
    }

    // T-I33、T-I35
    @Test
    void 合計の行がなければ_除外する行の日付と金額を読み取らない() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .keywords("チャージ")
                        .read("2030/4/1,見本書店,1000", "不明,チャージ,不明", "不明,チャージ");

        assertThat(result.isReadable()).isTrue();
        assertThat(result.excludedCount()).isEqualTo(2);
        assertThat(result.excludedTotal()).isNull();
        assertThat(result.csvTotal()).isNull();
    }

    // T-I33
    @Test
    void 合計の行があれば_除外する行の金額だけを誤りにする() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withTotalRow()
                        .keywords("チャージ")
                        .read("2030/4/1,見本書店,1000", "不明,チャージ,不明", "合計,,1000");

        assertThat(result.unreadableRows())
                .containsExactly(amountError(2, ItemErrorReason.AMOUNT_UNREADABLE));
    }

    // T-I34
    @Test
    void すべての行が除外されれば_明細がないとして中止する() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .keywords("チャージ")
                        .read("2030/4/1,チャージ,1000", "2030/4/2,見本チャージ,1000");

        assertThat(result.isReadable()).isFalse();
        assertThat(result.failure().reason()).isEqualTo(FailureReason.NO_DETAILS);
    }

    // T-I36
    @Test
    void 合計の行と除外した行は_integerの範囲を超えても読み取る() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withTotalRow()
                        .keywords("チャージ")
                        .read(
                                "2030/4/1,見本書店,1000",
                                "2030/4/2,チャージ,3000000000",
                                "合計,,123456789012345678");

        assertThat(result.excludedTotal()).isEqualTo(3_000_000_000L);
        assertThat(result.csvTotal()).isEqualTo(123_456_789_012_345_678L);
    }

    // T-I36。19桁は、long に入る値と入らない値があるため、どちらも誤りにする
    @ParameterizedTest
    @ValueSource(strings = {"1000000000000000000", "9999999999999999999", "12345678901234567890"})
    void 合計の行と除外した行の金額が18桁を超えたら_誤りにする(String digits) {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withTotalRow()
                        .keywords("チャージ")
                        .read("2030/4/1,見本書店,1000", "2030/4/2,チャージ," + digits, "合計,,-" + digits);

        assertThat(result.unreadableRows())
                .containsExactly(
                        amountError(2, ItemErrorReason.AMOUNT_TOO_LARGE),
                        amountError(3, ItemErrorReason.AMOUNT_TOO_LARGE));
    }

    private static UnreadableRow amountError(int rowNumber, ItemErrorReason reason) {
        return new UnreadableRow(rowNumber, List.of(new ItemError(Item.AMOUNT, reason)));
    }
}
