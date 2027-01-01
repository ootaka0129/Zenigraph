package com.zenigraph.entry;

/** 手入力の支出の支払方法。カードと後払いは、CSVの明細と二重になるため含めない。 */
public enum PaymentMethod {
    /** 現金 */
    CASH,
    /** 口座振替と振込 */
    TRANSFER,
    /** その他 */
    OTHER
}
