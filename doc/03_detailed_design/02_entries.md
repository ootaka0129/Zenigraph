# 明細の登録と一覧

[← 詳細設計に戻る](README.md)

- 作成日: 2027-01-02
- 状態: 確定
- 関連Issue: [#23](https://github.com/ootaka0129/Zenigraph/issues/23)（設計）、[#11](https://github.com/ootaka0129/Zenigraph/issues/11)（実装）
- 対応する要件: F-01、F-02、F-03、F-10（記録する側）、F-12、F-13（手入力）、F-14
- 関連資料: [共通の決まり](01_common.md)、[画面設計](../02_basic_design/02_screens.md)のS-02とS-03、[API設計](../02_basic_design/04_api.md)のA-05〜A-12、[確認項目](../04_test/02_entries.md)

入力項目の決まりとメッセージはAPI設計にあるため、ここには書かず、それをどう処理するかを書きます。例に使う店名と金額は、すべて架空のものです。「実測」は、2027-01-02に一時的なプロジェクトとテスト用のデータベースで確かめた内容です。

## 1. クラス

### `entry` パッケージ

| クラス | 役割 |
|---|---|
| `EntryController` | A-05〜A-11。画面の表示と移動 |
| `ShopController` | A-12。店名の候補をJSONで返す |
| `EntryService` | 確認、登録、変更、削除、検索 |
| `EntryMapper` | `entries` のSQL |
| `Entry` | 取得した明細（`record`）。カテゴリ名と取り込み元の名前も持つ。`importId` があればCSVの明細 |
| `EntryForm` | 手入力の入力内容（A-07、A-09） |
| `ImportedEntryForm` | CSVの明細の入力内容（A-10）。カテゴリと備考だけを持つ |
| `ListFilter` | 戻り先の一覧の絞り込み（5章） |
| `PaymentMethod`、`Basis` | 支払方法、基準の選択肢（`enum`） |

### `category` パッケージ

| クラス | 役割 |
|---|---|
| `Category` | カテゴリ（`record`） |
| `EntryType` | 区分の選択肢（`enum`） |
| `CategoryService` | カテゴリの一覧と検索、店名とカテゴリの記録 |
| `CategoryMapper` | `categories` と `shop_categories` のSQL |

`EntryType` はカテゴリでも使うため、`category` パッケージに置く。`entry` に置くと、`category` から `entry` を使うことになり、パッケージの向きが逆になる。

## 2. 一覧（A-05）

### 処理

1. `month` がなければ、`Clock` から今月を求める
2. `categoryId` があり、そのカテゴリが存在しなければ404とする
3. 明細を取得して表示する

### SQL

```sql
SELECT
    e.id,
    e.entry_type,
    e.used_on,
    e.paid_on,
    e.amount,
    e.shop_name,
    e.payment_method,
    e.category_id,
    c.name AS category_name,
    e.note,
    e.import_id,
    s.name AS source_name
FROM
    entries e
    INNER JOIN categories c
        ON c.id = e.category_id
    LEFT JOIN imports i
        ON i.id = e.import_id
    LEFT JOIN import_sources s
        ON s.id = i.import_source_id
WHERE
    e.deleted_at IS NULL
    AND e.paid_on >= #{from}             -- 利用ベースでは e.used_on
    AND e.paid_on < #{to}                -- 利用ベースでは e.used_on
    AND e.category_id = #{categoryId}    -- 指定した場合だけ
ORDER BY
    e.used_on DESC,
    e.id DESC
```

- `from` は月の初日、`to` は翌月の初日
- 手入力の明細には取り込みがないため、`LEFT JOIN` を使う
- 基準の列の名前は、MyBatisの `<choose>` で切り替える。列の名前を文字列として埋め込まない
- 1件の取得、重複の確認でも、同じ `SELECT` と `deleted_at IS NULL` を使い回す

### 表示

| 内容 | 決まり |
|---|---|
| 日付 | `2030/04/13` |
| 金額 | 3桁ごとに「,」を付け、「円」を付ける。マイナスは `-1,200円` |
| 入力元 | 取り込み元の名前。なければ「手入力」 |
| 店名、備考がない | 空欄 |
| 前後の月へのボタン | 2000年1月では前、2099年12月では次を押せなくする |
| カテゴリの絞り込み | 支出と収入に分けて表示する |
| 削除のボタン | 手入力の明細だけに表示する |

年月、基準、カテゴリを変えると、GETで画面を開き直す。明細を表示し直す処理をJavaScriptでは作らない。

## 3. 登録（A-06、A-07）

```mermaid
flowchart TD
    P[POST /entries] --> B[型を変換し、前後の空白を除く]
    B --> V[1項目ごとの確認]
    V --> S[支払方法、カテゴリ、長い数字の確認]
    S --> E{誤りがある}
    E -- はい --> F[200 入力を残して表示し直す]
    E -- いいえ --> N{備考がある}
    N -- はい --> I[登録する]
    N -- いいえ --> D{同じ明細がある}
    D -- はい --> W[200 警告と同じ明細を表示し、備考を必須にする]
    D -- いいえ --> I
    I --> R[302 利用日の月の一覧へ]
```

### 確認

| 順番 | 場所 | 内容 |
|---|---|---|
| 1 | 型の変換 | 区分、日付、金額、支払方法、カテゴリを変換できない |
| 2 | `EntryForm` の注釈 | 必須、日付の範囲、金額が1以上、文字数 |
| 3 | `EntryService` | 支出なのに支払方法がない |
| 4 | `EntryService` | カテゴリが存在しない、または区分が違う。区分かカテゴリが誤りなら確認しない |
| 5 | `EntryService` | 店名と備考に長い数字がある |
| 6 | `EntryService` | 備考がなく、同じ明細がある。1〜5に誤りがあれば確認しない |

- 3〜6は `EntryService` の1つのメソッドにまとめ、登録と編集の両方で使う。結果として、見つかった同じ明細の一覧を返す（なければ空）
- `EntryForm` の区分には、初期値を持たせない。初期値があると、区分が送られなかったときに、誤りにならず支出として登録されるため。「支出」の初期表示は、A-06の処理で値を入れる
- 支払方法は、区分が収入のときは `EntryForm` がNULLを返す。画面の切り替えで残った値を保存しないため。収入の支払方法は制約（`entries_manual_payment_method_check`）でも拒否される（実測）

### 変換の結果（実測）

Springの標準の変換を使う。画面は `type="number"` と `type="date"` のため、表の下側の値は通常の操作では送られない。

| 項目 | 受け付ける | 誤りになる |
|---|---|---|
| 金額 | `1350`、` 1350 `、`１３５０`（全角） | `1,350`、`13.5`、`1e3`、`2147483648` |
| 日付 | `2030-04-13` | `2030-02-30`、`2030/04/13`、`2030-4-1` |
| 選択肢 | `INCOME` | `income` |

- 空文字は、どの項目も誤りではなくNULLになる。そのため、必須の確認は注釈で行う
- 変換の誤りと必須の誤りは、同じメッセージにする（例: 金額は、どちらも「金額は1円以上の整数で入力してください。」）

### 備考の改行

備考は、前後の空白を除く前に、改行を `LF` の1文字にそろえる。ブラウザは改行を1文字と数えて500文字に制限するが、送るときは `CRLF` の2文字に変える。そのまま数えると、画面では入力できた備考が、サーバーで誤りになる。

### 同じ明細の検索（F-12）

`SELECT` と `FROM` は、2章の一覧と同じものを使う。

```sql
WHERE
    e.deleted_at IS NULL
    AND e.entry_type = #{form.entryType}
    AND e.used_on = #{form.usedOn}
    AND e.amount = #{form.amount}
    AND e.shop_name IS NOT DISTINCT FROM #{form.shopName,jdbcType=VARCHAR}
    AND e.id <> #{excludedId}    -- 編集のときだけ
ORDER BY
    e.id
```

- 店名は `IS NOT DISTINCT FROM` で比べる。どちらもNULLの場合も同じとみなすため（実測）
- 店名は保存時と同じく、前後の空白だけを除いて比べる。全角と半角、大文字と小文字は区別する（D-07）

| 登録済みの明細 | 入力 | 備考 | 結果 |
|---|---|---|---|
| 4/13 1,350円 見本青果店 | 4/13 1,350円 見本青果店 | なし | 警告 |
| 同上 | 同上 | 空白だけ | 警告 |
| 同上 | 同上 | 2回目の買い物 | 登録する |
| 同上 | 4/13 1,350円 店名なし | なし | 登録する |
| 4/13 1,350円 店名なし | 4/13 1,350円 店名なし | なし | 警告 |
| 同上（削除済み） | 4/13 1,350円 店名なし | なし | 登録する |
| CSVの 4/13 1,350円 見本青果店 | 4/13 1,350円 見本青果店 | なし | 警告 |

### 保存

- `paid_on` には `used_on` と同じ値を入れる（F-13）
- 新しい登録では、店名とカテゴリを記録しない（F-10）
- 登録は1つのSQLで済むため、`@Transactional` を付けない
- 成功したら、利用日の月の一覧へ移動する。基準とカテゴリは付けない

## 4. 編集と削除（A-08〜A-11）

### 編集画面（A-08）

有効な明細を `id` で取得し、なければ404とする。`importId` の有無で、表示するテンプレートと送り先を変える。

| 明細 | テンプレート | 送り先 |
|---|---|---|
| 手入力 | `entries/form.html`（登録と共用） | A-09 |
| CSV | `entries/imported-form.html` | A-10 |

### 変更（A-09、A-10）

```mermaid
sequenceDiagram
    participant C as EntryController
    participant S as EntryService
    participant D as データベース
    C->>S: 明細を取得（種類が違えば404）
    C->>S: 入力の確認
    Note over C: 誤りがあれば200で表示し直す
    C->>S: 変更
    rect rgb(60, 60, 60)
        Note over S,D: 1つのトランザクション
        S->>D: 変更前の明細を取得
        S->>D: 明細を更新（0件なら404）
        S->>D: 条件に合えば、店名とカテゴリを記録
    end
    C-->>C: 302 元の一覧へ
```

- 入力の確認より先に明細を調べる。対象がないときは、入力の誤りではなく404を返すため
- 更新の条件に、手入力は `import_id IS NULL`、CSVは `import_id IS NOT NULL` と、`deleted_at IS NULL` を入れる。確認の後に別のタブで削除された場合も、0件になり404となる
- 手入力の更新では、`paid_on` にも新しい利用日を入れる。CSVの更新では、`category_id`、`note`、`updated_at` だけを変える

### 店名とカテゴリの記録（F-10）

次のすべてに当てはまるときだけ記録する。

- 変更の前後がどちらも支出
- カテゴリが変わった
- 変更後の店名がある

```sql
INSERT INTO shop_categories (
    shop_name,
    category_id
)
VALUES
    (#{shopName}, #{categoryId})
ON CONFLICT (shop_name) DO UPDATE
SET
    category_id = EXCLUDED.category_id
```

| 変更前 | 変更後 | 記録 |
|---|---|---|
| 見本青果店、未分類 | 見本青果店、食費 | 見本青果店 → 食費 |
| 見本青果店、未分類 | 架空書店、娯楽 | 架空書店 → 娯楽 |
| 見本青果店、食費 | 架空書店、食費 | しない（カテゴリが同じ） |
| 店名なし、未分類 | 店名なし、食費 | しない |
| 収入 | 支出 | しない |

記録しても、登録済みのほかの明細のカテゴリは変えない。

### 削除（A-11）

1. 手入力の有効な明細を取得する。なければ404とする。戻り先を決めるために支払日を使う
2. `deleted_at` と `updated_at` に `now()` を入れる。更新が0件なら404とする

備考や店名は残す。削除した明細を戻す画面は作らない。

## 5. 元の一覧に戻る（K-41）

`ListFilter` は、`listMonth`、`listBasis`、`listCategoryId` を**文字列のまま**受け取る。年月や数の型で受け取ると、値が壊れているときに保存の前で400になり、入力した内容が失われるため。

戻り先は、保存か削除が成功した後に、次のように決める。

| 条件 | 戻り先 |
|---|---|
| `listMonth` と `listBasis` が正しく、`listCategoryId` がないか、存在するカテゴリ | `/entries?month={listMonth}&basis={listBasis}&categoryId={listCategoryId}` |
| それ以外 | `/entries?month={支払日の月}&basis=PAID` |

- 支払日は、変更では保存した後の値、削除では削除した明細の値を使う
- 絞り込みを保つため、日付やカテゴリを変えた明細は、戻った一覧に表示されないことがある。「未分類」を続けて直すための動きで、誤りではない
- 編集画面の「一覧に戻る」のリンクも、同じ決まりで作る。入力の誤りで表示し直すときも、3つの値を隠し項目で保つ
- 新しい登録の「一覧に戻る」は、`/entries` とする

## 6. 店名の候補（A-12）

```sql
SELECT
    e.shop_name
FROM
    entries e
WHERE
    e.deleted_at IS NULL
    AND e.entry_type = #{entryType}
    AND e.shop_name IS NOT NULL
GROUP BY
    e.shop_name
ORDER BY
    max(e.used_on) DESC,
    e.shop_name
```

`SELECT DISTINCT` では最後に使った日で並べられないため、`GROUP BY` を使う（K-43）。

## 7. 画面の動き（`static/js/`）

| ファイル | 内容 |
|---|---|
| `common.js` | 送信したらボタンを押せなくする。「戻る」で復元された画面では、ボタンを戻し、一覧とホームは読み込み直す。削除の確認 |
| `entry-form.js` | 区分の切り替え、店名の候補 |

### 区分の切り替え

- カテゴリは、支出と収入の両方をHTMLに含め、選んだ区分だけを表示する。隠した側は `disabled` にして、選択も外す
- 収入のときは、支払方法を隠して `disabled` にし、「店名」を「収入元」に変える
- 切り替えたら、店名の候補を取り直す。入力済みの店名は消さない

### 店名の候補

- 入力した文字を含む候補だけを表示する。大文字と小文字は区別しない
- 取得している間に区分が変わった場合は、古い応答を使わない
- 取得できない場合は、候補を出さず、メッセージも出さない。店名は自由に入力できるため
- 日本語の変換中（`isComposing`）のキー操作は、候補の選択に使わない。変換を決めるEnterで、候補が選ばれるのを防ぐため
- 候補を選ぶ処理には、`click` ではなく `mousedown` を使う。先に入力欄からフォーカスが外れて、候補が閉じてしまうため
- Enterは、候補を選んでいるときだけ決定に使い、それ以外は通常の送信とする

JavaScriptが動かない場合は、両方の区分の項目が表示され、候補は出ない。サーバーの確認は同じため、誤った組み合わせは登録されない。

## 8. 退避してある実装から直すところ

#11の実装は途中まで終わっている。この設計に合わせて、次を直す。

- `EntryForm` の区分の初期値をなくす
- 備考の改行をそろえる
- 戻り先を `ListFilter` で決め、一覧の条件を保つ
- 店名の候補を `/api/shops` に移し、並び順を変える
- 存在しないカテゴリでの絞り込みを404にする
- ControllerからMapperを直接呼ばず、`CategoryService` を通す
- `EntryType` を `category` に移し、今日の日付を `Clock` から求める
- 1項目に表示する誤りを1つにする
- 見た目をモックに合わせ、カテゴリをボタンにする
- テーブルを作るSQLを、テーブル設計の名前と文字数の上限に合わせる
- MapperのSQLを、共通の決まりの「SQLの書き方」に合わせる
