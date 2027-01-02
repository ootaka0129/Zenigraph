package com.zenigraph.csvimport;

import java.time.YearMonth;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 確認画面の入力内容。明細の内容は受け取らない。サーバーに置いた内容を登録し、書き換えられないようにするため。 */
@Getter
@Setter
public class ImportForm {

    /** 確認番号。送られなければ null */
    private String token;

    /** 支払月。空欄か、変換できない値なら null */
    private YearMonth paymentMonth;

    /** 変更したカテゴリ。「明細の番号:カテゴリの番号」の形 */
    private List<String> categoryChanges = List.of();

    /** 画面に表示した、手入力の明細との重なり。「明細の番号:手入力の明細の番号」の形 */
    private List<String> shownOverlaps = List.of();

    /** 重なる明細のうち、登録するものの番号 */
    private List<String> includedRows = List.of();
}
