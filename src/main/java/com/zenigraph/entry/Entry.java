package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import java.time.LocalDate;

/**
 * 登録済みの明細。
 *
 * @param usedOn 利用日
 * @param paidOn 支払日。手入力では利用日と同じ
 * @param amount 金額（円）。CSVの明細では、返金などでマイナスになることがある
 * @param shopName 店名。収入では収入元。なければ null
 * @param paymentMethod 支払方法。収入と、CSVの明細では null
 * @param note 備考。なければ null
 * @param importId 取り込みの番号。手入力では null
 * @param sourceName 取り込み元の名前。手入力では null
 */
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

    /** 手入力の明細かを調べる。取り込みの番号はCSVの明細だけが持つため、その有無で見分ける。 */
    public boolean isManual() {
        return importId == null;
    }
}
