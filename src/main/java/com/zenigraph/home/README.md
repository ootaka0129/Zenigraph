# home（ホーム）

[← ソースコードの説明に戻る](../../../../../README.md)

アプリを開いたときに、最初に表示するホームの画面を扱います。

今は雛形で、データベースにつながっていることだけを表示します。収入と支出の集計とグラフは、これから作ります。

## まず読むファイル

[HomeController.java](HomeController.java) に、画面を表示するまでの処理がすべてあります。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [HomeController.java](HomeController.java) | <http://localhost:8080> を開いたときの要求を受け取り、ホームの画面を表示する（Controller） |
| [DatabaseMapper.java](DatabaseMapper.java) | つながっているデータベースのバージョンを調べるSQLの呼び出し口（Mapper）。接続できていることを画面に出すために使う |

ControllerとMapperを分けているのは、画面の表示とSQLを、別の場所で読めるようにするためです。

## 一緒に使うファイル

| SQL、画面、テスト | 役割 |
|---|---|
| [DatabaseMapper.xml](../../../../resources/mapper/DatabaseMapper.xml) | `DatabaseMapper` から実行されるSQL |
| [home.html](../../../../resources/templates/home.html) | ホームの画面 |
| [HomeControllerTest.java](../../../../../test/java/com/zenigraph/home/HomeControllerTest.java) | ホームが表示されることと、テストがテスト専用のデータベースにつながっていることを確かめる |

このフォルダだけのJavaScriptはありません。画面の枠は [common](../common/README.md) にあります。

## 処理の流れ

1. `HomeController` の `home` が、`DatabaseMapper` でデータベースのバージョンを調べる
2. `home.html` に渡して表示する

先に調べるのは、調べた結果を画面に入れて表示するためです。

## 設計書

これから作る内容です。今の画面には、まだ反映されていません。

- [ホームと集計](../../../../../../doc/03_detailed_design/05_summary.md)（詳細設計）
- [ホームと集計の確認項目](../../../../../../doc/04_test/05_summary.md)
