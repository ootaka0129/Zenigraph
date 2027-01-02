package com.zenigraph.entry;

import java.time.LocalDate;

/**
 * CSVの明細との重なりを調べるための、手入力の支出。
 *
 * @param shopName 店名。なければ null
 */
public record ManualExpense(long id, LocalDate usedOn, int amount, String shopName) {}
