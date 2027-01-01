package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import java.time.LocalDate;

/** 登録済みの明細。{@code importId} と {@code sourceName} は、手入力の明細では null になる。 */
public record Entry(
        long id,
        EntryType entryType,
        LocalDate usedOn,
        LocalDate paidOn,
        int amount,
        String shopName,
        PaymentMethod paymentMethod,
        long categoryId,
        String categoryName,
        String note,
        Long importId,
        String sourceName) {

    public boolean isManual() {
        return importId == null;
    }
}
