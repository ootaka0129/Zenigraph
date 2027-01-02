# csvimport（CSVの取り込み）

[← ソースコードの説明に戻る](../../../../../README.md)

カードやサービスからダウンロードしたCSVを読み取り、登録する前に内容を確かめます。次のことができます。

- 取り込み元とCSVを選んで読み取る。読み取れない行があれば、行番号と理由を示す
- 読み取った明細、支払月、合計が正しいかを、画面で確かめる
- 手入力の明細や、取り込み済みの明細との重なりを知らせる

登録、取り込みの履歴、取り消しは、まだ作っていません。

## まず読むファイル

[ImportController.java](ImportController.java) を上から読むと、画面の操作ごとに何が起きるかが分かります。CSVの読み取り方は [CsvReader.java](CsvReader.java)、読み取った後の処理は [ImportService.java](ImportService.java) にあります。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [ImportController.java](ImportController.java) | CSVを選ぶ画面と確認画面の要求を最初に受け取る（Controller）。確認中の内容をセッション（ブラウザごとに、サーバーのメモリに置く情報）に出し入れし、次に表示する画面か移動先を決める |
| [ImportService.java](ImportService.java) | 取り込みの処理の中心（Service）。取り込み元を確認し、読み取った明細にカテゴリを割り当て、登録済みの明細との重なりを探す |
| [CsvReader.java](CsvReader.java) | CSVを文字、行、列に分け、日付、店名、金額を読み取る |
| [CsvResult.java](CsvResult.java) | `CsvReader` の結果。明細か、読み取れない理由のどちらかを持つ |
| [ImportReview.java](ImportReview.java) | 確認中の取り込みの内容。明細の合計と、支払月の初期値の計算もここにある |
| [UploadForm.java](UploadForm.java) | CSVを選ぶ画面から送られた、取り込み元とファイルを入れる |

### ファイルを分けている理由

- **`CsvReader` が独立している**: データベースもセッションも使わないため、読み取り方の多くの例を、短い時間で確かめられます。
- **`CsvResult` と `ImportReview`**: `CsvResult` は読み取っただけの値で、読み取れなかった場合も表します。`ImportReview` は、読み取れたものにカテゴリと確認番号を付けた値で、登録するまで残します。

## 一緒に使うファイル

| SQLと画面 | 役割 |
|---|---|
| [EntryMapper.xml](../../../../resources/mapper/EntryMapper.xml) | 手入力の明細と、取り込み済みの明細を探すSQL |
| [CategoryMapper.xml](../../../../resources/mapper/CategoryMapper.xml) | 店名とカテゴリの記録を取り出すSQL。[category](../category/README.md) を通して使う |
| [new.html](../../../../resources/templates/imports/new.html) | CSVを選ぶ画面。取り込めない理由もここに表示する |
| [confirm.html](../../../../resources/templates/imports/confirm.html) | 取り込む内容の確認画面 |
| [import-new.js](../../../../resources/static/js/import-new.js) | CSVを選ぶ画面の動き。選んだ取り込み元の締め日を表示し、大きすぎるファイルを送る前に止める |

| テスト | 役割 |
|---|---|
| [CsvReaderTest.java](../../../../../test/java/com/zenigraph/csvimport/CsvReaderTest.java) | 文字コード、引用符、空行、行の扱い、列の数を確かめる |
| [CsvValueTest.java](../../../../../test/java/com/zenigraph/csvimport/CsvValueTest.java) | 日付、金額、店名の読み取りを、設計書の表の順に確かめる |
| [CsvTotalTest.java](../../../../../test/java/com/zenigraph/csvimport/CsvTotalTest.java) | 除外条件と、合計の行の読み取りを確かめる |
| [ImportReviewTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportReviewTest.java) | 支払月の初期値の決め方を確かめる |
| [ImportNewTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportNewTest.java) | CSVを選ぶ画面と、取り込めない理由の表示を確かめる |
| [ImportConfirmTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportConfirmTest.java) | 確認画面の内容、重なり、確認番号、やり直しを確かめる |
| [ImportServerTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportServerTest.java) | 実際のサーバーを動かし、ファイルの大きさ、壊れた形式の送信、一時ファイル、ログ、時間切れを確かめる |
| [CsvSetting.java](../../../../../test/java/com/zenigraph/csvimport/CsvSetting.java) | テストではなく、`CsvReader` のテストが使う補助。読み取り方の設定を用意する |
| [ImportTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportTest.java) | テストではなく、画面のテストの土台。架空のCSVを送り、確認画面を開く |

`import-new.js` の動きを確かめる自動テストはありません。ブラウザで確かめます。画面の枠など、ほかの機能と共通のものは [common](../common/README.md) にあります。

## 処理の流れ

### CSVを読み取る

1. `ImportController` の `newImport` が、`new.html` を表示する
2. 「内容を確認する」を押すと、`read` が呼ばれる。取り込み元かファイルに誤りがあれば、理由を付けて `new.html` を表示し直す
3. `CsvReader` が、文字に変換し、行と列に分け、行ごとに読み飛ばすか、明細か、合計かを決めて読み取る。誤りを1回で知らせるため、読み取れない行があっても最後まで調べる
4. 読み取れなければ、理由を付けて `new.html` を表示し直す。1行でも読み取れなければ、全体を取り込まない
5. 読み取れれば、`ImportService` の `createReview` がカテゴリを割り当てる。`ImportController` がセッションに置き、確認画面へ移る

CSVの内容は、ファイルに書き出さず、メモリの中だけで扱います。理由の表示にもCSVの値を含めません。契約者の情報が書かれた行を、誤って読み取ろうとすることがあるためです。

### 内容を確認する

1. `confirm` が、URLの確認番号とセッションの内容が同じかを調べる。違えば、CSVを選ぶ画面へ移って案内する
2. `ImportService` が、利用日と金額が同じ手入力の支出と、すべて同じ取り込み済みの明細を探す
3. `confirm.html` で表示する
4. 「やり直す」を押すと `discard` が呼ばれ、確認中の内容を破棄して、CSVを選ぶ画面へ戻る

確認番号を使うのは、2つのタブで別のCSVを開いたときに、画面と違う内容を扱わないためです。確認中の内容は、30分使わないか、アプリを止めると消えます。

### 同じ決まりが2か所にあるもの

行の扱い、引用符、空行の決まりは、取り込み元の設定画面でCSVの中身を見せる [source-form.js](../../../../resources/static/js/source-form.js) にもあります。変えるときは両方を直し、同じ例で確かめてください。

## 設計書

- [CSVの取り込み](../../../../../../doc/03_detailed_design/04_csv_import.md)（詳細設計）の1〜4章
- [取り込み元の設定](../../../../../../doc/03_detailed_design/03_import_sources.md)（詳細設計）の4章「行の扱い」と、5章「支払日の計算」
- [CSVの取り込みの確認項目](../../../../../../doc/04_test/04_csv_import.md)
