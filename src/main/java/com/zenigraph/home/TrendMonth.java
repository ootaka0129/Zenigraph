package com.zenigraph.home;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.YearMonth;

/**
 * 月ごとの推移のうち、1か月分の合計。
 *
 * @param income カテゴリで絞り込んでいれば null で、JSONには含めない。{@link Trend} に付けた指定は中の値に効かないため、ここにも付ける
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TrendMonth(YearMonth month, Long income, long expense) {}
