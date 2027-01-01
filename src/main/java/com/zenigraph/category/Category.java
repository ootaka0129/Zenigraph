package com.zenigraph.category;

/** 明細を分類するカテゴリ。区分ごとに別のカテゴリを持つ。 */
public record Category(long id, EntryType entryType, String name) {}
