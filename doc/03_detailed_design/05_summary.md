# ホームと集計

[← 詳細設計に戻る](README.md)

- 作成日: 2027-01-02
- 状態: 確定
- 関連Issue: [#23](https://github.com/ootaka0129/Zenigraph/issues/23)（設計）、[#14](https://github.com/ootaka0129/Zenigraph/issues/14)（実装）
- 対応する要件: F-04、F-05、F-06、F-13（基準の切り替え）
- 関連資料: [共通の決まり](01_common.md)、[画面設計](../02_basic_design/02_screens.md)のS-01、[API設計](../02_basic_design/04_api.md)のA-01〜A-04、[確認項目](../04_test/05_summary.md)

入力項目と応答の形はAPI設計にあるため、ここには書かず、それをどう処理するかを書きます。例に使う金額は、すべて架空のものです。「実測」は、2027-01-02に一時的なプロジェクト、テスト用のデータベース、ブラウザ（Edge）で確かめた内容です。

## 1. クラス

`home` パッケージに置く。

| クラス | 役割 |
|---|---|
| `HomeController` | A-01。ホームのHTMLを返す |
| `SummaryController` | A-02〜A-04。集計をJSONで返す |
| `SummaryService` | 期間の計算、明細がない月の補完 |
| `SummaryMapper` | 集計のSQL |
| `Balance`、`CategoryTotals`、`CategoryTotal`、`Trend`、`TrendMonth` | JSONの形（`record`）。`CategoryTotal` は `CategoryTotals` に入れる1つのカテゴリ、`TrendMonth` は `Trend` に入れる1か月分。絞り込んだカテゴリは、`Trend` の中の `SelectedCategory` に入れる |
| `BalanceRecord`、`TrendRecord` | SQLの結果（`record`）。差額の計算と、月の補完の前の値 |

- 基準（`Basis`）は `entry` パッケージのものを使う
- 取り込みの状況は、`csvimport` の `ImportService` から、`ImportStatus`（取り込み元の名前と、最も新しい支払月）の一覧で取得する
- 金額の合計は `long` で扱う（K-16）
- `Trend` と `TrendMonth` の両方に `@JsonInclude(NON_NULL)` を付け、値がNULLの項目をJSONに含めない。絞り込まないときの `category` と、絞り込んだときの `income` を省くため。`Trend` だけに付けても、中の `TrendMonth` には効かない（実測）。`income` は、NULLを持てる `Long` とする

## 2. ホームの表示（A-01）

1. `month` がなければ、今月とする
2. `trendCategoryId` があれば、支出のカテゴリか調べる。違えば404とする
3. 明細と取り込み元が1件もなければ、案内だけを表示して終わる（K-07）
4. 取り込みの状況を取得して、HTMLを返す。3つの表の中身は含めない

### 明細と取り込み元があるか

```sql
SELECT
    EXISTS (
        SELECT
            1
        FROM
            entries e
        WHERE
            e.deleted_at IS NULL
    )
    OR EXISTS (
        SELECT
            1
        FROM
            import_sources s
    ) AS has_data
```

### 取り込みの状況

```sql
SELECT
    s.name AS source_name,
    max(i.payment_month) AS latest_month
FROM
    import_sources s
    LEFT JOIN imports i
        ON i.import_source_id = s.id
        AND i.canceled_at IS NULL
GROUP BY
    s.id,
    s.name
ORDER BY
    s.id
```

- `canceled_at IS NULL` は、`WHERE` ではなく `ON` に書く。`WHERE` に書くと、取り込みをすべて取り消した取り込み元が表示されなくなるため
- `latest_month` は、Mapperでは `LocalDate` で受け取る。`YearMonth` では受け取れないため（[CSVの取り込み](04_csv_import.md)の5章「支払月の型」）
- `latest_month` がNULLなら「まだ取り込んでいません」、あれば「2030年5月支払い分まで」と表示する
- 取り込み元が1件もなければ、取り込みの状況の枠を表示しない

### JavaScriptが動かない場合

3つの表の中身を取得できないため、表の代わりに、JavaScriptを有効にする案内を表示する。月の移動と、取り込みの状況は使える。

## 3. 集計（A-02〜A-04）

どの集計も、有効な明細だけを対象にする。列は、支払いベースなら `paid_on`、利用ベースなら `used_on` を、MyBatisの `<choose>` で切り替える。下のSQLは、支払いベースの例。

### 月の収支（A-02）

```sql
SELECT
    coalesce(sum(e.amount) FILTER (WHERE e.entry_type = 'INCOME'), 0) AS income,
    coalesce(sum(e.amount) FILTER (WHERE e.entry_type = 'EXPENSE'), 0) AS expense
FROM
    entries e
WHERE
    e.deleted_at IS NULL
    AND e.paid_on >= #{from}
    AND e.paid_on < #{to}
```

明細がない月の `sum` はNULLになるため、`coalesce` で0にする。差額はJavaで計算する。

### カテゴリ別の支出（A-03）

```sql
SELECT
    c.id AS category_id,
    c.name,
    sum(e.amount) AS total
FROM
    entries e
    INNER JOIN categories c
        ON c.id = e.category_id
WHERE
    e.deleted_at IS NULL
    AND e.entry_type = 'EXPENSE'
    AND e.paid_on >= #{from}
    AND e.paid_on < #{to}
GROUP BY
    c.id,
    c.name,
    c.sort_order
ORDER BY
    total DESC,
    c.sort_order
```

### 月ごとの推移（A-04）

```sql
SELECT
    CAST(date_trunc('month', CAST(e.paid_on AS timestamp)) AS date) AS month,
    coalesce(sum(e.amount) FILTER (WHERE e.entry_type = 'INCOME'), 0) AS income,
    coalesce(sum(e.amount) FILTER (WHERE e.entry_type = 'EXPENSE'), 0) AS expense
FROM
    entries e
WHERE
    e.deleted_at IS NULL
    AND e.paid_on >= #{from}
    AND e.paid_on < #{to}
    AND e.category_id = #{categoryId}    -- 絞り込むときだけ
GROUP BY
    month
ORDER BY
    month
```

- 期間は、`month` の11か月前の初日から、`month` の翌月の初日の前までとする
- `date_trunc` に渡す前に、`timestamp` に変える。`date` のまま渡すと、タイムゾーン付きの日時に変わり、結果が接続の設定に左右されるため
- SQLの結果には、明細がある月だけが入る。`SummaryService` で、ない月を0で補い、必ず12件にする
- 2000年1月から11月を表示すると、期間が1999年にかかる。その月は0で返す。年月の範囲（2000年から）は、受け取る値だけに適用する
- 5万件の明細で、推移のSQLは約1ミリ秒で終わる（実測）。集計した結果を保存する仕組みは作らない

### 計算の例

| 明細 | 利用日 | 支払日 | 金額 |
|---|---|---|---|
| 給与（手入力） | 2030-04-25 | 2030-04-25 | 250,000 |
| 食費（手入力） | 2030-04-01 | 2030-04-01 | 1,000 |
| 日用品（手入力） | 2030-04-30 | 2030-04-30 | 500 |
| 食費（CSV） | 2030-04-10 | 2030-05-05 | 3,000 |
| 日用品の返品（CSV） | 2030-04-10 | 2030-05-05 | -5,000 |
| 食費（削除済み） | 2030-04-02 | 2030-04-02 | 9,999 |

| 2030年4月の集計 | 支払いベース | 利用ベース |
|---|---|---|
| 収入 | 250,000 | 250,000 |
| 支出 | 1,500 | -500 |
| 差額 | 248,500 | 250,500 |
| 食費 | 1,000 | 4,000 |
| 日用品 | 500 | -4,500 |

### 一致するはずの値

同じ月と基準では、次の値が必ず同じになる。集計の誤りを見つけるために、テストで確かめる。

- 月の収支の支出 ＝ カテゴリ別の支出の合計 ＝ 推移のその月の支出
- 推移をすべての支出のカテゴリで1つずつ絞り込んだ合計 ＝ 絞り込まない推移の支出
- 月の収支 ＝ 明細の一覧に表示される、収入と支出それぞれの合計

## 4. 画面の動き（`static/js/home.js`）

### 状態の持ち方

画面の状態は、URLの6つの項目だけに持つ。表示は、必ずURLから作る。

| 操作 | 変わる項目 | 取り直すもの |
|---|---|---|
| 月を変える | `month` | 画面全体（ページを開き直す） |
| 収支の基準を変える | `balance` | 収支 |
| カテゴリ別の基準を変える | `category` | カテゴリ別 |
| 推移の基準を変える | `trend` | 推移 |
| カテゴリを押す（絞り込みなしから） | `trendBefore` に今の `trend`、`trend` に `category`、`trendCategoryId` | 推移 |
| 別のカテゴリを押す | `trend` に `category`、`trendCategoryId`。`trendBefore` は変えない | 推移 |
| 解除する、同じカテゴリを押す | `trend` を `trendBefore` に戻し、`trendBefore` と `trendCategoryId` を消す | 推移 |

- 月以外は `history.replaceState` でURLを書き換える。履歴が増えないため、「戻る」で前の画面に戻れる
- 前後の月へのリンクは、URLを書き換えるたびに作り直す。作り直さないと、月を移ったときに、画面を開いたときの基準に戻ってしまう

例: 推移が支払いベースのときに、利用ベースのカテゴリ別の支出で「食費」を押し、解除する。

| 操作 | `trend` | `trendBefore` | `trendCategoryId` |
|---|---|---|---|
| 最初 | `PAID` | なし | なし |
| 「食費」を押す | `USED` | `PAID` | 食費 |
| 「日用品」を押す | `USED` | `PAID` | 日用品 |
| 解除する | `PAID` | なし | なし |

### データの取得

- 3つの表は、同時に取得する。1つが失敗しても、ほかの表は表示する
- 表ごとに `AbortController` を持ち、取り直すときに前の要求を中止する。遅れて届いた古い応答で、新しい表示を上書きしないため
- 取得している間は、前の内容を残して薄く表示し、`aria-busy` を付ける。画面の高さが変わって、押す場所がずれるのを防ぐため
- 失敗したら「読み込めませんでした。」と再読み込みのボタンを表示する。中止した要求は、失敗として扱わない

### 月の収支

差額は、プラスなら `+137,680円`、マイナスなら `-1,200円`、0なら `0円` とする。色だけで区別しない。

### カテゴリ別の支出（K-50）

- カテゴリごとに `<button>` を作り、選んでいるものに `aria-pressed="true"` を付ける
- 棒の長さは、最も大きい合計を100%とする。合計が1円以上なら、最低でも1%とする。0以下なら棒を表示しない
- 名前は `textContent` で入れる

### 月ごとの推移

Chart.js 4.6.5の棒グラフを使う。`dist/chart.umd.min.js` を `static/vendor/chart.js/` に置き、外部のサイトから読み込まない。MITライセンスの表記は、ファイルの先頭に含まれている。

| 設定 | 値 | 理由 |
|---|---|---|
| 縦軸の最小 | 0 | 0以下の月の棒を表示しない。値はそのまま渡せば、棒だけが消え、吹き出しには `-20,000` と出る（実測） |
| 縦軸の最大 | 目盛りの間隔の5倍 | 表示する値に合わせる |
| 吹き出し | 月ごとにまとめる。棒の上でなくても表示する。`includeInvisible` を有効にする | 棒がない月でも、金額を見られるようにする。有効にしないと、0円より小さい月で、隣の月の金額が出る（実測） |
| 動き | なし | 切り替えたときに、すぐ読めるようにする |
| 凡例 | 使わない | HTMLで表示する |
| 色 | CSSの変数から取得する | ほかの部分と色をそろえる |

目盛りの間隔は、最大の値（1,000円未満なら1,000円）を5で割り、それ以上で最も小さい、1、2、5、10に10の累乗を掛けた数とする。

| 最大の値 | 間隔 | 縦軸の最大 |
|---|---|---|
| 250,000 | 50,000 | 250,000 |
| 251,000 | 100,000 | 500,000 |
| 15,040 | 5,000 | 25,000 |
| 0以下 | 200 | 1,000 |

- グラフの `canvas` には、`role="img"` と、内容を表す `aria-label` を付ける。金額は「表で見る」の表で読めるようにする
- 取り直すときは、グラフを作り直さず、データと縦軸を入れ替えて `update()` を呼ぶ
- 「4月の明細を見る」のリンクは、表示中の月、推移の基準、選んだカテゴリから作る
- カテゴリを解除したら、押していたカテゴリのボタンにフォーカスを戻す。その月にそのカテゴリがなければ、先頭のボタンに移す。ボタンが1つもないか、読み込めずに隠れていれば、推移の見出しに移す
- カテゴリ別の支出を表示し直すときに、カテゴリのボタンにフォーカスがあれば、同じカテゴリの新しいボタンに移す。なければ先頭のボタンに、1つもなければカテゴリ別の支出の見出しに移す
- 表の中身と、読み込めなかった案内は、どちらか一方だけを表示する。隠すほうにフォーカスがあれば、その表の見出しに移す。再読み込みに成功したときと、取り直しに失敗したときに起こる
- 絞り込んでいるのに推移を取得できないときは、カテゴリ別の支出で取得した名前を見出しに使う。どのカテゴリで絞り込んでいるかが分かるようにするため
