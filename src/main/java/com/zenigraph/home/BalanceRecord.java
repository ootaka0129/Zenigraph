package com.zenigraph.home;

/**
 * データベースから取り出した、1か月分の収入と支出の合計。{@link Balance} を作るために使う。
 *
 * @param income 明細がなければ0
 * @param expense 明細がなければ0。返品が多い月はマイナスになる
 */
public record BalanceRecord(long income, long expense) {}
