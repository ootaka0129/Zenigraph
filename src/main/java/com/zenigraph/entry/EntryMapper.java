package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EntryMapper {

    /** {@code from} 以上、{@code to} 未満の明細を返す。{@code categoryId} が null なら、すべてのカテゴリとする。 */
    List<Entry> findByPeriod(Basis basis, LocalDate from, LocalDate to, Long categoryId);

    Optional<Entry> findById(long id);

    /** 区分、日付、金額、店名が同じ明細を返す。{@code excludedId} は、編集中の明細自身を除くときに使う。 */
    List<Entry> findSame(EntryForm form, Long excludedId);

    void insert(EntryForm form);

    int updateManual(long id, EntryForm form);

    int updateImported(long id, ImportedEntryForm form);

    int deleteManual(long id);

    List<String> findShopNames(EntryType entryType);
}
