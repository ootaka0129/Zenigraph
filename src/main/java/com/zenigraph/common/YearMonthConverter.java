package com.zenigraph.common;

import java.time.YearMonth;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** 標準の変換は範囲の外の年月も受け付けるため、代わりに使う。空文字は指定なしとする。 */
@Component
public class YearMonthConverter implements Converter<String, YearMonth> {

    @Override
    public YearMonth convert(String source) {
        return source.isEmpty() ? null : Months.parse(source);
    }
}
