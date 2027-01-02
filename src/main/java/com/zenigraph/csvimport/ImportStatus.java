package com.zenigraph.csvimport;

import java.time.LocalDate;

/**
 * 取り込み元1件の、どの月まで取り込んだかの状況。ホームに表示する。
 *
 * @param latestMonth 取り込み済みの最も新しい支払月の1日。取り込んでいないか、すべて取り消していれば null
 */
public record ImportStatus(String sourceName, LocalDate latestMonth) {}
