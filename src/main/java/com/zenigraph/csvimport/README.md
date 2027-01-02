# csvimport（CSVの取り込み）

[← ソースコードの説明に戻る](../../../../../README.md)

カードやサービスからダウンロードしたCSVを読み取り、内容を確かめてから、明細として登録します。次のことができます。

- 取り込み元とCSVを選んで読み取る。読み取れない行があれば、行番号と理由を示す
- 読み取った明細、支払月、合計が正しいかを、画面で確かめる
- 手入力の明細や、取り込み済みの明細との重なりを知らせる。金額が「,」で2つの列に分かれているおそれも知らせる
- 支払月とカテゴリを変え、手入力と重なる明細を登録するかを選んで、まとめて登録する
- 取り込みの履歴を見て、CSV単位で取り消す。取り消した月は、もう一度取り込める

## まず読むファイル

[ImportController.java](ImportController.java) を上から読むと、画面の操作ごとに何が起きるかが分かります。CSVの読み取り方は [CsvReader.java](CsvReader.java)、読み取った後の処理は [ImportService.java](ImportService.java) にあります。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [ImportController.java](ImportController.java) | 履歴、取り消し、CSVを選ぶ画面、確認画面、登録の要求を最初に受け取る（Controller）。確認中の内容をセッション（ブラウザごとに、サーバーのメモリに置く情報）に出し入れし、次に表示する画面か移動先を決める |
| [ImportService.java](ImportService.java) | 取り込みの処理の中心（Service）。取り込み元を確認し、読み取った明細にカテゴリを割り当て、登録済みの明細との重なりを探し、確認した内容を登録する。履歴の取り出しと、取り消しもここで行う |
| [ImportMapper.java](ImportMapper.java) | 取り込み（どの取り込み元の、どの支払月か）を読み書きするSQLの呼び出し口（Mapper）。SQLの本体は `ImportMapper.xml` にある |
| [CsvReader.java](CsvReader.java) | CSVを文字、行、列に分け、日付、店名、金額を読み取る |
| [CsvResult.java](CsvResult.java) | `CsvReader` の結果。明細か、読み取れない理由のどちらかを持つ |
| [ImportReview.java](ImportReview.java) | 確認中の取り込みの内容。明細の合計と、支払月の初期値の計算もここにある |
| [UploadForm.java](UploadForm.java) | CSVを選ぶ画面から送られた、取り込み元とファイルを入れる |
| [ImportForm.java](ImportForm.java) | 確認画面から送られた値を、文字のまま入れる |
| [ImportSelection.java](ImportSelection.java) | `ImportForm` の文字を読み取った、利用者の選択。カテゴリの変更と、重なる明細を登録するか |
| [ImportPlan.java](ImportPlan.java) | 登録する内容。`ImportReview` に、利用者の選択と、今の手入力との重なりを合わせたもの。確認中に変わった重なりも分かる |
| [ImportRecord.java](ImportRecord.java) | データベースから取り出した、取り込み1件分の値。明細の件数と合計も持つ |
| [ImportHistory.java](ImportHistory.java) | 履歴の画面の1行分の値。`ImportRecord` の支払月を年月に、日時を日本時間に直したもの |
| [ImportStatus.java](ImportStatus.java) | 取り込み元1件が、どの支払月まで取り込み済みかを表す値。[ホーム](../home/README.md)の「取り込みの状況」で使う |

### ファイルを分けている理由

- **`CsvReader` が独立している**: データベースもセッションも使わないため、読み取り方の多くの例を、短い時間で確かめられます。
- **`CsvResult` と `ImportReview`**: `CsvResult` は読み取っただけの値で、読み取れなかった場合も表します。`ImportReview` は、読み取れたものにカテゴリと確認番号を付けた値で、登録するまで残します。
- **`ImportReview` と `ImportPlan`**: `ImportReview` は、確認している間は変わりません。`ImportPlan` は、利用者の選択と手入力の明細によって変わるため、表示や登録のたびに作り直します。画面に出した内容と登録する内容がずれないよう、どちらにも同じ `ImportPlan` を使います。

## 一緒に使うファイル

| SQLと画面 | 役割 |
|---|---|
| [ImportMapper.xml](../../../../resources/mapper/ImportMapper.xml) | 取り込みの履歴を取り出し、登録し、取り消すSQLと、取り込み済みの支払月を探すSQL。ホームに出す、取り込み元ごとの最も新しい支払月もここで調べる |
| [EntryMapper.xml](../../../../resources/mapper/EntryMapper.xml) | 手入力の明細と取り込み済みの明細を探すSQLと、明細をまとめて登録、削除するSQL |
| [CategoryMapper.xml](../../../../resources/mapper/CategoryMapper.xml) | 店名とカテゴリの記録を取り出し、保存するSQL。[category](../category/README.md) を通して使う |
| [list.html](../../../../resources/templates/imports/list.html) | 取り込みの履歴の画面。取り消しの確認のダイアログも含む |
| [new.html](../../../../resources/templates/imports/new.html) | CSVを選ぶ画面。取り込めない理由もここに表示する |
| [confirm.html](../../../../resources/templates/imports/confirm.html) | 取り込む内容の確認画面 |
| [import-new.js](../../../../resources/static/js/import-new.js) | CSVを選ぶ画面の動き。選んだ取り込み元の締め日を表示し、大きすぎるファイルを送る前に止める |
| [import-confirm.js](../../../../resources/static/js/import-confirm.js) | 確認画面の動き。カテゴリの選択の欄を作り、同じ店名にまとめて反映する。件数と合計を計算し直し、登録できないときは「登録する」を押せなくする |

