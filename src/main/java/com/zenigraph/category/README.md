# category（カテゴリ）

[← ソースコードの説明に戻る](../../../../../README.md)

明細を「食費」や「給与」などに分けるカテゴリを扱います。次のことができます。

- カテゴリを、支出と収入に分けて取り出す
- 店名とカテゴリの組み合わせを記録する。次のCSVの取り込み（これから作る機能）で、同じ店名の明細にカテゴリを割り当てるために使う

このフォルダだけの画面はなく、[entry](../entry/README.md) から使われます。

## まず読むファイル

[CategoryService.java](CategoryService.java) に、ほかの機能から使える処理がまとまっています。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [CategoryService.java](CategoryService.java) | ほかの機能がカテゴリを使うときの入り口（Service）。一覧の取り出し、存在の確認、店名とカテゴリの記録をする |
| [CategoryMapper.java](CategoryMapper.java) | カテゴリと、店名とカテゴリの記録を読み書きするSQLの呼び出し口（Mapper）。SQLの本体は `CategoryMapper.xml` にある |
| [Category.java](Category.java) | データベースから取り出したカテゴリ1件分の値。画面のカテゴリのボタンや、絞り込みの選択肢になる |
| [EntryType.java](EntryType.java) | 支出か収入かの選択肢（区分）。カテゴリと明細の両方で使う |

### ファイルを分けている理由

- **明細とフォルダを分ける**: カテゴリは、明細のほかに、これから作るCSVの取り込みとホームでも使うためです。
- **`EntryType` がここにある**: `entry` に置くと、カテゴリから明細を使うことになります。フォルダどうしが互いに使い合うと、片方だけを直したりテストしたりできなくなるため、使う向きを `entry` から `category` への一方だけにしています。

## 一緒に使うファイル

| SQLとテスト | 役割 |
|---|---|
| [CategoryMapper.xml](../../../../resources/mapper/CategoryMapper.xml) | `CategoryMapper` から実行されるSQL |
| [V2__insert_initial_categories.sql](../../../../resources/db/migration/V2__insert_initial_categories.sql) | はじめから使えるカテゴリを登録するSQL。アプリの起動時に、まだ実行していなければ1回だけ実行される |
| [SchemaTest.java](../../../../../test/java/com/zenigraph/category/SchemaTest.java) | はじめのカテゴリと、すべてのテーブルと制約が設計どおりに作られることを確かめる |

店名とカテゴリの記録は、明細の編集と一緒に [EntryEditTest.java](../../../../../test/java/com/zenigraph/entry/EntryEditTest.java) で確かめています。画面とJavaScriptはありません。

## 処理の流れ

### カテゴリの選択肢を出す

1. `EntryController` が `CategoryService` の `findAllByType` を呼ぶ
2. `CategoryMapper` が、すべてのカテゴリを表示順に取り出す
3. `CategoryService` が支出と収入に分けて返し、明細の画面がボタンや選択肢にする

支出と収入に分けるのは、画面で、選んだ区分のカテゴリだけを表示するためです。

### 店名とカテゴリを記録する

1. 明細の編集で支出のカテゴリが変わると、`EntryService` が `recordShopCategory` を呼ぶ
2. `CategoryMapper` が保存する。同じ店名の記録があれば、新しいカテゴリに置き換える

置き換えるのは、最後に選んだカテゴリを、次の取り込みで使う決まりのためです。

## 設計書

- [明細の登録と一覧](../../../../../../doc/03_detailed_design/02_entries.md)（詳細設計）の1章「クラス」と、4章「店名とカテゴリの記録」
- [明細の登録と一覧の確認項目](../../../../../../doc/04_test/02_entries.md)
- [テーブル設計](../../../../../../doc/02_basic_design/03_tables.md)
