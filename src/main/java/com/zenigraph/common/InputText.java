package com.zenigraph.common;

import java.util.regex.Pattern;
import org.springframework.validation.Errors;

/** 入力された文字列の共通の処理。 */
public final class InputText {

    /**
     * 空白とみなす文字。全角の空白、改行、タブのほか、ノーブレークスペース（U+00A0 など）も含む。
     *
     * <p>標準の {@code strip()}
     * はノーブレークスペースを除かないため、見た目が同じ店名でも違う店名として扱われ、重複の警告が出ない。前後の空白と、文字の途中の空白とで対象がずれないよう、どの処理でもこの定数を使う。
     */
    private static final String SPACES = "\\p{javaWhitespace}\\p{javaSpaceChar}";

    /**
     * 文字列の先頭か末尾に続く空白。
     *
     * <p>末尾側の {@code (?<!…)} は、空白の続きの途中から調べ直すことを防ぐ。長い空白を含む入力でも、時間がかからないようにするため。
     */
    private static final Pattern EDGE_SPACES =
            Pattern.compile("\\A[" + SPACES + "]+|(?<![" + SPACES + "])[" + SPACES + "]+\\z");

    private static final Pattern ANY_SPACES = Pattern.compile("[" + SPACES + "]+");

    /** 長い数字の途中にあっても無視する文字。長音記号は、ハイフンの代わりに入力されやすいため含める */
    private static final String SEPARATORS = SPACES + "\\-－‐‑‒–—―−ーｰ";

    /** この桁数以上の数字を、カード番号のような長い数字とみなす */
    private static final int LONG_NUMBER_DIGITS = 14;

    private static final Pattern LONG_NUMBER =
            Pattern.compile("(?:[0-9０-９][" + SEPARATORS + "]*){" + LONG_NUMBER_DIGITS + "}");

    private InputText() {}

    /**
     * 前後の空白（全角とノーブレークスペースを含む）を除く。
     *
     * @return {@code text} が null か、空白だけなら null
     */
    public static String trimToNull(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = EDGE_SPACES.matcher(text).replaceAll("");
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 途中も含めて、すべての空白（全角とノーブレークスペースを含む）を除く。 */
    public static String removeSpaces(String text) {
        return ANY_SPACES.matcher(text).replaceAll("");
    }

    /**
     * 改行を1文字（LF）にそろえてから、前後の空白を除く。
     *
     * <p>ブラウザは改行を1文字と数えて文字数を制限するが、送るときは2文字（CRLF）に変える。そのまま数えると、画面で入力できた備考が誤りになるため、そろえる。
     *
     * @return {@code text} が null か、空白だけなら null
     */
    public static String trimMultilineToNull(String text) {
        if (text == null) {
            return null;
        }
        String unified = text.replace("\r\n", "\n").replace('\r', '\n');
        return trimToNull(unified);
    }

    /**
     * カード番号のような、14桁以上続く数字を含むかを調べる。null なら含まないとする。
     *
     * <p>書き方を変えたカード番号も見つけられるよう、全角の数字も数え、間の空白とハイフンは無視する。
     */
    public static boolean hasLongNumber(String text) {
        return text != null && LONG_NUMBER.matcher(text).find();
    }

    /**
     * 入力の項目に長い数字が含まれていれば、誤りとして {@code errors} に加える。その項目にすでに誤りがあれば、1項目に出す理由を1つにするため、重ねて加えない。
     *
     * @param field 入力の項目の名前
     * @param value 入力された値。null なら誤りにしない
     */
    public static void rejectLongNumber(String field, String value, Errors errors) {
        if (!errors.hasFieldErrors(field) && hasLongNumber(value)) {
            errors.rejectValue(field, "common.longNumber");
        }
    }
}
