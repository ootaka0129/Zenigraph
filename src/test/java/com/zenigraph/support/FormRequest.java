package com.zenigraph.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * フォームの送信。機能ごとのクラスが誤りのない内容を用意し、確かめたい項目だけを変えて使う。
 *
 * @param <T> 継承したクラス自身。値を変えた後も、そのクラスのメソッドを続けて呼べるようにする
 */
public abstract class FormRequest<T extends FormRequest<T>> {

    private final MultiValueMap<String, String> values = new LinkedMultiValueMap<>();

    /** 項目の値を設定する。すでにあれば置き換える。 */
    public T with(String name, Object value) {
        values.set(name, value.toString());
        return self();
    }

    /** 同じ名前の項目を、値の数だけ送るようにする。すでにあれば置き換える。 */
    public T withAll(String name, String... newValues) {
        values.remove(name);
        for (String value : newValues) {
            values.add(name, value);
        }
        return self();
    }

    /** 項目そのものを送らないようにする。 */
    public T without(String name) {
        values.remove(name);
        return self();
    }

    /** 送り先を決めて、POSTの要求にする。 */
    public MockHttpServletRequestBuilder to(String url) {
        return post(url).params(values);
    }

    @SuppressWarnings("unchecked")
    private T self() {
        return (T) this;
    }
}
