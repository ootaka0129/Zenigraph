# entry（明細）

[← ソースコードの説明に戻る](../../../../../README.md)

収入と支出の1件ずつの記録（明細）を扱います。次のことができます。

- 1か月分の明細を一覧で見る。カテゴリや、利用日と支払日のどちらで月を分けるか（基準）でも絞り込める
- 現金などの支出と収入を、手入力で登録、編集、削除する
- CSVから取り込んだ明細の、カテゴリと備考を直す
- 店名を入力するときに、前に使った店名を候補として出す

CSVの取り込みは [csvimport](../csvimport/README.md) にあります。取り込む明細が登録済みの明細と重ならないかを調べるSQLと、取り込む明細を登録、削除するSQLは、ここの `EntryMapper` にまとめています。

## まず読むファイル

[EntryController.java](EntryController.java) を上から読むと、画面の操作ごとに何が起きるかが分かります。詳しい処理は、そこから呼ばれる [EntryService.java](EntryService.java)、[EntryMapper.java](EntryMapper.java) の順にたどります。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [EntryController.java](EntryController.java) | 一覧、登録、編集、削除の画面の要求を最初に受け取る（Controller）。処理を `EntryService` に任せ、結果を見て、次に表示する画面か移動先を決める |
| [ShopController.java](ShopController.java) | 入力の画面のJavaScriptから呼ばれ、店名の候補をJSON（プログラムどうしで受け渡すための文字の形式）で返す |
| [EntryService.java](EntryService.java) | 明細の処理の中心（Service）。入力の誤りや同じ明細がないかを確認し、登録、変更、削除をする。対象の明細がなければ404（見つからない）にする |
| [EntryMapper.java](EntryMapper.java) | 明細のテーブルを読み書きするSQLの呼び出し口（Mapper）。SQLの本体は `EntryMapper.xml` にある |
| [Entry.java](Entry.java) | データベースから取り出した明細1件分の値。一覧の1行や、編集画面の初めの値になる |
| [ManualExpense.java](ManualExpense.java) | 手入力の支出1件分の値。CSVの取り込みで、重なる可能性がある手入力を示すために使う |
| [EntryContent.java](EntryContent.java) | 利用日、金額、店名の組。CSVの取り込みで、同じ明細が取り込み済みかを調べるために使う |
| [ImportedExpense.java](ImportedExpense.java) | CSVから取り込む支出1件分の値。CSVの取り込みで、まとめて登録するために使う |
| [EntryForm.java](EntryForm.java) | 手入力の画面から送られた値を入れる。必須や文字数など、1項目だけで分かる決まりもここに書く |
| [ImportedEntryForm.java](ImportedEntryForm.java) | CSVの明細の編集画面から送られた値を入れる。カテゴリと備考だけを持つ |
| [ListFilter.java](ListFilter.java) | 編集や削除が終わったときに、元と同じ絞り込みの一覧へ戻すための値。値が壊れていれば、支払日の月の一覧に戻す |
| [Basis.java](Basis.java) | 明細を支払日の月に数えるか、利用日の月に数えるかの選択肢。一覧の絞り込みと、[ホーム](../home/README.md)の集計で使う |
| [PaymentMethod.java](PaymentMethod.java) | 手入力の支出で選ぶ支払方法（現金など）の選択肢 |

### ファイルを分けている理由

- **Controller、Service、Mapper**: 画面の移動、確認や計算、SQLを、それぞれ別の場所で読めるようにするためです。Controllerは業務の判断をせず、Serviceは画面を扱いません。
- **`EntryForm` と `ImportedEntryForm`**: 変えてよい項目が違うためです。CSVの明細では、金額などが送られても、受け取る場所がないので変わりません。
- **`EntryController` と `ShopController`**: 画面を返すものと、JSONを返すものだからです。
- **`ListFilter`**: 年月などを文字のまま受け取るためです。型を付けて受け取ると、値が壊れているときに保存の前でエラーになり、入力した内容が失われます。

## 一緒に使うファイル

