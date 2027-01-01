package com.zenigraph.support;

import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** テスト用のデータベースの片付けと、架空の明細の用意。 */
@TestComponent
public class TestData {

    private final JdbcClient jdbc;

    public TestData(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 初期カテゴリ以外を空にする。家計のデータを消さないよう、接続先を必ず確かめる。 */
    public void clean() {
        String database = jdbc.sql("SELECT current_database()").query(String.class).single();
        if (!database.equals("zenigraph_test")) {
            throw new IllegalStateException("テスト用ではないデータベースに接続しています");
        }
        jdbc.sql("TRUNCATE entries, shop_categories, imports, import_exclusions, import_sources")
                .update();
    }

    public JdbcClient jdbc() {
        return jdbc;
    }

    public long categoryId(String entryType, String name) {
        return jdbc.sql("SELECT id FROM categories WHERE entry_type = ? AND name = ?")
                .params(entryType, name)
                .query(Long.class)
                .single();
    }

    public long food() {
        return categoryId("EXPENSE", "食費");
    }

    public long uncategorized() {
        return categoryId("EXPENSE", "未分類");
    }

    public long salary() {
        return categoryId("INCOME", "給与");
    }

    /** 手入力の支出。更新日時の変化を確かめられるよう、日時は過去にする。 */
    public long manual(String usedOn, int amount, String shopName, long categoryId, String note) {
        return jdbc.sql(
                        """
                        INSERT INTO entries (entry_type, used_on, paid_on, amount, shop_name,
                            payment_method, category_id, note, created_at, updated_at)
                        VALUES ('EXPENSE', :usedOn, :usedOn, :amount, :shopName,
                            'CASH', :categoryId, :note, '2000-01-01Z', '2000-01-01Z')
                        RETURNING id
                        """)
                .param("usedOn", LocalDate.parse(usedOn))
                .param("amount", amount)
                .param("shopName", shopName)
                .param("categoryId", categoryId)
                .param("note", note)
                .query(Long.class)
                .single();
    }

    public long manual(String usedOn, int amount, String shopName) {
        return manual(usedOn, amount, shopName, food(), null);
    }

    public long income(String usedOn, int amount, String shopName) {
        return jdbc.sql(
                        """
                        INSERT INTO entries (entry_type, used_on, paid_on, amount, shop_name, category_id)
                        VALUES ('INCOME', :usedOn, :usedOn, :amount, :shopName, :categoryId)
                        RETURNING id
                        """)
                .param("usedOn", LocalDate.parse(usedOn))
                .param("amount", amount)
                .param("shopName", shopName)
                .param("categoryId", salary())
                .query(Long.class)
                .single();
    }

    /** 取り込み元と取り込みを用意し、取り込みの id を返す。 */
    public long importOf(String sourceName, String paymentMonth) {
        long sourceId =
                jdbc.sql(
                                """
                                INSERT INTO import_sources (name, charset, skip_head_rows, has_header_row,
                                    skip_tail_rows, has_total_row, date_column, amount_column, shop_column, expense_sign)
                                VALUES (?, 'UTF-8', 0, true, 0, false, 1, 2, 3, 'PLUS')
                                RETURNING id
                                """)
                        .param(sourceName)
                        .query(Long.class)
                        .single();
        return jdbc.sql(
                        "INSERT INTO imports (import_source_id, payment_month) VALUES (?, ?) RETURNING id")
                .params(sourceId, LocalDate.parse(paymentMonth + "-01"))
                .query(Long.class)
                .single();
    }

    public long imported(
            long importId,
            String usedOn,
            String paidOn,
            int amount,
            String shopName,
            long category) {
        return jdbc.sql(
                        """
                        INSERT INTO entries (entry_type, used_on, paid_on, amount, shop_name, category_id, import_id)
                        VALUES ('EXPENSE', :usedOn, :paidOn, :amount, :shopName, :category, :importId)
                        RETURNING id
                        """)
                .param("usedOn", LocalDate.parse(usedOn))
                .param("paidOn", LocalDate.parse(paidOn))
                .param("amount", amount)
                .param("shopName", shopName)
                .param("category", category)
                .param("importId", importId)
                .query(Long.class)
                .single();
    }

    public void markDeleted(long id) {
        jdbc.sql("UPDATE entries SET deleted_at = now() WHERE id = ?").param(id).update();
    }

    public long count() {
        return jdbc.sql("SELECT count(*) FROM entries").query(Long.class).single();
    }

    /** 1件の明細を、項目を「|」でつないだ1行で返す。変わっていないことも、まとめて比べられる。 */
    public String row(long id) {
        return jdbc.sql(
                        """
                        SELECT concat_ws('|', entry_type, used_on, paid_on, amount, coalesce(shop_name, 'NULL'),
                            coalesce(payment_method, 'NULL'),
                            (SELECT name FROM categories c WHERE c.id = category_id), coalesce(note, 'NULL'),
                            CASE WHEN deleted_at IS NULL THEN '有効' ELSE '削除' END)
                        FROM entries WHERE id = ?
                        """)
                .param(id)
                .query(String.class)
                .single();
    }

    public String lastRow() {
        return row(jdbc.sql("SELECT max(id) FROM entries").query(Long.class).single());
    }

    /** 店名とカテゴリの記録を「店名=カテゴリ」で返す。 */
    public List<String> shopCategories() {
        return jdbc.sql(
                        """
                        SELECT s.shop_name || '=' || c.name
                        FROM shop_categories s INNER JOIN categories c ON c.id = s.category_id
                        ORDER BY s.shop_name
                        """)
                .query(String.class)
                .list();
    }
}
