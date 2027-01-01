package com.zenigraph.entry;

import com.zenigraph.support.FormRequest;

/** 明細のフォームの送信。誤りのない内容から、確かめたい項目だけを変えて使う。 */
final class EntryRequest extends FormRequest<EntryRequest> {

    /** 2030-04-13、1,350円、見本青果店の支出。備考はない。 */
    static EntryRequest expense(long categoryId) {
        return new EntryRequest()
                .with("entryType", "EXPENSE")
                .with("usedOn", "2030-04-13")
                .with("amount", "1350")
                .with("shopName", "見本青果店")
                .with("paymentMethod", "CASH")
                .with("categoryId", categoryId)
                .with("note", "");
    }

    /** 2030-04-13、1,350円、架空株式会社の収入。支払方法と備考はない。 */
    static EntryRequest income(long categoryId) {
        return expense(categoryId)
                .with("entryType", "INCOME")
                .with("shopName", "架空株式会社")
                .without("paymentMethod");
    }

    /** 項目のない送信。CSVの明細の編集と、削除で使う。 */
    static EntryRequest empty() {
        return new EntryRequest();
    }
}
