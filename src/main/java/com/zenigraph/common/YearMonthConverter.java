package com.zenigraph.common;

import java.time.YearMonth;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** URLやフォームの文字列を年月に変換する。標準の変換は範囲の外の年月も受け付けるため、代わりに使う。 */
@Component
public class YearMonthConverter implements Converter<String, YearMonth> {

    /**
     * {@code yyyy-MM} を変換する。
     *
     * @return 空文字は指定なしとして null を返す
     * @throws IllegalArgumentException 形式が違うか、範囲の外のとき
     */
    @Override
    public YearMonth convert(String source) {
        return source.isEmpty() ? null : Months.parse(source);
    }
}
