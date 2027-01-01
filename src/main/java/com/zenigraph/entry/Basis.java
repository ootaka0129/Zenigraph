package com.zenigraph.entry;

/** 明細を月に分けるときの基準。 */
public enum Basis {
    /** 支払いベース。支払日の月に数える */
    PAID,
    /** 利用ベース。利用日の月に数える */
    USED
}
