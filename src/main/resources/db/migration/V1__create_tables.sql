-- テーブル、制約、インデックスの内容は、doc/02_basic_design/03_tables.md を参照

CREATE TABLE categories (
    id bigint GENERATED ALWAYS AS IDENTITY,
    entry_type varchar(10) NOT NULL,
    name varchar(50) NOT NULL,
    sort_order integer NOT NULL,
    uncategorized boolean NOT NULL DEFAULT false,
    CONSTRAINT categories_pkey PRIMARY KEY (id),
    CONSTRAINT categories_entry_type_name_key UNIQUE (entry_type, name),
    CONSTRAINT categories_id_entry_type_key UNIQUE (id, entry_type),
    CONSTRAINT categories_entry_type_check CHECK (entry_type IN ('INCOME', 'EXPENSE')),
    CONSTRAINT categories_name_check CHECK (name <> ''),
    CONSTRAINT categories_uncategorized_type_check CHECK (NOT uncategorized OR entry_type = 'EXPENSE')
);

CREATE UNIQUE INDEX categories_uncategorized_key
    ON categories (uncategorized)
    WHERE uncategorized;

CREATE TABLE shop_categories (
    shop_name varchar(200) NOT NULL,
    entry_type varchar(10) NOT NULL DEFAULT 'EXPENSE',
    category_id bigint NOT NULL,
    CONSTRAINT shop_categories_pkey PRIMARY KEY (shop_name),
    CONSTRAINT shop_categories_category_fkey
        FOREIGN KEY (category_id, entry_type) REFERENCES categories (id, entry_type),
    CONSTRAINT shop_categories_shop_name_check CHECK (shop_name <> ''),
    CONSTRAINT shop_categories_entry_type_check CHECK (entry_type = 'EXPENSE')
);

CREATE TABLE import_sources (
    id bigint GENERATED ALWAYS AS IDENTITY,
    name varchar(50) NOT NULL,
    charset varchar(20) NOT NULL,
    skip_head_rows integer NOT NULL,
    has_header_row boolean NOT NULL,
    skip_tail_rows integer NOT NULL,
    has_total_row boolean NOT NULL,
    date_column integer NOT NULL,
    amount_column integer NOT NULL,
    shop_column integer NOT NULL,
    expense_sign varchar(10) NOT NULL,
    closing_day integer,
    payment_month_offset integer,
    payment_day integer,
    CONSTRAINT import_sources_pkey PRIMARY KEY (id),
    CONSTRAINT import_sources_name_key UNIQUE (name),
    CONSTRAINT import_sources_name_check CHECK (name <> ''),
    CONSTRAINT import_sources_charset_check CHECK (charset IN ('UTF-8', 'Shift_JIS')),
    CONSTRAINT import_sources_rows_check CHECK (skip_head_rows >= 0 AND skip_tail_rows >= 0),
    CONSTRAINT import_sources_columns_check
        CHECK (date_column >= 1 AND amount_column >= 1 AND shop_column >= 1),
    CONSTRAINT import_sources_distinct_columns_check
        CHECK (date_column <> amount_column AND date_column <> shop_column AND amount_column <> shop_column),
    CONSTRAINT import_sources_expense_sign_check CHECK (expense_sign IN ('PLUS', 'MINUS')),
    CONSTRAINT import_sources_closing_day_check CHECK (closing_day BETWEEN 1 AND 31),
    CONSTRAINT import_sources_payment_month_offset_check CHECK (payment_month_offset BETWEEN 0 AND 12),
    CONSTRAINT import_sources_payment_order_check CHECK (payment_month_offset > 0 OR payment_day >= closing_day),
    CONSTRAINT import_sources_payment_day_check CHECK (payment_day BETWEEN 1 AND 31),
    CONSTRAINT import_sources_closing_set_check
        CHECK (num_nonnulls(closing_day, payment_month_offset, payment_day) IN (0, 3))
);

CREATE TABLE import_exclusions (
    id bigint GENERATED ALWAYS AS IDENTITY,
    import_source_id bigint NOT NULL,
    keyword varchar(100) NOT NULL,
    CONSTRAINT import_exclusions_pkey PRIMARY KEY (id),
    CONSTRAINT import_exclusions_source_keyword_key UNIQUE (import_source_id, keyword),
    CONSTRAINT import_exclusions_source_fkey
        FOREIGN KEY (import_source_id) REFERENCES import_sources (id),
    CONSTRAINT import_exclusions_keyword_check CHECK (keyword <> '')
);

CREATE TABLE imports (
    id bigint GENERATED ALWAYS AS IDENTITY,
    import_source_id bigint NOT NULL,
    payment_month date NOT NULL,
    imported_at timestamptz NOT NULL DEFAULT now(),
    canceled_at timestamptz,
    CONSTRAINT imports_pkey PRIMARY KEY (id),
    CONSTRAINT imports_source_fkey
        FOREIGN KEY (import_source_id) REFERENCES import_sources (id),
    CONSTRAINT imports_payment_month_check CHECK (EXTRACT(DAY FROM payment_month) = 1)
);

CREATE UNIQUE INDEX imports_active_month_key
    ON imports (import_source_id, payment_month)
    WHERE canceled_at IS NULL;

CREATE TABLE entries (
    id bigint GENERATED ALWAYS AS IDENTITY,
    entry_type varchar(10) NOT NULL,
    used_on date NOT NULL,
    paid_on date NOT NULL,
    amount integer NOT NULL,
    shop_name varchar(200),
    payment_method varchar(10),
    category_id bigint NOT NULL,
    note varchar(500),
    import_id bigint,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT entries_pkey PRIMARY KEY (id),
    CONSTRAINT entries_category_fkey
        FOREIGN KEY (category_id, entry_type) REFERENCES categories (id, entry_type),
    CONSTRAINT entries_import_fkey
        FOREIGN KEY (import_id) REFERENCES imports (id),
    CONSTRAINT entries_manual_amount_check CHECK (import_id IS NOT NULL OR amount >= 1),
    CONSTRAINT entries_manual_date_check CHECK (import_id IS NOT NULL OR paid_on = used_on),
    CONSTRAINT entries_manual_payment_method_check
        CHECK ((import_id IS NULL AND entry_type = 'EXPENSE') = (payment_method IS NOT NULL)),
    CONSTRAINT entries_imported_type_check CHECK (import_id IS NULL OR entry_type = 'EXPENSE'),
    CONSTRAINT entries_payment_method_check CHECK (payment_method IN ('CASH', 'TRANSFER', 'OTHER')),
    CONSTRAINT entries_shop_name_check CHECK (shop_name <> ''),
    CONSTRAINT entries_note_check CHECK (note <> '')
);

CREATE INDEX entries_used_on_idx
    ON entries (used_on)
    WHERE deleted_at IS NULL;

CREATE INDEX entries_paid_on_idx
    ON entries (paid_on)
    WHERE deleted_at IS NULL;

CREATE INDEX entries_import_idx
    ON entries (import_id);
