# home（ホームと集計）

[← ソースコードの説明に戻る](../../../../../README.md)

アプリを開いたときに、最初に表示するホームの画面を扱います。次のことができます。

- 月の収入、支出、差額を見る
- カテゴリ別の支出を、大きい順に見る
- 直近12か月の収入と支出を、グラフと表で見る。カテゴリを押すと、そのカテゴリの支出だけに絞り込める
- 3つの表それぞれで、支払日の月に数えるか（支払いベース）、利用日の月に数えるか（利用ベース）を切り替える
- 取り込み元ごとに、どの支払月まで取り込んだかを見る

## まず読むファイル

[HomeController.java](HomeController.java) が画面の枠を返し、[home.js](../../../../resources/static/js/home.js) がその中身を取得します。集計の処理は、[SummaryController.java](SummaryController.java)、[SummaryService.java](SummaryService.java)、[SummaryMapper.xml](../../../../resources/mapper/SummaryMapper.xml) の順にたどります。

## このフォルダのファイル

| ファイル | 役割 |
|---|---|
| [HomeController.java](HomeController.java) | <http://localhost:8080> を開いたときの要求を受け取り、ホームの画面を表示する（Controller）。明細も取り込み元もなければ、案内だけを表示する |
| [SummaryController.java](SummaryController.java) | `home.js` から呼ばれ、3つの表の集計をJSON（プログラムどうしで受け渡すための文字の形式）で返す |
| [SummaryService.java](SummaryService.java) | 集計の処理の中心（Service）。月から期間を求め、差額を計算し、明細がない月を0で補う。絞り込むカテゴリがなければ404（見つからない）にする |
| [SummaryMapper.java](SummaryMapper.java) | 集計するSQLの呼び出し口（Mapper）。SQLの本体は `SummaryMapper.xml` にある |
| [Balance.java](Balance.java) | 月の収支のJSONになる値 |
| [CategoryTotals.java](CategoryTotals.java) | カテゴリ別の支出のJSONになる値。中に `CategoryTotal` を並べる |
| [CategoryTotal.java](CategoryTotal.java) | 1つのカテゴリの合計 |
| [Trend.java](Trend.java) | 月ごとの推移のJSONになる値。中に `TrendMonth` を12か月分並べる |
| [TrendMonth.java](TrendMonth.java) | 推移の1か月分の合計 |
| [BalanceRecord.java](BalanceRecord.java) | データベースから取り出した、1か月分の収入と支出。差額を加えて `Balance` にする |
| [TrendRecord.java](TrendRecord.java) | データベースから取り出した、明細がある1か月分の収入と支出。ない月を補って `TrendMonth` にする |

### ファイルを分けている理由

- **`HomeController` と `SummaryController`**: 画面を返すものと、JSONを返すものだからです。1つの表の基準だけを変えたときに、画面全体を開き直さず、その表だけを取り直せます。
- **`〜Record` と、JSONになる値**: データベースから取り出せる形と、画面に返す形が違うためです。

## 一緒に使うファイル

| SQLと画面 | 役割 |
|---|---|
| [SummaryMapper.xml](../../../../resources/mapper/SummaryMapper.xml) | `SummaryMapper` から実行されるSQL。削除した明細を除く条件と、基準に合わせた日付の選び方は、すべての集計で同じものを使う |
| [home.html](../../../../resources/templates/home.html) | ホームの画面。月の切り替え、3つの表の枠、取り込みの状況、何もないときの案内がある |
| [home.js](../../../../resources/static/js/home.js) | 3つの表の中身を取得して表示する。基準の切り替え、カテゴリの絞り込み、グラフもここで扱う |
| [chart.umd.min.js](../../../../resources/static/vendor/chart.js/chart.umd.min.js) | 棒グラフを描くChart.js 4.6.5。外部のサイトから読み込まないよう、配布元のファイルを変更せずに置いている。ライセンス（MIT）はファイルの先頭にある |

| テスト | 役割 |
|---|---|
| [HomeControllerTest.java](../../../../../test/java/com/zenigraph/home/HomeControllerTest.java) | ホームの初めの表示、案内、取り込みの状況、正しくないURLを確かめる |
| [SummaryControllerTest.java](../../../../../test/java/com/zenigraph/home/SummaryControllerTest.java) | 3つの集計の金額、期間の境目、並び順と、互いの合計が一致することを確かめる |

`home.js` の動きを確かめる自動テストはありません。ブラウザで確かめます。取り込みの状況は [csvimport](../csvimport/README.md)、カテゴリは [category](../category/README.md)、基準の選択肢と切り替えるボタンは [entry](../entry/README.md)、画面の枠と月の切り替えは [common](../common/README.md) のものを使います。

## 処理の流れ

### ホームを開く

1. `HomeController` の `home` が、年月、3つの基準、絞り込むカテゴリを受け取る。年月がなければ今月にする
2. 明細も取り込み元もなければ、手入力と取り込み元の設定への案内だけを表示して終わる
3. 取り込みの状況を `ImportService` から受け取り、`home.html` を表示する。この時点では、3つの表は空になっている
4. `home.js` が、3つの表の中身を同時に取得して表示する。1つが失敗しても、ほかの表は表示し、失敗した表にだけ「再読み込み」を出す

### 集計する

1. `SummaryController` が、年月と基準を受け取る
2. `SummaryService` が、月の初日以上、翌月の初日未満の期間を求める。推移では、11か月前の初日からとする
3. `SummaryMapper` が、有効な明細の合計をデータベースで計算する
4. 推移では、明細がない月が結果に含まれないため、`SummaryService` が0で補い、必ず12か月分にする

返品が多いと、合計が0以下になることがあります。その場合も値をそのまま返し、棒を表示しないことは画面の側で決めます。

### 基準とカテゴリを選ぶ

1. 基準を切り替えるか、カテゴリを押すと、`home.js` がURLを書き換える
2. 書き換えたURLから、関係する表だけを取り直す。続けて押したときは前の要求を中止し、最後に選んだものだけを表示する
3. カテゴリの絞り込みを解除すると、推移の基準も、絞り込む前のものに戻す

選んだ内容をURLだけに持つのは、月を移ったときや、「戻る」で戻ったときに、同じ表示にするためです。基準の初めの値は、`HomeController` と `home.js` の両方に書いてあります。変えるときは両方を直してください。

## 設計書

- [ホームと集計](../../../../../../doc/03_detailed_design/05_summary.md)（詳細設計）
- [ホームと集計の確認項目](../../../../../../doc/04_test/05_summary.md)
