package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

/** 明細を読み書きするSQL。削除と取り消しをした明細は、どの処理でも対象にしない。 */
@Mapper
public interface EntryMapper {

    /**
     * 期間の中の明細を、利用日の新しい順に返す。
     *
     * @param basis 利用日と支払日の、どちらで期間を調べるか
     * @param from 期間の初日
     * @param to 期間の末日の翌日。この日は含まない
     * @param categoryId null なら、すべてのカテゴリとする
     * @return なければ空の一覧
     */
    List<Entry> findByPeriod(Basis basis, LocalDate from, LocalDate to, Long categoryId);

    /**
     * 明細を1件探す。
     *
     * @return 存在しないか、削除済みなら空
     */
    Optional<Entry> findById(long id);

    /**
     * 区分、日付、金額、店名が同じ明細を、登録した順に返す。店名がないものどうしも、同じとみなす。
     *
     * @param excludedId 結果から除く、編集中の明細。null なら除かない
     * @return なければ空の一覧
     */
    List<Entry> findSame(EntryForm form, Long excludedId);

    /**
     * 期間の中の、手入力の支出を、登録した順に返す。
     *
     * @param from 期間の初日
     * @param to 期間の末日。この日も含む
     * @return なければ空の一覧
     */
    List<ManualExpense> findManualExpenses(LocalDate from, LocalDate to);

    /**
     * 期間の中の、同じ取り込み元から取り込んだ明細を返す。
     *
     * @param from 期間の初日
     * @param to 期間の末日。この日も含む
     * @return なければ空の一覧
     */
    List<EntryContent> findImportedContents(long sourceId, LocalDate from, LocalDate to);

    /** 手入力の明細を登録する。支払日は、利用日と同じ日にする。 */
    void insert(EntryForm form);

    /**
     * CSVの明細を、まとめて1つのSQLで登録する。
     *
     * @param paidOn すべての明細に共通の支払日
     * @param expenses
     *     1件以上の明細。空の一覧では、SQLとして正しくないため失敗する。1件ごとに値を6つ渡し、1つのSQLに渡せる値は65,535個までのため、呼び出す側で分ける
     */
    void insertImported(long importId, LocalDate paidOn, List<ImportedExpense> expenses);

    /**
     * 手入力の明細を変更する。支払日も、新しい利用日に合わせる。
     *
     * @return 変更した件数。手入力の有効な明細がなければ0
     */
    int updateManual(long id, EntryForm form);

    /**
     * CSVの明細のカテゴリと備考を変更する。
     *
     * @return 変更した件数。CSVの有効な明細がなければ0
     */
    int updateImported(long id, ImportedEntryForm form);

    /**
     * 手入力の明細を論理削除する。行は残る。
     *
     * @return 削除した件数。手入力の有効な明細がなければ0
     */
    int deleteManual(long id);

    /** 1回の取り込みで登録した明細を、まとめて論理削除する。行は残る。削除済みの明細の日時は変えない。 */
    void deleteImported(long importId);

    /**
     * 店名を重複なしで、最後に使った日の新しい順に返す。同じ日なら店名の順とする。
     *
     * @return なければ空の一覧
     */
    List<String> findShopNames(EntryType entryType);
}
