package com.zenigraph.support;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** テスト用のデータベースの片付けと、架空の明細と取り込み元の用意。 */
@TestComponent
@RequiredArgsConstructor
public class TestData {

    private final JdbcClient jdbc;

    /** 初期カテゴリ以外を空にする。家計のデータを消さないよう、接続先を必ず確かめる。 */
    public void clean() {
        String database = jdbc.sql("SELECT current_database()").query(String.class).single();
        if (!database.equals("zenigraph_test")) {
            throw new IllegalStateException("テスト用ではないデータベースに接続しています");
        }
        jdbc.sql("TRUNCATE entries, shop_categories, imports, import_exclusions, import_sources")
                .update();
    }

    /** ここにない準備や確認のために、SQLを直接実行する。 */
    public JdbcClient jdbc() {
        return jdbc;
    }

    /** 初期カテゴリの id を返す。{@code entryType} は EXPENSE か INCOME。 */
    public long categoryId(String entryType, String name) {
        return jdbc.sql("SELECT id FROM categories WHERE entry_type = ? AND name = ?")
                .params(entryType, name)
                .query(Long.class)
                .single();
    }

    /** 支出の「食費」の id。 */
    public long food() {
        return categoryId("EXPENSE", "食費");
    }

    /** 支出の「未分類」の id。 */
    public long uncategorized() {
        return categoryId("EXPENSE", "未分類");
    }

    /** 収入の「給与」の id。 */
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

    /** 手入力の支出。カテゴリは食費、備考はなしとする。 */
    public long manual(String usedOn, int amount, String shopName) {
        return manual(usedOn, amount, shopName, food(), null);
    }

    /** 手入力の収入。カテゴリは給与とする。 */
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

    /** 取り込み元「カードA」から取り込んだ支出。支払日の月の取り込みがなければ、取り込み元と一緒に用意する。1つのテストで使えるのは、1か月分だけとする。 */
    public long imported(
            String usedOn, String paidOn, int amount, String shopName, long categoryId) {
        LocalDate paymentDate = LocalDate.parse(paidOn);
        long importId = importOf(paymentDate.withDayOfMonth(1));
        return imported(importId, usedOn, paymentDate, amount, shopName, categoryId);
    }

    /** 指定した取り込み元から取り込んだ支出。支払日の月の取り込みも、新しく用意する。同じ取り込み元と月では、1回だけ使える。 */
    public long importedFrom(
            long sourceId, String usedOn, String paidOn, int amount, String shopName) {
        LocalDate paymentDate = LocalDate.parse(paidOn);
        long importId = createImport(sourceId, paymentDate.withDayOfMonth(1));
        return imported(importId, usedOn, paymentDate, amount, shopName, food());
    }

    private long imported(
            long importId,
            String usedOn,
            LocalDate paymentDate,
            int amount,
            String shopName,
            long categoryId) {
        return jdbc.sql(
                        """
                        INSERT INTO entries (entry_type, used_on, paid_on, amount, shop_name, category_id, import_id)
                        VALUES ('EXPENSE', :usedOn, :paidOn, :amount, :shopName, :categoryId, :importId)
                        RETURNING id
                        """)
                .param("usedOn", LocalDate.parse(usedOn))
                .param("paidOn", paymentDate)
                .param("amount", amount)
                .param("shopName", shopName)
                .param("categoryId", categoryId)
                .param("importId", importId)
                .query(Long.class)
                .single();
    }

    /** 支払月の取り込みの id を返す。なければ、取り込み元「カードA」と一緒に用意する。 */
    private long importOf(LocalDate paymentMonth) {
        return jdbc.sql("SELECT id FROM imports WHERE payment_month = ?")
                .param(paymentMonth)
                .query(Long.class)
                .optional()
                .orElseGet(() -> createImport(source("カードA"), paymentMonth));
    }

    private long createImport(long sourceId, LocalDate paymentMonth) {
        return jdbc.sql(
                        "INSERT INTO imports (import_source_id, payment_month) VALUES (?, ?) RETURNING id")
                .params(sourceId, paymentMonth)
                .query(Long.class)
                .single();
    }

