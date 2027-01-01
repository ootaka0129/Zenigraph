# テーブル設計

[← 基本設計に戻る](README.md)

- 作成日: 2027-01-02
- 状態: 見直し中（[#17](https://github.com/ootaka0129/Zenigraph/issues/17)、[設計の課題一覧](04_design_issues.md)）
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

## 2. 関連

```mermaid
erDiagram
    categories ||--o{ entries : "分類する"
    categories ||--o{ shop_categories : "割り当てる"
    import_sources ||--o{ import_exclusions : "条件を持つ"
    import_sources ||--o{ imports : "取り込む"
    imports |o--o{ entries : "含む"
```

## 3. 項目

各テーブルの `id` は自動で採番する。「空」はNULLを表す。

店名と備考は、手入力でもCSVでも、前後の空白（全角を含む）を除いてから保存する。空になった場合はNULLとする。全角と半角の違いはそろえない（D-07）。

### entries（明細）

| 項目 | 型 | 空 | 内容 |
|---|---|---|---|
| `id` | bigint | 不可 | 主キー |
| `entry_type` | varchar | 不可 | `INCOME`（収入）、`EXPENSE`（支出） |
| `used_on` | date | 不可 | 利用日 |
| `paid_on` | date | 不可 | 支払日。手入力では利用日と同じ |
| `amount` | integer | 不可 | 金額（円）。手入力は1以上。CSVの値引きなどはマイナス |
| `shop_name` | varchar | 可 | 店名。収入では収入元 |
| `payment_method` | varchar | 可 | `CASH`（現金）、`TRANSFER`（口座振替・振込）、`OTHER`（その他）。手入力の支出だけに入る |
| `category_id` | bigint | 不可 | カテゴリ |
| `note` | varchar | 可 | 備考 |
| `import_id` | bigint | 可 | 取り込み。空の場合は手入力 |
| `deleted_at` | timestamptz | 可 | 削除または取り消した日時。空の場合は有効 |
| `created_at`、`updated_at` | timestamptz | 不可 | 登録日時、更新日時 |

### categories（カテゴリ）

| 項目 | 型 | 空 | 内容 |
|---|---|---|---|
| `id` | bigint | 不可 | 主キー |
| `entry_type` | varchar | 不可 | 収入用か支出用か |
| `name` | varchar | 不可 | 名前。同じ区分の中で重複できない |
| `sort_order` | integer | 不可 | 表示順 |
| `uncategorized` | boolean | 不可 | 「未分類」を表す。支出用の1件だけtrueにする |

初期カテゴリ（要件定義書）は、Flywayで登録する。

### shop_categories（店名とカテゴリの記録）

| 項目 | 型 | 空 | 内容 |
|---|---|---|---|
| `shop_name` | varchar | 不可 | 主キー。店名 |
| `category_id` | bigint | 不可 | 最後に利用者が変更した支出のカテゴリ |

### import_sources（取り込み元）

| 項目 | 型 | 空 | 内容 |
|---|---|---|---|
| `id` | bigint | 不可 | 主キー |
| `name` | varchar | 不可 | 取り込み元の名前。重複できない |
| `charset` | varchar | 不可 | `UTF-8`、`Shift_JIS` |
| `skip_head_rows` | integer | 不可 | 先頭から読み飛ばす行数（見出しの行は含まない） |
| `has_header_row` | boolean | 不可 | 明細の直前に見出しの行があるか |
| `skip_tail_rows` | integer | 不可 | 末尾から読み飛ばす行数（合計の行は含まない） |
| `has_total_row` | boolean | 不可 | ファイルの最後の行が合計か。trueの場合は検算する |
| `date_column` | integer | 不可 | 利用日の列の番号 |
| `amount_column` | integer | 不可 | 金額の列の番号 |
| `shop_column` | integer | 不可 | 店名の列の番号 |
| `date_format` | varchar | 不可 | 日付の形式 |
| `expense_sign` | varchar | 不可 | 支出が `PLUS` か `MINUS` か |
| `closing_day` | integer | 可 | 締め日（1〜31）。31は月末。空の場合は締め日なし |
| `payment_month_offset` | integer | 可 | 締め日の月から何か月後に支払うか。0は当月 |
| `payment_day` | integer | 可 | 支払日（1〜31）。31は月末 |

### import_exclusions（除外条件）

| 項目 | 型 | 空 | 内容 |
|---|---|---|---|
| `id` | bigint | 不可 | 主キー |
| `import_source_id` | bigint | 不可 | 取り込み元 |
| `keyword` | varchar | 不可 | 店名にこの文字を含む行を取り込まない |

### imports（取り込み）

| 項目 | 型 | 空 | 内容 |
|---|---|---|---|
| `id` | bigint | 不可 | 主キー |
| `import_source_id` | bigint | 不可 | 取り込み元 |
| `payment_month` | date | 不可 | 登録時に確定した支払月。その月の1日で保存する |
| `imported_at` | timestamptz | 不可 | 取り込んだ日時 |
| `canceled_at` | timestamptz | 可 | 取り消した日時。空の場合は有効 |

CSVファイルの中身、ファイル名、契約者の情報は保存しない。

## 4. データベースで守る決まり

| 決まり | 方法 | 要件 |
|---|---|---|
| 同じ月のCSVを二重に取り込めない | `imports` の `import_source_id` と `payment_month` に、`canceled_at` が空の行だけを対象とする部分一意インデックスを作る | F-11 |
| 支払月は月の1日で保存する | `EXTRACT(DAY FROM payment_month) = 1` | F-11 |
| 手入力の金額は1円以上 | `import_id IS NOT NULL OR amount >= 1` | F-01 |
| 手入力の支出だけが支払方法を持つ | `(import_id IS NULL AND entry_type = 'EXPENSE') = (payment_method IS NOT NULL)` | F-01 |
| 手入力は利用日と支払日が同じ | `import_id IS NOT NULL OR paid_on = used_on` | F-13 |
| CSVの明細は支出だけ | `import_id IS NULL OR entry_type = 'EXPENSE'` | F-08 |
| 店名を空文字にしない | `shop_name <> ''` | F-12 |
| 明細とカテゴリの区分が一致する | `categories` の `id` と `entry_type` の組を一意にし、明細から組で参照する | F-01 |
| カテゴリ名は区分ごとに重複しない | `entry_type` と `name` の組を一意にする | F-07 |
| 「未分類」は支出用の1件だけ | `NOT uncategorized OR entry_type = 'EXPENSE'` と、`uncategorized` がtrueの行だけを対象とする部分一意インデックス | F-10 |
| 締め日、支払月、支払日は、すべて入力するか、すべて空にする | `num_nonnulls(closing_day, payment_month_offset, payment_day) IN (0, 3)` | F-13 |
| 除外条件を空文字にしない | `keyword <> ''`（空文字はすべての明細に一致するため） | F-08 |
| 決めた値と範囲だけを保存する | 区分、支払方法、文字コード、支出の符号は決めた値だけ。締め日と支払日は1〜31、列の番号は1以上、行数と支払月の差は0以上 | F-08、F-13 |

CHECK制約は、判定の結果がNULLの場合は通してしまう。そのため、空にできる項目は `IS NULL` や `IS NOT NULL` を使って判定する。

CSVから取り込んだ明細の変更や削除を禁止する決まり（F-03）と、重複入力の確認（F-12）は、アプリの処理で守る。

## 5. 主な処理

- **削除**: 手入力の明細の `deleted_at` に日時を入れる。CSVの明細は対象にしない
- **取り消し**: `imports` の `canceled_at` と、含まれるすべての明細の `deleted_at` に、1つのトランザクションで日時を入れる
- **一覧と集計**: `deleted_at` が空の明細だけを対象にする。支払いベースは `paid_on`、利用ベースは `used_on` の月で集計する
- **取り込みの履歴（S-06）**: 件数と合計は、取り消した取り込みでも表示するため、`deleted_at` に関係なく `import_id` ごとに集計する
- **確認画面（S-05）から登録まで**: 読み取った明細だけを、サーバーのメモリ（セッション）に置く。契約者の情報など読み飛ばした行は含めない。登録、やり直し、時間切れのときに破棄する。アップロードしたCSVは、ディスクに書き出さない
- **店名とカテゴリの記録（F-10）**: 支出の明細を編集してカテゴリを変更し、店名がある場合だけ、明細の更新と同じトランザクションで記録する。取り込みの確認画面（S-05）で変更した場合は、明細の登録と同じトランザクションで記録する。新しく手入力したときは記録しない
- **店名の候補（F-14）**: `deleted_at` が空の `entries` から、同じ区分（収入または支出）の店名を、重複とNULLを除いて取得する。専用のテーブルは作らない
- **CSVの明細の区分**: すべて支出として登録する。値引きなどはマイナスの支出とする

## 6. 未決事項

| 番号 | 内容 | 対応 |
|---|---|---|
| D-05 | 締め日のない取り込み元で、`payment_month` をどう決めるか | 要件定義書のQ-06の確認後に決める。それまでは、締め日のない取り込み元のCSVを取り込めないようにする |

## 7. 決めたこと

| 番号 | 内容 |
|---|---|
| D-04 | 取り込み元を削除する機能は、最初のリリースでは作らない |
| D-07 | 店名は前後の空白だけを除いて保存する |
| D-08 | 登録日時と更新日時は明細だけに持たせる。後から復元できず、調査に使えるため |
