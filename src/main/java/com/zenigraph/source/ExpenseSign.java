package com.zenigraph.source;

/** 支出の符号。CSVの支出の金額が、プラスとマイナスのどちらで書かれているかを表す。書き方が、CSVの発行元によって違うため設定する。 */
public enum ExpenseSign {
    /** 支出がプラスで書かれている（例: 1,000） */
    PLUS,
    /** 支出がマイナスで書かれている（例: -1,000） */
    MINUS
}
