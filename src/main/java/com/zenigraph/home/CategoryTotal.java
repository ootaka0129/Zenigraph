package com.zenigraph.home;

/**
 * カテゴリ別の支出のうち、1つのカテゴリの合計。データベースから取り出した値を、そのままJSONにする。
 *
 * @param total 返品が多ければ、0以下になる
 */
public record CategoryTotal(long categoryId, String name, long total) {}
