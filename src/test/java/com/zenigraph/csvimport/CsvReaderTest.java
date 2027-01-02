package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.csvimport.CsvResult.Detail;
import com.zenigraph.csvimport.CsvResult.Failure;
import com.zenigraph.csvimport.CsvResult.FailureReason;
import com.zenigraph.csvimport.CsvResult.Item;
import com.zenigraph.csvimport.CsvResult.ItemError;
import com.zenigraph.csvimport.CsvResult.ItemErrorReason;
import com.zenigraph.csvimport.CsvResult.UnreadableRow;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 文字コード、引用符、行の扱い。 */
class CsvReaderTest {

    // T-I11
    @ParameterizedTest
    @CsvSource({
        "UTF-8, UTF-8, ''",
        "UTF-8, UTF-8, \uFEFF",
        "Shift_JIS, windows-31j, ''",
    })
    void 設定した文字コードで読み取り_先頭のBOMを除く(String setting, String fileCharset, String byteOrderMark) {
        String csv = byteOrderMark + "2030/4/1,㈱見本髙田,1000";

        CsvResult result =
                CsvSetting.detailsOnly()
                        .charset(setting)
                        .read(csv.getBytes(Charset.forName(fileCharset)));

        assertThat(shopNames(result)).containsExactly("㈱見本髙田");
    }

    // T-I12
    @ParameterizedTest
    @CsvSource({
        "UTF-8, windows-31j, 見本スーパー",
        "Shift_JIS, UTF-8, 見本スーパーー",
        "UTF-8, UTF-16LE, sample",
        "UTF-8, UTF-16BE, 見本",
        "Shift_JIS, UTF-16LE, sample",
        "Shift_JIS, UTF-16BE, 見本",
    })
    void 文字コードが違って読めない文字があれば_中止する(String setting, String fileCharset, String shopName) {
        byte[] csv = ("2030/4/1," + shopName + ",1000").getBytes(Charset.forName(fileCharset));

        CsvResult result = CsvSetting.detailsOnly().charset(setting).read(csv);

        assertFailed(result, FailureReason.UNDECODABLE, null);
    }

    // T-I13。詳細設計の2章の引用符の表の順。\n は改行を表す
    @ParameterizedTest
    @CsvSource(
            quoteCharacter = '`',
            delimiter = '|',
            value = {
                "\"a,1\"       | a,1",
                "\"x\\ny\"     | x\\ny",
                "\"q\"\"q\"    | q\"q",
                "ab\"c         | ab\"c",
                "`\"abc\" 　`  | abc",
            })
    void 引用符を読み取る(String cell, String shopName) {
        String line = "2030/4/1," + cell.replace("\\n", "\n") + ",1000";

        CsvResult result = CsvSetting.detailsOnly().read(line, "2030/4/2,次の行,2000");

        assertThat(shopNames(result)).containsExactly(shopName.replace("\\n", "\n"), "次の行");
    }

    // T-I13。空行と、引用符の中の改行を含めて、行番号を数える
    @ParameterizedTest
    @ValueSource(strings = {"\"abc\"x", "\"abc"})
    void 引用符の対応が正しくなければ_行番号を示して中止する(String cell) {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .read(
                                "2030/4/1,\"見本\n書店\",1000",
                                "",
                                "2030/4/2," + cell + ",1000",
                                "2030/4/3,見本書店,1000");

        assertFailed(result, FailureReason.BROKEN_QUOTE, 3);
    }

    // T-I14
    @ParameterizedTest
    @ValueSource(strings = {"\r\n", "\n", "\r"})
    void 改行の種類が違っても_同じ結果になる(String lineBreak) {
        String csv = String.join(lineBreak, "2030/4/1,見本書店,1000", "", "2030/4/2,見本青果店,2000", "");

        CsvResult result = CsvSetting.detailsOnly().read(csv.getBytes(StandardCharsets.UTF_8));

        assertThat(shopNames(result)).containsExactly("見本書店", "見本青果店");
    }