| テスト | 役割 |
|---|---|
| [CsvReaderTest.java](../../../../../test/java/com/zenigraph/csvimport/CsvReaderTest.java) | 文字コード、引用符、空行、行の扱い、列の数を確かめる |
| [CsvValueTest.java](../../../../../test/java/com/zenigraph/csvimport/CsvValueTest.java) | 日付、金額、店名の読み取りを、設計書の表の順に確かめる |
| [CsvTotalTest.java](../../../../../test/java/com/zenigraph/csvimport/CsvTotalTest.java) | 除外条件と、合計の行の読み取りを確かめる |
| [ImportReviewTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportReviewTest.java) | 支払月の初期値の決め方を確かめる |
| [ImportNewTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportNewTest.java) | CSVを選ぶ画面と、取り込めない理由の表示を確かめる |
| [ImportConfirmTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportConfirmTest.java) | 確認画面の内容、重なり、確認番号、やり直しを確かめる |
| [ImportRegisterTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportRegisterTest.java) | 登録される内容と、登録せずに確認画面を表示し直す場合を確かめる |
| [ImportRegisterFailureTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportRegisterFailureTest.java) | 登録の途中で失敗したときに何も残らないことと、登録している間に別の操作が終わった場合を確かめる |
| [ImportHistoryTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportHistoryTest.java) | 履歴の並び順と表示、取り消した後の明細、もう一度の取り込み、取り消せない場合を確かめる。取り込みと取り消しが、ホームの集計に反映されることもここで確かめる |
| [ImportCancelFailureTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportCancelFailureTest.java) | 取り消しの途中で失敗したときに、取り込みも明細も残ることを確かめる |
| [ImportServerTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportServerTest.java) | 実際のサーバーを動かし、ファイルの大きさ、壊れた形式の送信、一時ファイル、ログ、時間切れ、同時の登録、多すぎる項目を確かめる |
| [CsvSetting.java](../../../../../test/java/com/zenigraph/csvimport/CsvSetting.java) | テストではなく、`CsvReader` のテストが使う補助。読み取り方の設定を用意する |
| [ImportTest.java](../../../../../test/java/com/zenigraph/csvimport/ImportTest.java) | テストではなく、画面のテストの土台。架空のCSVを送り、確認画面を開き、登録する |
| [ImportRequest.java](../../../../../test/java/com/zenigraph/csvimport/ImportRequest.java) | テストではなく、登録のテストが使う補助。確認画面のHTMLにある値から、登録の送信を作る |

`import-new.js` と `import-confirm.js` の動きを確かめる自動テストはありません。ブラウザで確かめます。画面の枠など、ほかの機能と共通のものは [common](../common/README.md) にあります。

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
2. `ImportService` が、利用日と金額が同じ手入力の支出を探して `ImportPlan` を作り、すべて同じ取り込み済みの明細も数える
3. `confirm.html` で表示する。`import-confirm.js` が、選んだ内容に合わせて件数と合計を計算し直す。この計算は表示のためだけに使う
4. 「やり直す」を押すと `discard` が呼ばれ、確認中の内容を破棄して、CSVを選ぶ画面へ戻る

確認番号を使うのは、2つのタブで別のCSVを開いたときに、画面と違う内容を扱わないためです。確認中の内容は、30分使わないか、アプリを止めると消えます。

### 登録する

1. 「登録する」を押すと、`register` が呼ばれる。明細の内容は送られず、確認番号と、利用者が選んだ内容だけが届く
2. 確認番号を調べ、`ImportSelection` が選択を読み取る。画面の操作では起こらない値があれば、400にする
3. `ImportService` の `validate` が、支払月、合計、登録する明細の件数を確認する
4. `ImportService` の `register` が、手入力との重なりをもう一度調べ、画面に出したものと同じなら、取り込み、明細、店名とカテゴリの記録をまとめて登録する
5. セッションの内容を破棄し、取り込みの履歴へ移る

3で誤りがあるか、4で重なりが変わっていれば、登録せずに、選んだ内容を残して確認画面を表示し直します。重なりが変わった明細には、印が付きます。

二重に登録しないよう、1から5までは1件ずつ処理します（`synchronized`）。4は、途中で失敗したときに一部だけが残らないよう、まとめて成功するか、まとめて取り消します（トランザクション）。

### 履歴を見て、取り消す

1. メニューの「CSV取り込み」を押すと、`list` が呼ばれ、`list.html` を表示する。取り消した取り込みも、件数と合計を付けて残す
2. 「取り消す」を押すと、[common.js](../../../../resources/static/js/common.js) が確認のダイアログを開く。確認を出せないまま取り消さないよう、JavaScriptが動かないときは「取り消す」を表示しない
3. ダイアログでもう一度「取り消す」を押すと、`cancel` が呼ばれる。取り込みが存在しないか、取り消し済みなら、404にする
4. `ImportService` の `cancel` が、取り込みと明細をまとめて論理削除（削除した日時を入れ、行は残すこと）し、履歴へ戻る。片方だけが残らないよう、1つのトランザクションにまとめる

店名とカテゴリの記録は残し、次の取り込みで使います。

確認画面から履歴を開くリンクは、別のタブで開きます。画面を離れると、選んだ支払月、カテゴリ、チェックが消えるためです。

### 同じ決まりが2か所にあるもの

行の扱い、引用符、空行の決まりは、取り込み元の設定画面でCSVの中身を見せる [source-form.js](../../../../resources/static/js/source-form.js) にもあります。変えるときは両方を直し、同じ例で確かめてください。

## 設計書

- [CSVの取り込み](../../../../../../doc/03_detailed_design/04_csv_import.md)（詳細設計）
- [取り込み元の設定](../../../../../../doc/03_detailed_design/03_import_sources.md)（詳細設計）の4章「行の扱い」と、5章「支払日の計算」
- [CSVの取り込みの確認項目](../../../../../../doc/04_test/04_csv_import.md)
