# 共通の決まり

[← 詳細設計に戻る](README.md)

- 作成日: 2027-01-02
- 状態: 確定
- 関連Issue: [#23](https://github.com/ootaka0129/Zenigraph/issues/23)
- 関連資料: [API設計](../02_basic_design/04_api.md)、[テーブル設計](../02_basic_design/03_tables.md)、[設計の課題一覧](../02_basic_design/05_design_issues.md)、[確認項目](../04_test/01_common.md)

すべての機能に共通する、プログラムの分け方と処理の決まりをまとめた資料です。機能ごとの処理は、別の資料に書きます。

「実測」と書いた内容は、2027-01-02に一時的なプロジェクトとテスト用のデータベースで動かして確かめたものです。

## 1. パッケージの分け方

`com.zenigraph` の下を、機能ごとに分ける（K-35）。

| パッケージ | 役割 | 担当するURL |
|---|---|---|
| `common` | 安全の確認、エラー、時刻、文字列など、共通の処理 | `/error` |
| `category` | カテゴリ、店名とカテゴリの記録 | なし |
| `entry` | 明細の登録、編集、削除、一覧、店名の候補 | A-05〜A-12 |
| `source` | 取り込み元と除外条件の設定 | A-20〜A-24 |
| `csvimport` | CSVの読み取り、確認、登録、履歴、取り消し | A-13〜A-19 |
| `home` | ホームと集計 | A-01〜A-04 |

`import` はJavaの予約語でパッケージ名に使えないため、`csvimport` とする。

### 使ってよい向き

矢印の先のパッケージだけを使える。`common` は、すべてのパッケージから使える。

```mermaid
flowchart LR
    home --> csvimport
    home --> entry
    home --> category
    csvimport --> source
    csvimport --> entry
    csvimport --> category
    entry --> category
```

- 逆向きには使わない。互いに使い合うと、片方だけを直したりテストしたりできなくなるため
- 明細の一覧に出す取り込み元の名前は、`entry` のSQLでテーブルを結合して取得する。`entry` から `source` のクラスは使わない

## 2. クラスの役割

```mermaid
flowchart LR
    B[ブラウザ] --> F[Filter] --> C[Controller] --> S[Service] --> M[Mapper] --> D[(PostgreSQL)]
    C --> T[Thymeleaf]
```

| 種類 | 行うこと | 行わないこと |
|---|---|---|
| Filter | 安全の確認、応答ヘッダー、最後のエラー処理 | 機能ごとの処理 |
| Controller | 入力を受け取る、Serviceを呼ぶ、表示する画面か移動先を決める | Mapperを直接呼ぶ、業務の判断 |
| Service | データベースを使う確認、計算、登録。トランザクションの範囲を決める | 画面やHTTPの扱い。対象がないときに404の例外を投げることだけは行う |
| Mapper | SQLを1つ実行する。SQLはXMLに書く | 判断 |

- 入力は `〜Form`、データベースから取得した内容は `record` で表す
- ほかのパッケージの処理は、ServiceかMapperを通して使う。Controllerは使わない
- SQLの値は必ず `#{}` で渡す。文字列をそのまま埋め込む `${}` は使わない。利用者の入力がSQLとして実行されるのを防ぐため

### Javaの書き方

同じことは、プロジェクトのすべてのコードで同じ書き方にする。書き方が混ざると、違いに意味があるのか迷うため。

| 対象 | 書き方 | 理由 |
|---|---|---|
| 使う部品（ServiceやMapperなど）の受け取り | 項目を `private final` にし、クラスに `@RequiredArgsConstructor` を付ける | 受け取って入れるだけのコンストラクターを書かずに済む。`@AllArgsConstructor` は、受け取る必要のない項目まで含めるため使わない |
| 入力の `〜Form` | クラスに `@Getter` と `@Setter` を付ける。値を整える、条件で値を変えるなどの処理があるものだけ、手で書く | 手で書いてあるものが、特別な処理だと分かる |
| 変わらない内容 | `record`。Lombokは付けない | Javaの機能だけで足りる |
| ControllerのURL | 共通の部分をクラスの `@RequestMapping` に、続きを `@GetMapping` と `@PostMapping` に書く。移動先などでも使うURLは、定数にして両方で使う | 共通の部分を1か所に書ける |
| 2つ以上のSQLで更新する処理 | Serviceのメソッドに `@Transactional`（3章） | 途中で失敗したときに、一部だけが残らない |
| テストのクラス（`〜Test`）での部品の受け取り | 項目に `@Autowired` | SpringではなくJUnitが作るため。Springが作るテスト用の部品は、ほかの部品と同じ書き方にする |

- **使ってよいLombokの機能**: `@RequiredArgsConstructor`（公開の範囲を決める `AccessLevel` を含む）と、クラスに付ける `@Getter`、`@Setter` だけとする。ほかを使うと、自動テスト（T-C37）が失敗する。使わないものを並べるだけでは、並べ忘れたものが混ざるため
- 特に `@Data`、`@ToString`、`@Value`、`@Builder` は、すべての項目を文字にする処理を作るため、店名や金額がログに出るおそれがある。`@AllArgsConstructor` と `@SneakyThrows` も合わせて、`lombok.config` でビルドの始めに止める
- `record` も、そのままログに渡すとすべての項目が出る。ログには渡さず、`id` と件数だけを書く（6章）
- URLが1つだけか、共通の部分がないControllerには、クラスの `@RequestMapping` を付けず、メソッドにURLをすべて書く
- エラー画面（`ErrorPageController`）だけは、どのHTTPメソッドでも表示するため、メソッドに `@RequestMapping` を付ける
- 受け取った値から別の値を作るなど、入れるだけでない処理があるコンストラクターは、手で書く
- 部品を作らせないための空の `private` のコンストラクターは、そのまま手で書く
- **Serviceのインターフェース**: 実装が2つ以上になったときに作る。1つだけのときは、クラスをそのまま使う。入れ替える相手がなければ、分けても結合はほとんど弱くならず、変更のたびに2つのファイルを直すことになるため。`@Transactional` とテストでの差し替えは、クラスのままでも使える

### SQLの書き方

設計書とMapperのXMLの両方で、次の形にそろえる。

```sql
SELECT
    e.id,
    e.used_on,
    c.name AS category_name
FROM
    entries e
    INNER JOIN categories c
        ON c.id = e.category_id
    LEFT JOIN imports i
        ON i.id = e.import_id
WHERE
    e.deleted_at IS NULL
    AND e.used_on >= #{from}
ORDER BY
    e.used_on DESC,
    e.id DESC
```

- `SELECT`、`FROM`、`WHERE`、`GROUP BY`、`ORDER BY`、`SET` の後は改行し、中身を4文字下げる。`SELECT` が1項目だけの場合も同じとする
- 項目は1行に1つとし、「,」は行の終わりに付ける。`INSERT` の項目も同じとする
- `JOIN` は `INNER JOIN` か `LEFT JOIN` と書き、`ON` は次の行に下げる
- 条件は1行に1つとし、`AND` は行の始めに置く
- 命令と関数のうち、`SELECT` や `JOIN` などの命令は大文字、`count` や `now` などの関数と、テーブルや項目の名前は小文字にする

## 3. トランザクション

- 2つ以上のSQLで更新する処理は、Serviceのメソッドに `@Transactional` を付け、途中で失敗したらすべて取り消す
- 1つのSQLだけの更新と、読み取りだけの処理には付けない
- 更新の対象は、SQLの条件で絞る（例: 手入力で、削除されていない明細）。更新した件数が0件なら、404とする。先に調べてから更新すると、その間に別のタブで削除された場合に対応できないため
- 一意制約の違反（`DuplicateKeyException`）を画面のメッセージに変えるときは、`@Transactional` のメソッドの外で受け取る。PostgreSQLでは、違反が起きたトランザクションの中で続きのSQLを実行できないため

| 処理 | 1つのトランザクションに含めるもの |
|---|---|
| 明細の変更（A-09、A-10） | 明細の更新、店名とカテゴリの記録 |
| CSVの登録（A-17） | 重なりの再確認、取り込み、明細、店名とカテゴリの記録 |
| 取り込みの取り消し（A-19） | 取り込みと、含まれる明細の論理削除 |
| 取り込み元の保存（A-22、A-24） | 取り込み元と除外条件 |

## 4. 要求を受けてから返すまで

```mermaid
flowchart TD
    R[要求] --> H[応答ヘッダーを付ける]
    H --> HO{Hostは localhost か 127.0.0.1}
    HO -- いいえ --> E403[403]
    HO -- はい --> M{GET か HEAD}
    M -- はい --> C[Controller]
    M -- いいえ --> O{同じ画面からの送信}
    O -- いいえ --> E403
    O -- はい --> C
    C -- 成功 --> OK[HTML / JSON / 302]
    C -- 例外 --> A[状態コードを決めて、ログに残す]
    A --> ER["/error で応答を作る"]
    E403 --> ER
```

### 安全の確認

決まりはAPI設計の「安全のための決まり」のとおり。1つのFilter（`RequestGuardFilter`）で、いちばん先に行う。Spring MVCのInterceptorを使わないのは、静的なファイルや存在しないURLも含めて、必ず通すため。

1. 3つの応答ヘッダーを付ける。CSSや画像にも付くが、自分のPCの中だけの通信なので、毎回読み直しても問題ない
2. `Host` のホスト名を調べる。ポート番号は比べない。拒否したときはCSSも403になるため、エラー画面は見た目が付かず、文言だけになる
3. GETとHEAD以外は、次の順に調べる

| `Sec-Fetch-Site` | `Origin` | 結果 |
|---|---|---|
| `same-origin`、`none` | 調べない | 受け付ける |
| 上以外の値 | 調べない | 403 |
| なし | なし | 受け付ける |
| なし | `http://` + `Host` の値と一致 | 受け付ける |
| なし | 上以外（`null` を含む） | 403 |

### Cookieとセッション

| 設定 | 値 | 理由 |
|---|---|---|
| `server.servlet.session.cookie.name` | `ZENIGRAPH_SESSION` | `localhost` のCookieは、ポートが違うアプリとも共有されるため |
| `server.servlet.session.cookie.http-only` | `true` | JavaScriptから読めないようにする |
| `server.servlet.session.cookie.same-site` | `strict` | ほかのサイトからの要求に付けない |
| `server.servlet.session.tracking-modes` | `cookie` | URLにセッションの番号を付けない |
| `server.servlet.session.timeout` | `30m` | 取り込みの確認の期限（K-25） |
| `server.servlet.session.persistent` | `false` | 確認中のCSVの内容を、終了時にディスクへ書き出さない（K-30） |

## 5. エラー

### 処理の流れ

状態コードを決める場所と、応答を作る場所を分ける。HTMLとJSONの出し分けを1か所にまとめるため。

| クラス | 役割 |
|---|---|
| `ErrorHandler`（`@ControllerAdvice`） | Controllerまでの処理で起きたすべての例外を受け取り、`ErrorReporter` に渡す |
| `ErrorReporter` | 例外から状態コードを決めてログに残し、`sendError` を呼ぶ。記録と応答の片方を忘れたり、2か所で決め方がずれたりしないよう、この処理を1つにまとめる |
| `RequestGuardFilter` | 画面を作る途中など、`ErrorHandler` に届かない例外を受け取り、同じ `ErrorReporter` に渡す |
| `ErrorPageController`（`ErrorController`） | `/error` で応答を作る。元のURLが `/api/` で始まればJSON、それ以外は共通のエラー画面を返す |

画面は、すべて作り終えてから送る（`spring.thymeleaf.servlet.produce-partial-output-while-processing=false`）。標準の設定では作った分から送るため、途中で失敗すると、状態コードが200のまま画面が途中で切れる（実測）。一部の明細が欠けた一覧を、正しい内容と見間違えるおそれがある。

### 例外と状態コード

上から順に当てはめる。例外は、原因（`getCause()`）も順にたどって調べる。

| 例外 | 状態コード |
|---|---|
| `SQLException` で、`SQLState` が `08` か `57P` で始まる | 503 |
| `ErrorResponse` を実装する例外（`ResponseStatusException`、必要な値がない、URLがない、メソッドが違う、など） | その例外が持つ値 |
| `TypeMismatchException`（年月、基準、`id` などを変換できない） | 400 |
| Tomcatの `InvalidParameterException`（`?month=%zz` のような壊れた値） | 400 |
| `MultipartException`（ファイルを送る形式が壊れている。大きすぎる場合はCSVの取り込みの2章） | 400 |
| 上のどれでもない | 500 |

- データベースにつながらないときの例外は、トランザクションの有無で種類が変わる（`MyBatisSystemException` と `CannotCreateTransactionException`）。どちらも原因をたどると `SQLState` が `08001` の例外があるため、種類ではなく `SQLState` で見分ける（実測）。`57P` は、データベースが停止の途中にあるときなどの値
- 接続を待つ時間は3秒とする（`spring.datasource.hikari.connection-timeout=3000`）
- 対象がないときは、Serviceで `ResponseStatusException(NOT_FOUND)` を投げる
- URLの `id` は `{id:\d{1,18}}` と書き、数字以外と、`bigint` に入らない桁数を404にする（実測）
- `/a|b` のように、URLとして正しくない文字を含む要求は、アプリに届く前にTomcatが400を返す。この場合だけは、共通のエラー画面にも `/api/` のJSONにもならない（実測）。画面の操作では起こらず、家計の内容も含まれないため、そのままとする

### 表示する文言

| 状態コード | 見出し | 説明 | JSONの `detail` |
|---|---|---|---|
| 400 | 表示できませんでした | URLの年月などが正しくない可能性があります。メニューから開き直してください。 | URLの値が正しくありません。 |
| 403 | この操作は受け付けられません | ほかのサイトからの操作を防ぐため、止めました。アドレスを localhost に直して開き直してください。 | この操作は受け付けられません。 |
| 404 | ページが見つかりません | URLが違うか、明細が削除された可能性があります。 | 見つかりません。 |
| 405 | このページは直接開けません | 入力の途中の画面を開き直した可能性があります。メニューから開き直してください。 | このメソッドは使えません。 |
| 503 | データベースにつながりません | Docker Desktopとデータベースが起動しているか確認してから、もう一度開いてください。 | データベースにつながりません。 |
| 500と、表にないもの | エラーが発生しました | 時間をおいて、もう一度試してください。続く場合は、アプリを起動し直してください。 | エラーが発生しました。 |

- 表にない400番台（例: 415）は400、500番台は500の文言を使う。状態コードは変えない
- エラー画面では、データベースを使わない。データベースにつながらないときにも表示するため
- JSONは、`type`、`title`、`status`、`detail` の4項目だけを持つ `record` で返す。Springの `ProblemDetail` をそのまま返すと、`type` がなく、`instance` が `/error` になり、API設計の形と合わないため（実測）

## 6. ログ

店名、金額、備考、CSVの中身、入力された値を、ログに残さない（K-33）。例外のメッセージには、これらが含まれることがある。

| 出る場所 | 含まれるもの（実測） | 対策 |
|---|---|---|
| 制約違反の例外 | 登録しようとした行のすべての値 | 接続の設定 `spring.datasource.hikari.data-source-properties.logServerErrorDetail=false` |
| PostgreSQLのログ（`docker logs`） | 同じく、行のすべての値 | `docker/` の2つの設定で、起動時に `-c log_error_verbosity=terse` を付ける |
| Springの警告 | URLや入力の、変換できなかった値 | `ErrorHandler` がすべての例外を先に受け取るため、出なくなる |
| Thymeleafのエラー | 例外のメッセージ | `logging.level.org.thymeleaf.TemplateEngine=OFF`。`RequestGuardFilter` が代わりに残す |
| MyBatisの `DEBUG` | SQLに渡した値 | ログのレベルを `INFO` より細かくしない |

### 残す内容

例外のメッセージは、どの状態コードでも残さない。

| 状態コード | レベル | 内容 |
|---|---|---|
| 400番台 | `WARN` | 状態コード、メソッド、URLの型（例: `/entries/{id}/edit`）、例外のクラス名 |
| 503 | `WARN` | 上の項目と、`SQLState` |
| 500番台（503を除く） | `ERROR` | 上の項目と、原因を含むすべての例外のクラス名と発生した場所。画面を作る途中のエラーでは、テンプレートの名前と行番号 |

- URLは、受け取ったままではなく、プログラムに書いた型を残す。型がない場合（存在しないURLなど）は `-` とする
- 機能の中でログを残すときは、明細や取り込みの `id` と件数だけを使う

## 7. 入力の確認

### 2つの受け取り方

| 受け取り方 | 誤りがあるとき | 使う場所 |
|---|---|---|
| `@RequestParam`、`@PathVariable` | 400か404 | URLの値 |
| `〜Form` と `BindingResult` | 200で元の画面を表示し、項目の下に理由を出す | フォーム |

フォームでは、`BindingResult` を必ず `〜Form` の直後の引数に置く。離れていると、誤りが400になるため。

### フォームの確認の順番

1. 型の変換（日付、数、選択肢）
2. 1項目だけで判断できる確認。`〜Form` にBean Validationの注釈（`@NotNull`、`@Size` など）を付ける
3. 複数の項目やデータベースを使う確認。Serviceで行い、`Errors` に加える

1で誤りになった項目には、2以降の誤りを重ねて表示しない。1項目に表示する理由は1つとする。

### 共通の処理

| 処理 | 決まり |
|---|---|
| 前後の空白 | 全角の空白、改行、タブ、ノーブレークスペース（U+00A0など）も含めて除く。標準の `strip()` はノーブレークスペースを除かず、見た目が同じ店名が別の店名になって、重複の警告が出ないため、使わない。空になったらNULLとする。文字数を数える前に行う |
| 長い数字 | 全角を半角にそろえてから、数字が14桁以上続くものを誤りとする。間の空白とハイフン（全角を含む）は無視する（K-32）。空白の範囲は「前後の空白」と同じにする。改行で区切ったものと、ハイフンの代わりに長音記号（`ー`）で区切ったものも、カード番号を見逃さないように、同じく無視する |
| 年月 | `yyyy-MM` だけを受け付け、2000-01〜2099-12の範囲外は変換の誤りとする。変換の処理を1つ作り、URLとフォームの両方で使う。標準の変換は `1999-12` も受け付けるため（実測） |
| 文字数 | Javaの `length()` で数える。絵文字などは2文字と数えるため、データベースの上限を超えることはない |

長い数字の例（すべて架空の値）:

| 入力 | 桁数 | 結果 |
|---|---|---|
| `1234567890123` | 13 | 受け付ける |
| `12345678901234` | 14 | 誤り |
| `1234-5678-9012-3456` | 16 | 誤り |
| `１２３４　５６７８　９０１２　３４` | 14 | 誤り |
| `1234ー5678ー9012ー34` | 14 | 誤り |
| `注文1234567 電話7654321` | 7と7 | 受け付ける |

### 文言

- 画面の文言とメッセージは、すべて `messages.properties` に書く。プログラムとテンプレートには、キーだけを書く
- キーは `機能.項目.内容` とする（例: `entry.amount.invalid`）。共通のものは `common.`、エラー画面は `error.` で始める
- 完了のメッセージは、キーと件数だけを `RedirectAttributes` のフラッシュ属性で渡す。移動先で1回だけ表示され、URLには残らない

## 8. 日付と時刻

- 「今日」と「今月」は、日本時間に固定した `Clock` から求める（K-34）。`LocalDate.now()` を引数なしで使わない。PCやDockerの時刻の設定に影響されるため。テストでは、日付を固定した `Clock` に入れ替える
- 日時（`timestamptz`）は `OffsetDateTime` で受け取り、Java側で日本時間に直して表示する。SQLの中で日付に直さない
- 月で絞り込むときは、月の初日以上、翌月の初日未満とする。末日を計算せずに済み、インデックスも使える

例: 2030年12月は、`2030-12-01` 以上、`2031-01-01` 未満。

## 9. 画面の共通部分

- メニュー、見出し、完了のメッセージは、Thymeleafの部品（`templates/fragments/layout.html`）にまとめる
- 見た目は [モック](../02_basic_design/mock/README.md) の `mock.css` をもとにする
- JavaScriptは、画面ごとのファイルに分けて `static/js/` に置く。HTMLの中には書かない。共通の処理（送信ボタンを押せなくする、JSONの取得）は `common.js` に置く
- JSONを取得する処理は、状態コードが200以外のときと、通信できないときを、同じ「読み込めませんでした」として扱う
