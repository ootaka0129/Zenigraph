# source（取り込み元の設定）

[← ソースコードの説明に戻る](../../../../../README.md)

CSVの発行元（カードやサービス）ごとの読み取り方を、取り込み元として登録します。特定のサービスに限らず、形式の異なるCSVを取り込めるようにするためです。次のことができます。

- 列の番号、文字コード、読み飛ばす行数など、CSVの読み取り方を決める
- 締め日と支払日を決める。利用日から、支払う日を計算するために使う
- 取り込まない行の条件（除外条件。チャージなど）を決める
- 手元のCSVの中身を画面で見ながら、設定が合っているかを確かめる

ここで登録した設定を、CSVの取り込み（[csvimport](../csvimport/README.md)）で使います。

## まず読むファイル

[SourceController.java](SourceController.java) を上から読むと、画面の操作ごとに何が起きるかが分かります。詳しい処理は、そこから呼ばれる [SourceService.java](SourceService.java)、[SourceMapper.java](SourceMapper.java) の順にたどります。

CSVの中身の表示だけは、サーバーではなくブラウザの中で動きます。[source-form.js](../../../../resources/static/js/source-form.js) を読んでください。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [SourceController.java](SourceController.java) | 一覧、登録、編集の画面の要求を最初に受け取る（Controller）。処理を `SourceService` に任せ、次に表示する画面か移動先を決める |
| [SourceService.java](SourceService.java) | 取り込み元の処理の中心（Service）。名前や列の番号の重なりなどを確認し、取り込み元と除外条件を一緒に保存する |
| [SourceMapper.java](SourceMapper.java) | 取り込み元と除外条件のテーブルを読み書きするSQLの呼び出し口（Mapper）。SQLの本体は `SourceMapper.xml` にある |
| [ImportSource.java](ImportSource.java) | データベースから取り出した取り込み元1件分の値 |
| [SourceForm.java](SourceForm.java) | 設定の画面から送られた値を入れる。必須や文字数など、1項目だけで分かる決まりと、画面の初期値もここに書く |
| [PaymentSchedule.java](PaymentSchedule.java) | 締め日、支払月、支払日の組。利用日から、支払う月と日を計算する。計算は、CSVの取り込みで使う |
| [ExpenseSign.java](ExpenseSign.java) | CSVの支出が、プラスとマイナスのどちらで書かれているかの選択肢 |

### ファイルを分けている理由

- **`PaymentSchedule` が独立している**: 3つの値は、そろっているか、1つもないかのどちらかです。1つにまとめると、締め日のない取り込み元を「`PaymentSchedule` がない」だけで表せます。
- **支払月と支払日の計算が別のメソッド**: CSVの取り込みでは、利用者が支払月を変えられます。その後に、支払日だけを計算するためです。
- **`ImportSource` に除外条件がない**: 一覧などでは使わないためです。必要なときだけ、`SourceService` の `findKeywords` で取り出します。

## 一緒に使うファイル

| SQLと画面 | 役割 |
|---|---|
| [SourceMapper.xml](../../../../resources/mapper/SourceMapper.xml) | `SourceMapper` から実行されるSQL |
| [list.html](../../../../resources/templates/sources/list.html) | 取り込み元の一覧の画面 |
| [form.html](../../../../resources/templates/sources/form.html) | 設定の画面。入力する項目が同じなので、新しい登録と編集の両方で使う |
| [source-fields.html](../../../../resources/templates/fragments/source-fields.html) | 設定の画面でくり返し使う部品。数の入力欄、締め日などの選択肢、除外条件の欄がある |
| [source-form.js](../../../../resources/static/js/source-form.js) | 設定の画面の動き。CSVの中身と、支払日の例を表示し、除外条件の欄を増やしたり減らしたりする |

| テスト | 役割 |
|---|---|
| [SourceListTest.java](../../../../../test/java/com/zenigraph/source/SourceListTest.java) | 一覧の並び順と、締め日と支払日の表し方を確かめる |
| [SourceFormTest.java](../../../../../test/java/com/zenigraph/source/SourceFormTest.java) | 登録と変更、項目ごとの誤り、除外条件と、取り込み済みの明細が変わらないことを確かめる |
| [SourceServiceTest.java](../../../../../test/java/com/zenigraph/source/SourceServiceTest.java) | 取り込み元を1件探し、あるときとないときの結果を確かめる |
| [SourceSaveFailureTest.java](../../../../../test/java/com/zenigraph/source/SourceSaveFailureTest.java) | 保存の途中で失敗したときに、一部だけが残らないことを確かめる |
| [PaymentScheduleTest.java](../../../../../test/java/com/zenigraph/source/PaymentScheduleTest.java) | 支払月と支払日の計算を確かめる |
| [SourceRequest.java](../../../../../test/java/com/zenigraph/source/SourceRequest.java) | テストではなく、上のテストが使う補助。誤りのない入力を用意し、確かめたい項目だけを変えて送る |

`source-form.js` の動きを確かめる自動テストはありません。ブラウザで確かめます。画面の枠や、ボタンの並びなど、ほかの機能と共通のものは [common](../common/README.md) にあります。

## 処理の流れ

### 登録、変更する

1. `SourceController` の `newSource` か `edit` が、`form.html` を表示する
2. 「保存する」を押すと、送られた値が `SourceForm` に入り、1項目ごとの決まりが確認される。除外条件だけは、`SourceController` が取り出して入れる
3. `SourceService` の `validate` が、複数の項目やデータベースを使う確認をする。設定する項目が多いため、途中で止めずに、すべての誤りを1回で知らせる
4. 誤りがあれば、入力を残して `form.html` を表示し直す。なければ保存し、一覧へ移る

除外条件を別に取り出すのは、Springの自動の変換では、1件だけの「a,b」が「a」と「b」に分かれるためです。分かれると、関係のない明細まで取り込まれなくなります。

取り込み元と除外条件は、片方だけが残らないように、まとめて成功するか、まとめて取り消します（トランザクション）。設定を変えても、取り込み済みの明細は変えません。

### CSVの中身を表示する

1. ファイルを選ぶと、`source-form.js` の `loadFile` が読み込む。1MBを超えるものは読み込まない。読み込めなければ、選び直すように知らせる
2. `readCsv` が、選んだ文字コードで文字に変換し、行と列に分ける。読み取れないときや、中身がないときは、表の代わりに理由を表示する
3. `showPreview` が、読み飛ばす、見出し、明細、合計のどれになるかを行ごとに付けて、先頭の10行と末尾の5行を表示する
4. 設定を変えるたびに、表示し直す

ブラウザの中だけで行うのは、CSVに家計の内容が含まれるためです。ファイルを選ぶ欄には `name` がなく、「保存する」を押してもCSVは送られません。

### 同じ計算が2か所にあるもの

CSVの行を、読み飛ばす、見出し、明細、合計に分ける決まりと、引用符や空行の扱いは、取り込みで使う [CsvReader.java](../csvimport/CsvReader.java) と `source-form.js` の両方にあります。

支払日の計算は、保存する前に例を見せるため、`PaymentSchedule` と `source-form.js` の両方にあります。変えるときは両方を直し、同じ例で確かめてください。

## 設計書

- [取り込み元の設定](../../../../../../doc/03_detailed_design/03_import_sources.md)（詳細設計）
- [取り込み元の設定の確認項目](../../../../../../doc/04_test/03_import_sources.md)
- 引用符の扱いは、[CSVの取り込み](../../../../../../doc/03_detailed_design/04_csv_import.md)の2章
