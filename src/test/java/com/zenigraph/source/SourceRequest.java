package com.zenigraph.source;

import com.zenigraph.support.FormRequest;

/** 取り込み元のフォームの送信。誤りのない内容から、確かめたい項目だけを変えて使う。 */
final class SourceRequest extends FormRequest<SourceRequest> {

    /** 20日締め、翌月5日払いの取り込み元。除外条件はない。初期値のままでは気づけない誤りを見つけるため、どの項目も画面の初期値とは違う値にする。 */
    static SourceRequest named(String name) {
        return new SourceRequest()
                .with("name", name)
                .with("charset", "Shift_JIS")
                .with("skipHeadRows", 1)
                .with("hasHeaderRow", false)
                .with("skipTailRows", 2)
                .with("hasTotalRow", true)
                .with("dateColumn", 3)
                .with("amountColumn", 5)
                .with("shopColumn", 4)
                .with("expenseSign", "MINUS")
                .with("hasClosingDay", true)
                .with("closingDay", 20)
                .with("paymentMonthOffset", 1)
                .with("paymentDay", 5);
    }

    /** 締め日、支払月の差、支払日を変える。空文字なら、選んでいない状態になる。 */
    SourceRequest closing(Object closingDay, Object paymentMonthOffset, Object paymentDay) {
        return with("closingDay", closingDay)
                .with("paymentMonthOffset", paymentMonthOffset)
                .with("paymentDay", paymentDay);
    }

    /** 除外条件を、1件ごとに {@code keyword} の項目として送る。 */
    SourceRequest keywords(String... keywords) {
        return withAll("keyword", keywords);
    }
}
