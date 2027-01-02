package com.zenigraph.category;

/** 店名とカテゴリの記録1件分。最後にその店名に選ばれたカテゴリを表す。 */
public record ShopCategory(String shopName, long categoryId) {}
