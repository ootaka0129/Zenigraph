package com.zenigraph.home;

import com.zenigraph.entry.Basis;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/**
 * ホームの集計のSQL。削除と取り消しをした明細は、どの処理でも数えない。
 *
 * <p>期間は、{@code from}（初日）から {@code to}（末日の翌日。この日は含まない）の前までとする。{@code basis}
 * は、利用日と支払日の、どちらで期間を調べるかを表す。
 */
@Mapper
public interface SummaryMapper {

    /** 有効な明細か取り込み元が、1件でもあるかを調べる。 */
    boolean hasData();

    /** 期間の中の、収入と支出の合計を返す。 */
    BalanceRecord findBalance(Basis basis, LocalDate from, LocalDate to);

    /**
     * 期間の中の支出の合計を、カテゴリごとに、大きい順で返す。同じ額なら、カテゴリの表示順とする。
     *
     * @return 明細があるカテゴリだけ。なければ空の一覧
     */
    List<CategoryTotal> findCategoryTotals(Basis basis, LocalDate from, LocalDate to);

    /**
     * 期間の中の収入と支出の合計を、月ごとに、古い順で返す。
     *
     * @param categoryId null なら、すべてのカテゴリとする
     * @return 明細がある月だけ。なければ空の一覧
     */
    List<TrendRecord> findTrend(Basis basis, LocalDate from, LocalDate to, Long categoryId);
}