| SQLと画面 | 役割 |
|---|---|
| [EntryMapper.xml](../../../../resources/mapper/EntryMapper.xml) | `EntryMapper` から実行されるSQL。削除した明細を除く条件も、ここで付ける |
| [list.html](../../../../resources/templates/entries/list.html) | 明細の一覧の画面。絞り込みの欄と、削除の確認のダイアログも含む |
| [form.html](../../../../resources/templates/entries/form.html) | 手入力の画面。入力する項目が同じなので、新しい登録と、手入力の明細の編集の両方で使う |
| [imported-form.html](../../../../resources/templates/entries/imported-form.html) | CSVの明細の編集画面。金額などは表示だけで、カテゴリと備考を直せる |
| [entry-fields.html](../../../../resources/templates/fragments/entry-fields.html) | 上の3つの画面で使い回す部品。カテゴリと備考の欄、絞り込みを保つ隠し項目がある。明細を1行で表す部品はCSVの取り込みの確認画面でも、基準を切り替えるボタンはホームでも使う |
| [entry-list.js](../../../../resources/static/js/entry-list.js) | 一覧の絞り込みを変えたときに、一覧を開き直す。年月の欄は、ホームと同じ動きにするため、`common.js` の処理を使う |
| [entry-form.js](../../../../resources/static/js/entry-form.js) | 手入力の画面で、支出と収入の切り替えに合わせて項目を出し入れし、店名の候補を表示する |

| テスト | 役割 |
|---|---|
| [EntryListTest.java](../../../../../test/java/com/zenigraph/entry/EntryListTest.java) | 一覧に出る明細、並び順、絞り込み、表示の形を確かめる |
| [EntryCreateTest.java](../../../../../test/java/com/zenigraph/entry/EntryCreateTest.java) | 手入力の登録と、項目ごとの誤りを確かめる |
| [EntryDuplicateTest.java](../../../../../test/java/com/zenigraph/entry/EntryDuplicateTest.java) | 同じ内容の明細があるときの警告を確かめる |
| [EntryEditTest.java](../../../../../test/java/com/zenigraph/entry/EntryEditTest.java) | 編集、削除と、店名とカテゴリの記録を確かめる |
| [EntryRollbackTest.java](../../../../../test/java/com/zenigraph/entry/EntryRollbackTest.java) | 保存の途中で失敗したときに、変更がすべて取り消されることを確かめる |
| [ListReturnTest.java](../../../../../test/java/com/zenigraph/entry/ListReturnTest.java) | 編集や削除の後に、元の絞り込みの一覧へ戻ることを確かめる |
| [ShopControllerTest.java](../../../../../test/java/com/zenigraph/entry/ShopControllerTest.java) | 店名の候補の内容と並び順を確かめる |
| [EntryRequest.java](../../../../../test/java/com/zenigraph/entry/EntryRequest.java) | テストではなく、上のテストが使う補助。誤りのない入力を用意し、確かめたい項目だけを変えて送る |

画面の枠や、送信のボタンなど、ほかの機能と共通のものは [common](../common/README.md) にあります。

## 処理の流れ

### 一覧を見る

1. `EntryController` の `list` が、年月、基準、カテゴリを受け取る。年月がなければ今月にする
2. `EntryService` が、月の初日以上、翌月の初日未満の明細を、`EntryMapper` で取り出す。月によって違う末日を計算しなくて済むように、この形にしている
3. `list.html` で表示する。絞り込みを変えると、`entry-list.js` が1から開き直す

### 手入力で登録する

1. `EntryController` の `newEntry` が、`form.html` を表示する
2. 「登録する」を押すと、送られた値が `EntryForm` に入り、1項目ごとの決まりが確認されてから、`create` が呼ばれる
3. `EntryService` の `validate` が、カテゴリや長い数字を確認し、最後に同じ内容の明細を探す
4. 誤りか同じ明細があれば、入力を残して `form.html` を表示し直す。なければ登録し、利用日の月の一覧へ移る

1項目の確認を先にするのは、データベースを使わずに分かる誤りを先に見つけ、1つの項目に理由を重ねて出さないためです。同じ明細を最後に探すのは、ほかの誤りがあるときは、その誤りだけを知らせるためです。

### 編集、削除する

1. 編集では `edit` が明細を取り出し、手入力なら `form.html`、CSVなら `imported-form.html` を表示する
2. 保存すると、手入力は `updateManual`、CSVは `updateImported` が呼ばれる。入力の確認より先に、明細があるかを調べる
3. 明細を変更する。支出のカテゴリを変えた場合は、[category](../category/README.md) に店名とカテゴリの組み合わせも記録する
4. 削除では `delete` が呼ばれる。行は消さず、削除した日時だけを入れる（論理削除）
5. どれも、終わると `ListFilter` で決めた元の一覧へ戻る

明細があるかを先に調べるのは、削除済みの明細に対して、入力の誤りではなく404を返すためです。変更と記録は、片方だけが残らないように、まとめて成功するか、まとめて取り消します（トランザクション）。元の一覧へ戻すのは、「未分類」だけに絞り込んで、続けて直せるようにするためです。

## 設計書

- [明細の登録と一覧](../../../../../../doc/03_detailed_design/02_entries.md)（詳細設計）
- [明細の登録と一覧の確認項目](../../../../../../doc/04_test/02_entries.md)
