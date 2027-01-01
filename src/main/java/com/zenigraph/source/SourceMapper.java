package com.zenigraph.source;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

/** 取り込み元と除外条件を読み書きするSQL。 */
@Mapper
public interface SourceMapper {

    /**
     * すべての取り込み元を、登録した順に返す。
     *
     * @return なければ空の一覧
     */
    List<ImportSource> findAll();

    /**
     * 取り込み元を1件探す。
     *
     * @return 存在しなければ空
     */
    Optional<ImportSource> findById(long id);

    /**
     * 同じ名前の取り込み元があるかを調べる。
     *
     * @param excludedId 調べる対象から除く、編集中の取り込み元。null なら除かない
     */
    boolean existsByName(String name, Long excludedId);

    /**
     * 取り込み元を登録する。除外条件は登録しない。
     *
     * @return 登録した取り込み元の id
     */
    long insert(SourceForm form);

    /**
     * 取り込み元を変更する。除外条件は変更しない。
     *
     * @return 変更した件数。存在しなければ0
     */
    int update(long id, SourceForm form);

    /**
     * 取り込み元の除外条件を、入力した順に返す。
     *
     * @return なければ空の一覧
     */
    List<String> findKeywords(long sourceId);

    /**
     * 除外条件をまとめて登録する。
     *
     * @param keywords 1件以上の、重複のない除外条件。空の一覧では、SQLとして正しくないため失敗する
     */
    void insertKeywords(long sourceId, List<String> keywords);

    /** 取り込み元の除外条件を、すべて削除する。 */
    void deleteKeywords(long sourceId);
}
