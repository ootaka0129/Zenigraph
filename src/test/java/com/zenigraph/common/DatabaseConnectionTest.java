package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.support.WebTest;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** テストの接続先。家計のデータベースにつながっていないことを確かめる。 */
class DatabaseConnectionTest extends WebTest {

    @Autowired private DataSource dataSource;

    @Test
    void 起動すると_テスト専用のデータベースにつながる() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getCatalog()).isEqualTo("zenigraph_test");
        }
    }

    @Test
    void 設計で決めた版のPostgreSQLにつながる() {
        String version =
                data.jdbc()
                        .sql("SELECT current_setting('server_version')")
                        .query(String.class)
                        .single();
        assertThat(version).startsWith("18.");
    }
}
