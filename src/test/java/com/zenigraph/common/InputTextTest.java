package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class InputTextTest {

    // T-C31
    @ParameterizedTest
    @CsvSource({
        "1234567890123, false",
        "12345678901234, true",
        "1234-5678-9012-3456, true",
        "１２３４　５６７８　９０１２　３４, true",
        "１２３４－５６７８－９０１２－３４, true",
        "注文1234567 電話7654321, false",
        "会員 12345678901234 様, true",
        "1234\u00A05678\u00A09012\u202F34, true",
        "1234ー5678ー9012ー34, true",
    })
    void 十四桁以上続く数字を見つける(String text, boolean expected) {
        assertThat(InputText.hasLongNumber(text)).isEqualTo(expected);
    }

    // T-C32
    @Test
    void 前後の半角と全角の空白を除き_空になったらNULLにする() {
        assertThat(InputText.trimToNull(" 　見本 青果店　 ")).isEqualTo("見本 青果店");
        assertThat(InputText.trimToNull(" 　 ")).isNull();
        assertThat(InputText.trimToNull("")).isNull();
        assertThat(InputText.trimToNull(null)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u00A0", "\u2007", "\u202F", "\u3000", "\u2003", "\t", "\n"})
    void 長い数字の途中で無視する空白は_前後からも除く(String space) {
        assertThat(InputText.hasLongNumber("1234567" + space + "8901234")).isTrue();
        assertThat(InputText.trimToNull(space + "Shop" + space + "A" + space + space))
                .isEqualTo("Shop" + space + "A");
        assertThat(InputText.trimToNull(space)).isNull();
        assertThat(InputText.trimMultilineToNull(space + "備考" + space)).isEqualTo("備考");
    }

    @Test
    void 途中も含めて_すべての空白を除く() {
        assertThat(InputText.removeSpaces("\u00A0 1　000\t円\n")).isEqualTo("1000円");
    }

    @Test
    void 途中に長い空白があっても_時間がかからない() {
        String text = "店" + " ".repeat(200_000) + "名";

        assertTimeoutPreemptively(
                Duration.ofSeconds(5),
                () -> assertThat(InputText.trimToNull(text)).isEqualTo(text));
    }

    @Test
    void 備考の改行を1文字にそろえる() {
        assertThat(InputText.trimMultilineToNull("\r\n1行目\r\n2行目\r\n")).isEqualTo("1行目\n2行目");
    }
}