    // T-I15。取り込み元の設定の4章の例。読み飛ばす行を明細として扱えば、日付を読み取れず誤りになる
    @Test
    void 読み飛ばす行_見出し_明細_合計を見分ける() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .skip(1, 1)
                        .withHeaderRow()
                        .withTotalRow()
                        .read(
                                "先頭の説明",
                                "利用日,店名,金額",
                                "2030/4/3,3行目,100",
                                "2030/4/4,4行目,100",
                                "2030/4/5,5行目,100",
                                "2030/4/6,6行目,100",
                                "2030/4/7,7行目,100",
                                "2030/4/8,8行目,100",
                                "2030/4/9,9行目,100",
                                "合計,,700",
                                "末尾の説明");

        assertThat(shopNames(result))
                .containsExactly("3行目", "4行目", "5行目", "6行目", "7行目", "8行目", "9行目");
        assertThat(result.csvTotal()).isEqualTo(700);
    }

    // T-I16
    @Test
    void 途中と末尾の空行を読み飛ばし_末尾の空行を合計とみなさない() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withTotalRow()
                        .read(
                                "2030/4/1,見本書店,1000",
                                "",
                                ",,,",
                                " 　\u00A0,　",
                                "2030/4/2,見本青果店,2000",
                                "合計,,3000",
                                "",
                                ",,,",
                                "　",
                                "");

        assertThat(shopNames(result)).containsExactly("見本書店", "見本青果店");
        assertThat(result.csvTotal()).isEqualTo(3000);
    }

    // T-I16
    @Test
    void 誤りの行番号は_空行を含めて先頭から数える() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withHeaderRow()
                        .read("利用日,店名,金額", "", ",,", "2030/4/1,\"見本\n書店\",1000", "4月1日,見本書店,1000");

        assertThat(result.unreadableRows())
                .containsExactly(unreadable(5, Item.USED_ON, ItemErrorReason.DATE_UNREADABLE));
    }

    // T-I17。CSVは4行。見出しと合計で2行を使う
    @ParameterizedTest
    @CsvSource({
        "1, 0, ",
        "1, 1, NO_DETAILS",
        "2, 1, TOO_FEW_ROWS",
        "0, 3, TOO_FEW_ROWS",
        "2147483647, 2147483647, TOO_FEW_ROWS",
    })
    void 読み飛ばす行数が多すぎて明細がなければ_中止する(int headRows, int tailRows, FailureReason reason) {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .skip(headRows, tailRows)
                        .withHeaderRow()
                        .withTotalRow()
                        .read("説明", "利用日,店名,金額", "2030/4/1,見本書店,1000", "合計,,1000");

        if (reason == null) {
            assertThat(shopNames(result)).containsExactly("見本書店");
        } else {
            assertFailed(result, reason, null);
        }
    }

    // T-I17
    @ParameterizedTest
    @ValueSource(strings = {"", "\n\n,,\n"})
    void 中身のないCSVは_明細がないとして中止する(String csv) {
        assertFailed(CsvSetting.detailsOnly().read(csv), FailureReason.NO_DETAILS, null);
    }

    // T-I21
    @Test
    void 設定した列がない行は_項目ごとに誤りとする() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withTotalRow()
                        .read("2030/4/1", "2030/4/2,見本書店", "4月3日", "合計");

        assertThat(result.unreadableRows())
                .containsExactly(
                        new UnreadableRow(
                                1,
                                List.of(
                                        new ItemError(
                                                Item.SHOP_NAME, ItemErrorReason.COLUMN_MISSING),
                                        new ItemError(
                                                Item.AMOUNT, ItemErrorReason.COLUMN_MISSING))),
                        unreadable(2, Item.AMOUNT, ItemErrorReason.COLUMN_MISSING),
                        new UnreadableRow(
                                3,
                                List.of(
                                        new ItemError(
                                                Item.USED_ON, ItemErrorReason.DATE_UNREADABLE),
                                        new ItemError(
                                                Item.SHOP_NAME, ItemErrorReason.COLUMN_MISSING),
                                        new ItemError(
                                                Item.AMOUNT, ItemErrorReason.COLUMN_MISSING))),
                        unreadable(4, Item.AMOUNT, ItemErrorReason.COLUMN_MISSING));
    }

    // T-I25。3行目は、引用符で囲まれていない「1,000」。ほかの項目にも誤りがある
    @Test
    void 見出しより列が多い行は_その理由だけを誤りとする() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withHeaderRow()
                        .withTotalRow()
                        .keywords("チャージ")
                        .read(
                                "利用日,店名,金額",
                                "2030/4/1,見本書店,1000",
                                "4月2日,見本書店,約1,000",
                                "2030/4/3,チャージ,5,000",
                                "合計,,7,000");

        assertThat(result.unreadableRows())
                .containsExactly(tooManyColumns(3), tooManyColumns(4), tooManyColumns(5));
    }

    // T-I25
    @Test
    void はみ出した列が空なら_誤りにしない() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withHeaderRow()
                        .withTotalRow()
                        .read("利用日,店名,金額", "2030/4/1,見本書店,1000,, 　", "合計,,1000,");

        assertThat(shopNames(result)).containsExactly("見本書店");
    }

    // T-I25。見出しの途中の空の列は数え、末尾の空の列は数えない
    @Test
    void 見出しの末尾の空の列を_列の数に含めない() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withHeaderRow()
                        .read(
                                "利用日,店名,金額,,備考, 　,",
                                "2030/4/1,見本書店,1000,途中,備考",
                                "2030/4/2,見本書店,1000,,,末尾");

        assertThat(result.unreadableRows()).containsExactly(tooManyColumns(3));
    }

    // T-I25
    @Test
    void 見出しがなければ_列の数を調べない() {
        CsvResult result =
                CsvSetting.detailsOnly().skip(1, 0).read("利用日,店名,金額", "2030/4/1,見本書店,1000,余分");

        assertThat(shopNames(result)).containsExactly("見本書店");
    }

    // T-I25
    @Test
    void 合計の行がなければ_除外する行の列の数を調べない() {
        CsvResult result =
                CsvSetting.detailsOnly()
                        .withHeaderRow()
                        .keywords("チャージ")
                        .read("利用日,店名,金額", "2030/4/1,見本書店,1000", "2030/4/2,チャージ,5,000");

        assertThat(shopNames(result)).containsExactly("見本書店");
        assertThat(result.excludedCount()).isEqualTo(1);
    }

    // T-I22。表示する行数の上限は、画面のテスト（ImportNewTest）で確かめる
    @Test
    void 読み取れない行が1行でもあれば_すべての誤りを返し_明細は返さない() {
        String[] lines =
                IntStream.rangeClosed(1, 30)
                        .mapToObj(row -> row == 10 ? "2030/4/1,見本書店,1000" : "不明,見本書店,不明")
                        .toArray(String[]::new);

        CsvResult result = CsvSetting.detailsOnly().read(lines);

        assertThat(result.isReadable()).isFalse();
        assertThat(result.details()).isEmpty();
        assertThat(result.unreadableRows()).hasSize(29);
        assertThat(result.unreadableRows()).allMatch(row -> row.errors().size() == 2);
    }

    private static List<String> shopNames(CsvResult result) {
        assertThat(result.isReadable()).isTrue();
        return result.details().stream().map(Detail::shopName).toList();
    }

    private static void assertFailed(CsvResult result, FailureReason reason, Integer rowNumber) {
        assertThat(result.isReadable()).isFalse();
        assertThat(result.failure()).isEqualTo(new Failure(reason, rowNumber));
        assertThat(result.details()).isEmpty();
    }

    private static UnreadableRow tooManyColumns(int rowNumber) {
        return unreadable(rowNumber, Item.COLUMN, ItemErrorReason.TOO_MANY_COLUMNS);
    }

    private static UnreadableRow unreadable(int rowNumber, Item item, ItemErrorReason reason) {
        return new UnreadableRow(rowNumber, List.of(new ItemError(item, reason)));
    }
}
