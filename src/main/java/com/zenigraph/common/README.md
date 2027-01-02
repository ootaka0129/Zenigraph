# common（共通の処理）

[← ソースコードの説明に戻る](../../../../../README.md)

特定の機能に限らない処理をまとめています。次のことをします。

- ほかのサイトから家計簿を読み書きされないように、すべての要求を確認する
- エラーが起きたときに、分かりやすい画面を出し、店名や金額を含まない記録（ログ）を残す
- 日付、年月、入力された文字を、どの機能でも同じ決まりで扱う
- 保存した後の移動や、対象がないときの404を、どの機能でも同じ動きにする

すべての機能から使われます。反対に、ここから機能のフォルダを使うことはありません。互いに使い合うと、片方だけを直したりテストしたりできなくなるためです。

## まず読むファイル

要求はいつも [RequestGuardFilter.java](RequestGuardFilter.java) を通ります。エラーの扱いは、[ErrorHandler.java](ErrorHandler.java) から読み始めます。

## このフォルダのファイル

### 安全の確認とエラー

| ファイル | 役割 |
|---|---|
| [RequestGuardFilter.java](RequestGuardFilter.java) | すべての要求を、画面の処理より先に確認する（Filter）。ほかのサイトからの送信などは403（拒否）にする。画面を作る途中のエラーも、ここで受け取る |
| [ErrorHandler.java](ErrorHandler.java) | ControllerやServiceの処理で起きた例外（プログラムのエラー）を、すべて受け取る。扱いは `ErrorReporter` に任せる |
| [ErrorReporter.java](ErrorReporter.java) | 例外の種類から、404や500などの状態コード（結果を表す番号）を決めてログに残す |
| [ErrorPageController.java](ErrorPageController.java) | エラーが起きた後に呼ばれ、利用者に見せるエラー画面を作る。`/api/` で始まるURLでは、画面の代わりにJSONを返す |

4つに分けている理由は、次のとおりです。

- **例外を受け取る場所が2つある**: 画面を作る途中の例外は `ErrorHandler` に届かないため、外側の `RequestGuardFilter` でも受け取ります。どちらも同じ扱いになるよう、中身は `ErrorReporter` にまとめています。
- **状態コードを決める場所と、応答を作る場所が別**: HTMLとJSONの出し分けを、`ErrorPageController` の1か所にまとめるためです。
- **例外のメッセージをログに残さない**: 登録しようとした店名や金額が、メッセージに含まれることがあるためです。

### 日付と文字

| ファイル | 役割 |
|---|---|
| [ClockConfig.java](ClockConfig.java) | 「今日」や「今月」を調べるときに使う時計を、日本時間に決める。PCの設定が違っても、日付がずれない |
| [Months.java](Months.java) | アプリで扱う年月の範囲（2000年1月から2099年12月）と、範囲の中かの確認、`2030-04` のような文字を年月に変える処理 |
| [YearMonthConverter.java](YearMonthConverter.java) | URLの年月を受け取るときに、Springが自動で使う変換。変換と範囲の確認は `Months` に任せる |
| [SupportedDate.java](SupportedDate.java) | 入力の項目に付ける目印（注釈）。付けた日付が `Months` の範囲の中かを、送信されたときに確認する |
| [InputText.java](InputText.java) | 入力された文字の前後の空白を除き、カード番号のような長い数字が含まれていないかを調べる。店名、備考、取り込み元の名前、CSVの値などで使う |

年月の範囲があるのは、年の打ち間違いで、見つからない月に明細が入るのを防ぐためです。URLの年月と、フォームの日付で範囲がずれないように、範囲は `Months` だけに書いています。

### 画面の移動と、対象がないとき

| ファイル | 役割 |
|---|---|
| [PageUrl.java](PageUrl.java) | URLの番号の部分の決まりと、完了のメッセージ（件数を入れるものもある）を付けて別の画面に移動させる処理。Controllerで使う |
| [NotFound.java](NotFound.java) | 明細や取り込み元がないときに、404（見つからない）にする処理。Serviceで使う |

2つに分けているのは、画面の移動はController、対象があるかの判断はServiceの役割だからです。

## 一緒に使うファイル

### 画面

| ファイル | 役割 |
|---|---|
| [layout.html](../../../../resources/templates/fragments/layout.html) | すべての画面の枠。メニュー、完了のメッセージ、項目の誤り、選択肢のボタンの並び、表示する月の切り替え、読み込めなかったときの案内、保存のボタン、元に戻せない操作の前の確認のダイアログの部品がある |
| [error.html](../../../../resources/templates/error.html) | すべてのエラーで共通の画面。見出しと説明は、状態コードに合わせて変わる |
| [style.css](../../../../resources/static/css/style.css) | すべての画面の見た目（色、配置、幅の狭い画面での表示） |
| [common.js](../../../../resources/static/js/common.js) | すべての画面の動き。送信のボタンを続けて押せなくし、削除や取り消しの前に確認し、JavaScriptが動くときだけ使えるものを表示し、誤りのある項目へ移動する。JSONを取得する処理、文言に値を入れる処理、数を「,」で区切る処理、年月の欄を変えたときの処理、CSVの大きさの上限もある |

