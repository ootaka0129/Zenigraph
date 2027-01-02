package com.zenigraph.entry;

import java.time.LocalDate;

/**
 * CSVから取り込んで登録する支出。支払日と取り込みの番号は、まとめて登録するすべての明細で同じため、含めない。
 *
 * @param amount 金額（円）。返金などではマイナスになる
 * @param shopName 店名。なければ null
 */
public record ImportedExpense(LocalDate usedOn, int amount, String shopName, long categoryId) {}