    /** 締め日と除外条件のない取り込み元。 */
    public long source(String name) {
        return jdbc.sql(
                        """
                        INSERT INTO import_sources (name, charset, skip_head_rows, has_header_row,
                            skip_tail_rows, has_total_row, date_column, amount_column, shop_column, expense_sign)
                        VALUES (?, 'UTF-8', 0, true, 0, false, 1, 2, 3, 'PLUS')
                        RETURNING id
                        """)
                .param(name)
                .query(Long.class)
                .single();
    }

    /** CSVを取り込める取り込み元。{@link #source} に、20日締め、翌月5日払いの設定を加えたもの。CSVは、見出しの後に「利用日,金額,店名」の順で書く。 */
    public long importableSource(String name) {
        long id = source(name);
        jdbc.sql(
                        """
                        UPDATE import_sources
                        SET closing_day = 20, payment_month_offset = 1, payment_day = 5
                        WHERE id = ?
                        """)
                .param(id)
                .update();
        return id;
    }

    /** 取り込み元を、CSVに合計の行がある設定に変える。 */
    public void addTotalRow(long sourceId) {
        jdbc.sql("UPDATE import_sources SET has_total_row = true WHERE id = ?")
                .param(sourceId)
                .update();
    }

    /** 取り込み元に、除外条件を加える。 */
    public void addKeyword(long sourceId, String keyword) {
        jdbc.sql("INSERT INTO import_exclusions (import_source_id, keyword) VALUES (?, ?)")
                .params(sourceId, keyword)
                .update();
    }

    /** 店名とカテゴリの組み合わせを記録する。 */
    public void shopCategory(String shopName, long categoryId) {
        jdbc.sql("INSERT INTO shop_categories (shop_name, category_id) VALUES (?, ?)")
                .params(shopName, categoryId)
                .update();
    }

    /** 最後に登録した取り込み元の id。 */
    public long lastSourceId() {
        return jdbc.sql("SELECT max(id) FROM import_sources").query(Long.class).single();
    }

    /** 取り込み元の件数。 */
    public long sourceCount() {
        return jdbc.sql("SELECT count(*) FROM import_sources").query(Long.class).single();
    }

    /** 1件の取り込み元を、項目を「|」でつないだ1行で返す。順番はテーブルの列と同じ。 */
    public String sourceRow(long id) {
        return jdbc.sql(
                        """
                        SELECT concat_ws('|', name, charset, skip_head_rows, has_header_row::text, skip_tail_rows,
                            has_total_row::text, date_column, amount_column, shop_column, expense_sign,
                            coalesce(closing_day::text, 'NULL'), coalesce(payment_month_offset::text, 'NULL'),
                            coalesce(payment_day::text, 'NULL'))
                        FROM import_sources WHERE id = ?
                        """)
                .param(id)
                .query(String.class)
                .single();
    }

    /** 取り込み元の除外条件を、登録した順に返す。 */
    public List<String> keywords(long sourceId) {
        return jdbc.sql(
                        "SELECT keyword FROM import_exclusions WHERE import_source_id = ? ORDER BY id")
                .param(sourceId)
                .query(String.class)
                .list();
    }

    /** 明細を、削除した状態にする。行は残る。 */
    public void markDeleted(long id) {
        jdbc.sql("UPDATE entries SET deleted_at = now() WHERE id = ?").param(id).update();
    }

    /** 明細の件数。削除した明細も数える。 */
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

    /** すべての明細を、登録した順に、{@link #row} と同じ形で返す。 */
    public List<String> rows() {
        return jdbc.sql("SELECT id FROM entries ORDER BY id").query(Long.class).list().stream()
                .map(this::row)
                .toList();
    }

    /** 取り込みを、登録した順に「取り込み元の名前|支払月の1日」で返す。 */
    public List<String> imports() {
        return jdbc.sql(
                        """
                        SELECT concat_ws('|', s.name, i.payment_month)
                        FROM imports i INNER JOIN import_sources s ON s.id = i.import_source_id
                        ORDER BY i.id
                        """)
                .query(String.class)
                .list();
    }

    /** 最後に登録した明細を、{@link #row} と同じ形で返す。 */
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