JavaScriptは、HTMLの中には書かず、画面ごとのファイルに分けています。`common.js` には、2つ以上の画面で使う処理だけを置きます。

### 設定と文言

| ファイル | 役割 |
|---|---|
| [application.properties](../../../../resources/application.properties) | アプリの設定。データベースの接続先や、ログに残す範囲など |
| [messages.properties](../../../../resources/messages.properties) | 画面に出す文言とメッセージ。プログラムとHTMLには文言を書かないため、変えるときはここだけを直す |
| [V1__create_tables.sql](../../../../resources/db/migration/V1__create_tables.sql) | すべてのテーブルを作るSQL。アプリの起動時に、まだ実行していなければ1回だけ実行される |

### テスト

| ファイル | 役割 |
|---|---|
| [RequestGuardFilterTest.java](../../../../../test/java/com/zenigraph/common/RequestGuardFilterTest.java) | ほかのサイトからの送信を拒否することを確かめる |
| [ErrorPageServerTest.java](../../../../../test/java/com/zenigraph/common/ErrorPageServerTest.java) | 実際のサーバーを動かし、エラー画面、JSON、応答のヘッダー、ログの内容を確かめる |
| [DatabaseDownServerTest.java](../../../../../test/java/com/zenigraph/common/DatabaseDownServerTest.java) | データベースにつながらない間はその案内を出し、つながれば元に戻ることを確かめる |
| [ErrorReporterTest.java](../../../../../test/java/com/zenigraph/common/ErrorReporterTest.java) | 状態コードの決め方と、ログに残す内容を確かめる |
| [InputTextTest.java](../../../../../test/java/com/zenigraph/common/InputTextTest.java) | 空白の除き方と、長い数字の見つけ方を確かめる |
| [ClockConfigTest.java](../../../../../test/java/com/zenigraph/common/ClockConfigTest.java) | 時計が日本時間であることを確かめる |
| [DatabaseConnectionTest.java](../../../../../test/java/com/zenigraph/common/DatabaseConnectionTest.java) | アプリが起動し、テスト専用の、決めた版のデータベースにつながることを確かめる |
| [LombokUsageTest.java](../../../../../test/java/com/zenigraph/common/LombokUsageTest.java) | 使ってよいと決めたLombokの機能だけを使っていることを確かめる |
| [PackageDependencyTest.java](../../../../../test/java/com/zenigraph/common/PackageDependencyTest.java) | 機能のフォルダどうしを、設計で決めた向きだけに使っていることを確かめる |
| [FailingController.java](../../../../../test/java/com/zenigraph/common/FailingController.java) | テストではなく、わざとエラーを起こす補助。上のサーバーのテストで使う |
| [broken.html](../../../../../test/resources/templates/test/broken.html) | テスト専用の画面。作る途中で必ず失敗する |
| [application.properties（テスト用）](../../../../../test/resources/config/application.properties) | テストの接続先を、テスト専用のデータベースに変える設定 |
| [WebTest.java](../../../../../test/java/com/zenigraph/support/WebTest.java) | 画面の要求を試すテストの土台。テストのたびに、テスト用のデータベースを空にする。項目の誤りの表示を確かめる処理もある |
| [TestData.java](../../../../../test/java/com/zenigraph/support/TestData.java) | 架空の明細と取り込み元の用意と、登録された内容の取り出し。画面とサーバーのテストで使う |
| [FormRequest.java](../../../../../test/java/com/zenigraph/support/FormRequest.java) | フォームの送信を作る補助。機能ごとの `EntryRequest`、`SourceRequest`、`ImportRequest` のもとになる |
| [FixedClock.java](../../../../../test/java/com/zenigraph/support/FixedClock.java) | テストの間だけ、「今日」を決まった日に固定する時計 |
| [RawHttp.java](../../../../../test/java/com/zenigraph/support/RawHttp.java) | 壊れたURLや、選んだファイルなどを、実際のサーバーに送る補助 |

## 処理の流れ

### 要求を受けてから返すまで

1. `RequestGuardFilter` が、自分のPCの画面からの要求かを確認する。違えば403にして終わる
2. 機能のControllerが処理し、画面かJSONを返す。URLの年月は `YearMonthConverter`、フォームの日付は `SupportedDate` で確認される

確認をいちばん先にするのは、ログイン機能がなく、静的なファイルや存在しないURLも含めて、すべての要求を必ず通す必要があるためです。

### エラーが起きたとき

1. `ErrorHandler` が例外を受け取る。画面を作る途中の例外は、`RequestGuardFilter` が受け取る
2. `ErrorReporter` が状態コードを決め、ログに残す
3. `ErrorPageController` が、`error.html` かJSONを返す

エラー画面を作るときは、データベースを使いません。データベースにつながらないときにも、画面を出すためです。

## 設計書

- [共通の決まり](../../../../../../doc/03_detailed_design/01_common.md)（詳細設計）
- [共通の決まりの確認項目](../../../../../../doc/04_test/01_common.md)
