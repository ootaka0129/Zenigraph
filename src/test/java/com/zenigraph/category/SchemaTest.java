package com.zenigraph.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zenigraph.support.WebTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Flywayで作られるテーブルと初期カテゴリ。 */
class SchemaTest extends WebTest {

    @Test
    void 六つのテーブルが作られる() {
        List<String> tables =
                data.jdbc()
                        .sql(
                                """
                                SELECT table_name FROM information_schema.tables
                                WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                                """)
                        .query(String.class)
                        .list();
        assertThat(tables)
                .containsExactlyInAnyOrder(
                        "entries",
                        "categories",
                        "shop_categories",
                        "import_sources",
                        "import_exclusions",
                        "imports");
    }

    @Test
    void 初期カテゴリが表示順に登録される() {
        assertThat(categories("EXPENSE"))
                .containsExactly(
                        "食費", "日用品", "住居費", "水道光熱費", "通信費", "交通費", "娯楽", "交際費", "医療", "その他", "未分類");
        assertThat(categories("INCOME")).containsExactly("給与", "その他");
        assertThat(
                        data.jdbc()
                                .sql("SELECT name FROM categories WHERE uncategorized")
                                .query(String.class)
                                .list())
                .containsExactly("未分類");
    }

    @Test
    void 制約とインデックスに設計書の名前が付いている() {
        List<String> names =
                data.jdbc()
                        .sql(
                                """
                                SELECT conname FROM pg_constraint
                                WHERE connamespace = 'public'::regnamespace AND contype <> 'n'
                                    AND conrelid <> 'flyway_schema_history'::regclass
                                UNION
                                SELECT indexname FROM pg_indexes
                                WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'
                                """)
                        .query(String.class)
                        .list();
        assertThat(names)
                .containsExactlyInAnyOrder(
                        "entries_pkey",
                        "categories_pkey",
                        "shop_categories_pkey",
                        "import_sources_pkey",
                        "import_exclusions_pkey",
                        "imports_pkey",
                        "categories_entry_type_name_key",
                        "categories_id_entry_type_key",
                        "categories_uncategorized_key",
                        "import_sources_name_key",
                        "import_exclusions_source_keyword_key",
                        "imports_active_month_key",
                        "entries_category_fkey",
                        "entries_import_fkey",
                        "shop_categories_category_fkey",
                        "import_exclusions_source_fkey",
                        "imports_source_fkey",
                        "entries_manual_amount_check",
                        "entries_manual_date_check",
                        "entries_manual_payment_method_check",
                        "entries_imported_type_check",
                        "entries_payment_method_check",
                        "entries_shop_name_check",
                        "entries_note_check",
                        "categories_entry_type_check",
                        "categories_name_check",
                        "categories_uncategorized_type_check",
                        "shop_categories_shop_name_check",
                        "shop_categories_entry_type_check",
                        "import_sources_name_check",
                        "import_sources_charset_check",
                        "import_sources_rows_check",
                        "import_sources_columns_check",
                        "import_sources_distinct_columns_check",
                        "import_sources_expense_sign_check",
                        "import_sources_closing_day_check",
                        "import_sources_payment_month_offset_check",
                        "import_sources_payment_order_check",
                        "import_sources_payment_day_check",
                        "import_sources_closing_set_check",
                        "import_exclusions_keyword_check",
                        "imports_payment_month_check",
                        "entries_used_on_idx",
                        "entries_paid_on_idx",
                        "entries_import_idx");
    }

    @ParameterizedTest
    @CsvSource({
        "amount = 0, entries_manual_amount_check",
        "paid_on = '2030-05-01', entries_manual_date_check",
        "payment_method = NULL, entries_manual_payment_method_check",
        "payment_method = 'CARD', entries_payment_method_check",
        "entry_type = 'INCOME', entries_category_fkey",
        "shop_name = '', entries_shop_name_check",
        "note = '', entries_note_check",
    })
    void 手入力の明細の決まりに反する値を拒否する(String assignment, String constraint) {
        long id = data.manual("2030-04-13", 1350, "見本青果店");
        // 区分だけを変えると、支払方法の制約にも反する
        String sql =
                constraint.endsWith("category_fkey")
                        ? "UPDATE entries SET payment_method = NULL, " + assignment
                        : "UPDATE entries SET " + assignment;
        assertThatThrownBy(() -> data.jdbc().sql(sql + " WHERE id = " + id).update())
                .hasMessageContaining(constraint);
    }

    private List<String> categories(String entryType) {
        return data.jdbc()
                .sql("SELECT name FROM categories WHERE entry_type = ? ORDER BY sort_order")
                .param(entryType)
                .query(String.class)
                .list();
    }
}
