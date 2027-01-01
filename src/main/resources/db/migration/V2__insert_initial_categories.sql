INSERT INTO categories (
    entry_type,
    name,
    sort_order,
    uncategorized
)
VALUES
    ('EXPENSE', '食費', 1, false),
    ('EXPENSE', '日用品', 2, false),
    ('EXPENSE', '住居費', 3, false),
    ('EXPENSE', '水道光熱費', 4, false),
    ('EXPENSE', '通信費', 5, false),
    ('EXPENSE', '交通費', 6, false),
    ('EXPENSE', '娯楽', 7, false),
    ('EXPENSE', '交際費', 8, false),
    ('EXPENSE', '医療', 9, false),
    ('EXPENSE', 'その他', 10, false),
    ('EXPENSE', '未分類', 11, true),
    ('INCOME', '給与', 1, false),
    ('INCOME', 'その他', 2, false);
