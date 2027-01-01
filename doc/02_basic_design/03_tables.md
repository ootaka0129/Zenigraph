# テーブル設計

[← 基本設計に戻る](README.md)

- 作成日: 2027-01-02
- 状態: 確定（7章の未決事項を除く。[#17](https://github.com/ootaka0129/Zenigraph/issues/17)、[設計の課題一覧](05_design_issues.md)）
- 関連Issue: [#9](https://github.com/ootaka0129/Zenigraph/issues/9)
- 関連資料: [要件定義書](../01_requirements/01_requirements.md)、[画面設計](02_screens.md)

## 1. テーブルの一覧

| テーブル | 名前 | 内容 |
|---|---|---|
| `entries` | 明細 | 手入力とCSVの明細をまとめて保存する |
| `categories` | カテゴリ | 収入と支出のカテゴリ |
| `shop_categories` | 店名とカテゴリの記録 | 利用者が直したカテゴリを店名ごとに覚える（F-10） |
| `import_sources` | 取り込み元 | CSVの読み取り方、締め日、支払日の設定 |
| `import_exclusions` | 除外条件 | 取り込まない行の条件（チャージなど） |
| `imports` | 取り込み | 取り込んだCSVの履歴。取り消しの単位になる |

## 2. ER図

```mermaid
erDiagram
    categories ||--o{ entries : "分類する"
    categories ||--o{ shop_categories : "割り当てる"
    import_sources ||--o{ import_exclusions : "条件を持つ"
    import_sources ||--o{ imports : "取り込む"
    imports |o--o{ entries : "含む"

    categories {
        bigint id PK
        varchar entry_type
        varchar name
        integer sort_order
        boolean uncategorized
    }
    shop_categories {
        varchar shop_name PK
        varchar entry_type FK
        bigint category_id FK
    }
    import_sources {
        bigint id PK
        varchar name UK
        varchar charset
        integer skip_head_rows
        boolean has_header_row
        integer skip_tail_rows
        boolean has_total_row
        integer date_column
        integer amount_column
        integer shop_column
        varchar expense_sign
        integer closing_day
        integer payment_month_offset
        integer payment_day
    }
    import_exclusions {
        bigint id PK
        bigint import_source_id FK
        varchar keyword
    }
    imports {
        bigint id PK
        bigint import_source_id FK
        date payment_month
        timestamptz imported_at
        timestamptz canceled_at
    }
    entries {
        bigint id PK
        varchar entry_type FK
        date used_on
        date paid_on
        integer amount
        varchar shop_name
        varchar payment_method
        bigint category_id FK
        varchar note
        bigint import_id FK
        timestamptz deleted_at
        timestamptz created_at
        timestamptz updated_at
    }
```

## 3. 項目

各テーブルの `id` は自動で採番する（`GENERATED ALWAYS AS IDENTITY`）。「空」はNULLを表す。`varchar` のかっこの中は、文字数の上限を表す（K-10）。

店名、備考、カテゴリ名、取り込み元の名前、除外条件は、手入力でもCSVでも、前後の空白（全角とノーブレークスペースを含む）を除いてから保存する。店名と備考は、空になった場合にNULLとする。全角と半角の違いはそろえない（D-07）。

### entries（明細）

| 項目 | 型 | 空 | 初期値 | 内容 |
|---|---|---|---|---|
| `id` | bigint | 不可 | 自動採番 | 主キー |
| `entry_type` | varchar(10) | 不可 | なし | `INCOME`（収入）、`EXPENSE`（支出） |
| `used_on` | date | 不可 | なし | 利用日 |
| `paid_on` | date | 不可 | なし | 支払日。手入力では利用日と同じ |
| `amount` | integer | 不可 | なし | 金額（円）。手入力は1以上。CSVの値引きなどはマイナス |
| `shop_name` | varchar(200) | 可 | なし | 店名。収入では収入元 |
| `payment_method` | varchar(10) | 可 | なし | `CASH`（現金）、`TRANSFER`（口座振替・振込）、`OTHER`（その他）。手入力の支出だけに入る |
| `category_id` | bigint | 不可 | なし | カテゴリ |
| `note` | varchar(500) | 可 | なし | 備考 |
| `import_id` | bigint | 可 | なし | 取り込み。空の場合は手入力 |
| `deleted_at` | timestamptz | 可 | なし | 削除または取り消した日時。空の場合は有効 |
| `created_at` | timestamptz | 不可 | `now()` | 登録日時 |
| `updated_at` | timestamptz | 不可 | `now()` | 更新日時。明細を変更、削除、取り消しするSQLで、必ず `now()` を入れる（K-14） |

### categories（カテゴリ）

| 項目 | 型 | 空 | 初期値 | 内容 |
|---|---|---|---|---|
| `id` | bigint | 不可 | 自動採番 | 主キー |
| `entry_type` | varchar(10) | 不可 | なし | 収入用か支出用か |
| `name` | varchar(50) | 不可 | なし | 名前。同じ区分の中で重複できない |
| `sort_order` | integer | 不可 | なし | 表示順 |
| `uncategorized` | boolean | 不可 | `false` | 「未分類」を表す。支出用の1件だけtrueにする |

初期カテゴリ（要件定義書）は、Flywayで登録する。

### shop_categories（店名とカテゴリの記録）

| 項目 | 型 | 空 | 初期値 | 内容 |
|---|---|---|---|---|
| `shop_name` | varchar(200) | 不可 | なし | 主キー。店名 |
| `entry_type` | varchar(10) | 不可 | `'EXPENSE'` | 常に `EXPENSE`。収入のカテゴリを記録できないようにするための項目（K-15） |
| `category_id` | bigint | 不可 | なし | 最後に利用者が変更した支出のカテゴリ |

### import_sources（取り込み元）

| 項目 | 型 | 空 | 初期値 | 内容 |
|---|---|---|---|---|
| `id` | bigint | 不可 | 自動採番 | 主キー |
| `name` | varchar(50) | 不可 | なし | 取り込み元の名前。重複できない。変更すると、過去の明細の表示も新しい名前になる（K-39） |
| `charset` | varchar(20) | 不可 | なし | `UTF-8`、`Shift_JIS`。`Shift_JIS` は、「㈱」「髙」なども読めるよう、Javaの `windows-31j` で読み取る |
| `skip_head_rows` | integer | 不可 | なし | 先頭から読み飛ばす行数（見出しの行は含まない） |
| `has_header_row` | boolean | 不可 | なし | 明細の直前に見出しの行があるか |
| `skip_tail_rows` | integer | 不可 | なし | 末尾から読み飛ばす行数（合計の行は含まない） |
| `has_total_row` | boolean | 不可 | なし | 末尾を読み飛ばした後の、最後の行が合計か。trueの場合は検算する |
| `date_column` | integer | 不可 | なし | 利用日の列の番号 |
| `amount_column` | integer | 不可 | なし | 金額の列の番号 |
| `shop_column` | integer | 不可 | なし | 店名の列の番号 |
| `expense_sign` | varchar(10) | 不可 | なし | CSVの支出が `PLUS` か `MINUS` か。`MINUS` の場合は符号を反転し、支出を必ずプラスで保存する。合計の行も反転してから比べる |
| `closing_day` | integer | 可 | なし | 締め日（1〜31）。31は月末。空の場合は締め日なし |
| `payment_month_offset` | integer | 可 | なし | 締め日の月から何か月後に支払うか（0〜12）。0は当月 |
| `payment_day` | integer | 可 | なし | 支払日（1〜31）。31は月末 |

### import_exclusions（除外条件）

| 項目 | 型 | 空 | 初期値 | 内容 |
|---|---|---|---|---|
| `id` | bigint | 不可 | 自動採番 | 主キー |
| `import_source_id` | bigint | 不可 | なし | 取り込み元 |
| `keyword` | varchar(100) | 不可 | なし | 店名にこの文字を含む行を取り込まない |

### imports（取り込み）

| 項目 | 型 | 空 | 初期値 | 内容 |
|---|---|---|---|---|
| `id` | bigint | 不可 | 自動採番 | 主キー |
| `import_source_id` | bigint | 不可 | なし | 取り込み元 |
| `payment_month` | date | 不可 | なし | 登録時に確定した支払月。その月の1日で保存する |
| `imported_at` | timestamptz | 不可 | `now()` | 取り込んだ日時 |
| `canceled_at` | timestamptz | 可 | なし | 取り消した日時。空の場合は有効 |

CSVファイルの中身、ファイル名、契約者の情報は保存しない。

## 4. データベースで守る決まり

### 名前の付け方

制約とインデックスには、すべて「テーブル名_内容_種類」の名前を明示する（K-12）。種類は次のとおり。

| 種類 | 意味 |
|---|---|
| `pkey` | 主キー |
| `fkey` | 外部キー |
| `key` | 一意（部分一意インデックスを含む） |
| `check` | CHECK制約 |
| `idx` | 検索用のインデックス |

主キーは `テーブル名_pkey` とし、下の表では省略する。

### 一意

| 名前 | 対象 | 目的 |
|---|---|---|
| `categories_entry_type_name_key` | `entry_type`、`name` | カテゴリ名を区分ごとに重複させない（F-07） |
| `categories_id_entry_type_key` | `id`、`entry_type` | 区分との組で参照できるようにする |
| `categories_uncategorized_key` | `uncategorized`（trueの行だけ） | 「未分類」を1件だけにする（F-10） |
| `import_sources_name_key` | `name` | 取り込み元の名前を重複させない |
| `import_exclusions_source_keyword_key` | `import_source_id`、`keyword` | 同じ除外条件を重複させない |
| `imports_active_month_key` | `import_source_id`、`payment_month`（`canceled_at` が空の行だけ） | 同じ月のCSVを二重に取り込めないようにする（F-11） |

### 外部キー

参照されている行は削除できないようにする（`ON DELETE NO ACTION`。K-13）。

| 名前 | 項目 | 参照先 |
|---|---|---|
| `entries_category_fkey` | `category_id`、`entry_type` | `categories`（`id`、`entry_type`） |
| `entries_import_fkey` | `import_id` | `imports`（`id`） |
| `shop_categories_category_fkey` | `category_id`、`entry_type` | `categories`（`id`、`entry_type`） |
| `import_exclusions_source_fkey` | `import_source_id` | `import_sources`（`id`） |
| `imports_source_fkey` | `import_source_id` | `import_sources`（`id`） |

カテゴリを区分との組で参照することで、明細とカテゴリの区分を必ず一致させる（F-01）。

### CHECK制約

| 名前 | 条件 | 目的 |
|---|---|---|
| `entries_manual_amount_check` | `import_id IS NOT NULL OR amount >= 1` | 手入力の金額は1円以上（F-01） |
| `entries_manual_date_check` | `import_id IS NOT NULL OR paid_on = used_on` | 手入力は利用日と支払日が同じ（F-13） |
| `entries_manual_payment_method_check` | `(import_id IS NULL AND entry_type = 'EXPENSE') = (payment_method IS NOT NULL)` | 手入力の支出だけが支払方法を持つ（F-01） |
| `entries_imported_type_check` | `import_id IS NULL OR entry_type = 'EXPENSE'` | CSVの明細は支出だけ（F-08） |
| `entries_payment_method_check` | `payment_method IN ('CASH', 'TRANSFER', 'OTHER')` | 決めた値だけ |
| `entries_shop_name_check` | `shop_name <> ''` | 空文字にしない（F-12） |
| `entries_note_check` | `note <> ''` | 空文字にしない（F-12） |
| `categories_entry_type_check` | `entry_type IN ('INCOME', 'EXPENSE')` | 決めた値だけ。明細の区分も、外部キーによってこの2つに限られる |
| `categories_name_check` | `name <> ''` | 空文字にしない |
| `categories_uncategorized_type_check` | `NOT uncategorized OR entry_type = 'EXPENSE'` | 「未分類」は支出用だけ（F-10） |
| `shop_categories_shop_name_check` | `shop_name <> ''` | 空文字にしない |
| `shop_categories_entry_type_check` | `entry_type = 'EXPENSE'` | 支出のカテゴリだけを記録する（F-10） |
| `import_sources_name_check` | `name <> ''` | 空文字にしない |
| `import_sources_charset_check` | `charset IN ('UTF-8', 'Shift_JIS')` | 決めた値だけ（F-08） |
| `import_sources_rows_check` | `skip_head_rows >= 0 AND skip_tail_rows >= 0` | 行数は0以上 |
| `import_sources_columns_check` | `date_column >= 1 AND amount_column >= 1 AND shop_column >= 1` | 列の番号は1以上 |
| `import_sources_distinct_columns_check` | `date_column <> amount_column AND date_column <> shop_column AND amount_column <> shop_column` | 日付、金額、店名に同じ列を指定できないようにする |
| `import_sources_expense_sign_check` | `expense_sign IN ('PLUS', 'MINUS')` | 決めた値だけ（F-08） |
| `import_sources_closing_day_check` | `closing_day BETWEEN 1 AND 31` | 締め日の範囲（F-13） |
| `import_sources_payment_month_offset_check` | `payment_month_offset BETWEEN 0 AND 12` | 打ち間違いで、遠い未来の支払月になるのを防ぐ（K-40） |
| `import_sources_payment_order_check` | `payment_month_offset > 0 OR payment_day >= closing_day` | 当月払いの場合に、支払日が締め日より前になるのを防ぐ（F-13） |
| `import_sources_payment_day_check` | `payment_day BETWEEN 1 AND 31` | 支払日の範囲（F-13） |
| `import_sources_closing_set_check` | `num_nonnulls(closing_day, payment_month_offset, payment_day) IN (0, 3)` | 3つとも入力するか、3つとも空にする（F-13） |
| `import_exclusions_keyword_check` | `keyword <> ''` | 空文字はすべての明細に一致するため（F-08） |
| `imports_payment_month_check` | `EXTRACT(DAY FROM payment_month) = 1` | 支払月は月の1日で保存する（F-11） |

### 検索用のインデックス

| 名前 | 対象 | 使う処理 |
|---|---|---|
| `entries_used_on_idx` | `used_on`（`deleted_at` が空の行だけ） | 利用ベースの一覧と集計、重複の確認（F-12） |
| `entries_paid_on_idx` | `paid_on`（`deleted_at` が空の行だけ） | 支払いベースの一覧と集計 |
| `entries_import_idx` | `import_id` | 取り込みの取り消しと履歴 |

明細は多くても年に数千件と見込むため、店名やカテゴリの検索用のインデックスは作らない。遅くなったときに追加する。

### 補足

CHECK制約は、判定の結果がNULLの場合は通してしまう。そのため、空にできる項目は `IS NULL` や `IS NOT NULL` を使って判定する。

次の決まりはデータベースでは守れないため、アプリの処理で守る。

- CSVから取り込んだ明細の変更や削除の禁止（F-03）
- 重複入力の確認（F-12）
- 締め日のある取り込み元で、明細の支払日が取り込みの支払月に含まれること（F-13）
- 手入力の店名、すべての明細の備考、取り込み元の名前に、長い数字を入れないこと（F-01）
- 「未分類」のカテゴリが必ず1件あること（F-10）

## 5. 主な処理

- **削除**: 手入力の明細の `deleted_at` に日時を入れる。CSVの明細と、削除済みの明細は対象にしない
- **取り消し**: `imports` の `canceled_at` と、含まれるすべての明細の `deleted_at` に、1つのトランザクションで日時を入れる。取り消し済みの取り込みは対象にしない
- **編集**: `deleted_at` が空の明細だけを対象にする。編集、削除、取り消しの対象がない場合は404とし、店名とカテゴリの記録も行わない
- **重複入力の確認（F-12）**: 店名は `IS NOT DISTINCT FROM` で比べ、両方ともNULLの場合も同じとみなす。続けて押したときの二重登録は画面で防ぎ（K-22）、データベースでは防がない
- **一覧と集計**: `deleted_at` が空の明細だけを対象にする。支払いベースは `paid_on`、利用ベースは `used_on` の月で集計する
- **取り込みの履歴（S-06）**: 件数と合計は、取り消した取り込みでも表示するため、`deleted_at` に関係なく `import_id` ごとに集計する
- **確認画面（S-05）から登録まで**: 読み取った明細と、除外した行の件数や合計など確認に必要な値だけを、サーバーのメモリ（セッション）に置く。契約者の情報など読み飛ばした行は含めない。登録の完了、やり直し、時間切れのときに破棄し、登録に失敗したときは残す。確認ごとに推測できない識別子を発行し、登録のときに一致しなければ登録しない（2つのタブで開いたときに、別のCSVを登録しないため）。読み取りに使った設定の値も一緒に持ち、登録でも同じ値を使う。アップロードしたCSVは、ディスクに書き出さない
- **CSVの読み取り**: 次の順に行う。行番号は、空行も含めてファイルの先頭から数える
  1. 末尾の空行を除く
  2. 先頭の `skip_head_rows` 行と見出しの行、末尾の `skip_tail_rows` 行を除く
  3. `has_total_row` がtrueなら、残った最後の行を合計とする
  4. 店名が除外条件に一致する行を除く。合計の行がある場合は、除く行の金額も読み取って検算に使う
  5. 残った行を明細として読み取る。途中の空行は読み飛ばす（K-28）。日付は、`2030/4/1`、`2030-4-1`、`20300401`、`2030年4月1日` の4つの形式を自動で判別して `date` 型にそろえ、元の文字列は保存しない（K-46）。月と日は、1桁でも2桁でもよい（区切りのない形式を除く）。存在しない日付と、2000年〜2099年の範囲にない日付は、読み取れない行とする。1件もなければ、知らせて中止する
- **CSVの登録**: `imports`、選んだすべての明細、店名とカテゴリの記録を、1つのトランザクションで登録する
  - 直前に、手入力との重なりをもう一度確認する。確認画面に表示した重なりと違っていれば（増えた、減った、相手が変わった）、登録せずに表示し直す
  - `imports_active_month_key` に違反した場合は、「取り込み済み」と表示する
  - 登録する明細が1件もない場合は、登録できないようにする
- **手入力との重なり（F-11）**: `deleted_at` が空の手入力の支出のうち、`used_on` と `amount` が同じものを探す
- **CSV同士の重なり（F-11）**: 同じ取り込み元の `deleted_at` が空の明細に、`used_on`、`amount`、`shop_name` が同じものがあれば、件数を表示する。登録は止めない
- **取り込みの状況（S-01）**: 取り込み元ごとに、`canceled_at` が空の `payment_month` の最大値を表示する
- **店名とカテゴリの記録（F-10）**: 支出の明細を編集してカテゴリを変更し、店名がある場合だけ、明細の更新と同じトランザクションで記録する。取り込みの確認画面（S-05）で変更した場合は、利用者が変更し、実際に登録する明細の店名だけを記録する。記録済みの店名は上書きする。新しく手入力したときは記録しない
- **店名の候補（F-14）**: `deleted_at` が空の `entries` から、同じ区分（収入または支出）の店名を、重複とNULLを除いて取得する。専用のテーブルは作らない
- **CSVの明細の区分**: すべて支出として登録する。値引きなどはマイナスの支出とする
- **合計**: 明細の金額は `integer`、合計は `bigint` で扱う（K-16）。PostgreSQLの `SUM` は、`integer` の合計を `bigint` で返す
- **文字数の確認**: 上限を超える入力は、保存する前にアプリで確認して知らせる。CSVの店名が上限を超える場合と、金額が `integer` の範囲を超える場合は、読み取れない行として扱う

## 6. テーブルの作成と変更

- FlywayのSQLを `src/main/resources/db/migration/` に置き、アプリの起動時に適用する
- 最初のファイルは次の2つとする
  - `V1__create_tables.sql`: 6つのテーブル、制約、インデックス
  - `V2__insert_initial_categories.sql`: 初期カテゴリ
- 適用済みのファイルは書き換えず、次の番号のファイルを追加する
- 先にこの設計書を直し、テスト用のデータベースで適用と制約を確認してから、家計のデータベースに適用する
- バックアップ機能がないため、項目の削除や型の変更など、データが失われる変更は、影響を確認してから行う

## 7. 未決事項

| 番号 | 内容 | 対応 |
|---|---|---|
| D-05 | 締め日のない取り込み元で、`payment_month` をどう決めるか | 要件定義書のQ-06の確認後に決める。それまでは、締め日のない取り込み元は設定の保存だけできるようにし、CSVを取り込めないようにする |

## 8. 決めたこと

| 番号 | 内容 |
|---|---|
| D-04 | 取り込み元を削除する機能は、最初のリリースでは作らない |
| D-07 | 店名は前後の空白だけを除いて保存する |
| D-08 | 登録日時と更新日時は明細だけに持たせる。後から復元できず、調査に使えるため |
| K-10〜K-17 | 文字数の上限、インデックス、名前の付け方など。[設計の課題一覧](05_design_issues.md)の3章のとおり |
| K-37〜K-40 | 取り込みの確認で決めたこと。[設計の課題一覧](05_design_issues.md)の6章のとおり |
| K-46 | CSVの日付の形式は自動で判別し、取り込み元の設定には持たせない |
