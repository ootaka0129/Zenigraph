package com.zenigraph.common;

import java.util.regex.Pattern;

/** 入力された文字列の共通の処理。 */
public final class InputText {

    /** 空白とハイフンで区切られていても、14桁以上の数字とみなす。長音記号は、ハイフンの代わりに入力されやすいため含める */
    private static final Pattern LONG_NUMBER =
            Pattern.compile("(?:[0-9０-９][\\s\\u00A0\\u3000\\-－‐‑‒–—―−ーｰ]*){14}");

    private InputText() {}

    /** 前後の空白（全角を含む）を除く。空になったら null を返す。 */
    public static String trimToNull(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 改行を1文字にそろえてから、前後の空白を除く。ブラウザは改行を1文字と数えて制限し、2文字で送るため。 */
    public static String trimMultilineToNull(String text) {
        return trimToNull(text == null ? null : text.replace("\r\n", "\n").replace('\r', '\n'));
    }

    /** カード番号のような、14桁以上続く数字を含むか。 */
    public static boolean hasLongNumber(String text) {
        return text != null && LONG_NUMBER.matcher(text).find();
    }
}
