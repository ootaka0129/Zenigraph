package com.zenigraph.entry;

import java.time.LocalDate;

/**
 * 明細の利用日、金額、店名の組。3つがすべて同じ明細かを、組どうしを比べて調べるために使う。
 *
 * @param shopName 店名。なければ null。null どうしも同じとみなす
 */
public record EntryContent(LocalDate usedOn, int amount, String shopName) {}
