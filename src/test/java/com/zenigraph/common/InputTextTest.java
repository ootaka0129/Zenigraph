package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    @Test
    void 備考の改行を1文字にそろえる() {
        assertThat(InputText.trimMultilineToNull("\r\n1行目\r\n2行目\r\n")).isEqualTo("1行目\n2行目");
    }
}
