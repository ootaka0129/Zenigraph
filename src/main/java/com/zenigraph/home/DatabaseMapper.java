package com.zenigraph.home;

import org.apache.ibatis.annotations.Mapper;

/** データベースの状態を調べるSQLの呼び出し口。 */
@Mapper
public interface DatabaseMapper {

    /** つながっているPostgreSQLのバージョンを返す。 */
    String findVersion();
}
