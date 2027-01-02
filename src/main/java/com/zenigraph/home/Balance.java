package com.zenigraph.home;

import com.zenigraph.entry.Basis;
import java.time.YearMonth;

/**
 * 月の収支のJSON。金額の合計は、明細1件の上限を超えることがあるため {@code long} で持つ。
 *
 * @param difference 収入から支出を引いた額。支出のほうが多ければマイナスになる
 */
public record Balance(YearMonth month, Basis basis, long income, long expense, long difference) {}
