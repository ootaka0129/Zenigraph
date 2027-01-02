package com.zenigraph.csvimport;

import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/** 取り込みを読み書きするSQL。支払月は、{@code YearMonth} ではデータベースと受け渡せないため、その月の1日で表す。 */
@Mapper
public interface ImportMapper {

    /**
     * すべての取り込みを、明細の件数と合計を付けて、取り込んだ日時の新しい順に返す。取り消した取り込みも含む。
     *
     * @return なければ空の一覧
     */
    List<ImportRecord> findAll();

    /**
     * 取り込み元の、取り込み済みの支払月を、古い順に返す。取り消した取り込みは含まない。
     *
     * @return なければ空の一覧
     */
    List<LocalDate> findActiveMonths(long sourceId);

    /**
     * 取り込み元ごとの、取り込み済みの最も新しい支払月を、取り込み元を登録した順に返す。取り消した取り込みは数えない。
     *
     * @return 取り込み元がなければ空の一覧
     */
    List<ImportStatus> findStatuses();

    /**
     * 取り込みを登録する。明細は登録しない。
     *
     * @param paymentMonth 支払月の1日
     * @return 登録した取り込みの id
     */
    long insert(long sourceId, LocalDate paymentMonth);

    /**
     * 取り込みを論理削除する。明細は削除しない。
     *
     * @return 取り消した件数。存在しないか、取り消し済みなら0
     */
    int cancel(long id);
}
