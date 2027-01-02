package com.zenigraph.csvimport;

import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/** 取り込みを読み書きするSQL。支払月は、{@code YearMonth} ではデータベースと受け渡せないため、その月の1日で表す。 */
@Mapper
public interface ImportMapper {

    /**
     * 取り込み元の、取り込み済みの支払月を、古い順に返す。取り消した取り込みは含まない。
     *
     * @return なければ空の一覧
     */
    List<LocalDate> findActiveMonths(long sourceId);

    /**
     * 取り込みを登録する。明細は登録しない。
     *
     * @param paymentMonth 支払月の1日
     * @return 登録した取り込みの id
     */
    long insert(long sourceId, LocalDate paymentMonth);
}
