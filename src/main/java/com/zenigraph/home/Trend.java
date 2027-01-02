package com.zenigraph.home;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.zenigraph.entry.Basis;
import java.util.List;

/**
 * 月ごとの推移のJSON。
 *
 * @param category 絞り込んでいるカテゴリ。絞り込んでいなければ null で、JSONには含めない
 * @param months 古い順の12か月分
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Trend(Basis basis, SelectedCategory category, List<TrendMonth> months) {

    /** 絞り込んでいるカテゴリ。明細が1件もなくても、画面の見出しに名前を出すために返す。 */
    public record SelectedCategory(long categoryId, String name) {}
}
