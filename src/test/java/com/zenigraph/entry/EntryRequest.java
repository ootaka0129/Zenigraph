package com.zenigraph.entry;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** 明細のフォームの送信。誤りのない内容から、確かめたい項目だけを変えて使う。 */
final class EntryRequest {

    private final MultiValueMap<String, String> values = new LinkedMultiValueMap<>();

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

    /** 項目の値を設定する。すでにあれば置き換える。 */
    EntryRequest with(String name, Object value) {
        values.set(name, value.toString());
        return this;
    }

    /** 項目そのものを送らないようにする。 */
    EntryRequest without(String name) {
        values.remove(name);
        return this;
    }

    /** 送り先を決めて、POSTの要求にする。 */
    MockHttpServletRequestBuilder to(String url) {
        return post(url).params(values);
    }
}
