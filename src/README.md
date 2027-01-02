# ソースコード

[← トップに戻る](../README.md)

## フォルダ構成

フォルダやファイルの名前を押すと、その中身に移動します。

<pre>
src/
├── <a href="main">main/</a>
│   ├── <a href="main/java/com/zenigraph">java/com/zenigraph/</a>              # Javaのコード。機能ごとにパッケージを分ける
│   │   ├── <a href="main/java/com/zenigraph/ZenigraphApplication.java">ZenigraphApplication.java</a>    # アプリの起動
│   │   ├── <a href="main/java/com/zenigraph/common/README.md">common/</a>                      # 安全の確認、エラー、時刻など共通の処理
│   │   ├── <a href="main/java/com/zenigraph/category/README.md">category/</a>                    # カテゴリ、店名とカテゴリの記録
│   │   ├── <a href="main/java/com/zenigraph/entry/README.md">entry/</a>                       # 明細の登録、編集、削除、一覧、店名の候補
│   │   ├── <a href="main/java/com/zenigraph/source/README.md">source/</a>                      # 取り込み元の設定、支払日の計算
│   │   ├── <a href="main/java/com/zenigraph/csvimport/README.md">csvimport/</a>                   # CSVの読み取り、内容の確認、登録、履歴、取り消し
│   │   └── <a href="main/java/com/zenigraph/home/README.md">home/</a>                        # ホームの画面と、収入と支出の集計
│   └── <a href="main/resources">resources/</a>
│       ├── <a href="main/resources/application.properties">application.properties</a>       # アプリの設定
│       ├── <a href="main/resources/messages.properties">messages.properties</a>          # 画面の文言とメッセージ
│       ├── <a href="main/resources/db/migration">db/migration/</a>                # テーブルを作成、変更するSQL（Flyway）
│       ├── <a href="main/resources/mapper">mapper/</a>                      # データを取得、更新するSQL（MyBatis）
│       ├── <a href="main/resources/static">static/</a>
│       │   ├── <a href="main/resources/static/css">css/</a>                     # 画面の見た目
│       │   ├── <a href="main/resources/static/js">js/</a>                      # 画面の動き
│       │   └── <a href="main/resources/static/vendor/chart.js">vendor/chart.js/</a>         # グラフを描くChart.js 4.6.5。配布元のファイルを、変更せずに置く
│       └── <a href="main/resources/templates">templates/</a>                   # 画面のHTML（Thymeleaf）
│           ├── <a href="main/resources/templates/entries">entries/</a>                 # 明細の一覧、登録、編集
│           ├── <a href="main/resources/templates/imports">imports/</a>                 # 取り込みの履歴、CSVを選ぶ画面、取り込む内容の確認
│           ├── <a href="main/resources/templates/sources">sources/</a>                 # 取り込み元の一覧、設定
│           └── <a href="main/resources/templates/fragments">fragments/</a>               # メニューなど、画面に共通の部品
└── <a href="test">test/</a>
    ├── <a href="test/java/com/zenigraph">java/com/zenigraph/</a>              # 自動テスト。mainと同じパッケージに分ける
    │   └── <a href="test/java/com/zenigraph/support">support/</a>                     # テストの共通部分（架空のデータの用意など）
    └── resources/
        ├── <a href="test/resources/config">config/</a>                      # テスト用の設定。テスト専用のDBにつなぐ
        └── <a href="test/resources/templates/test">templates/test/</a>              # エラーを確かめるための、テスト専用の画面
</pre>

- 1つの機能は、Javaのパッケージ、`mapper/`、`templates/` に分かれます。例えば明細の一覧は、`entry/` が処理、`mapper/` がSQL、`templates/entries/` が画面です。
- 機能のフォルダには、各ファイルの役割と処理の流れを説明するREADMEがあります。初めて読むときは、ここから始めてください: [common](main/java/com/zenigraph/common/README.md)（共通の処理）、[category](main/java/com/zenigraph/category/README.md)（カテゴリ）、[entry](main/java/com/zenigraph/entry/README.md)（明細）、[source](main/java/com/zenigraph/source/README.md)（取り込み元の設定）、[csvimport](main/java/com/zenigraph/csvimport/README.md)（CSVの取り込み）、[home](main/java/com/zenigraph/home/README.md)（ホームと集計）
- 画面の文言は、JavaやHTMLに直接書かず、`messages.properties` にまとめます。
- ビルドの設定（`pom.xml`）はプロジェクトの直下、データベースと、アプリをDockerで動かす設定は [docker/](../docker/README.md) にあります。
- コンストラクターと、値を返すだけ、入れるだけのgetterとsetterは、コードに書かず、Lombokがビルドのときに作ります。クラスに付けた `@RequiredArgsConstructor`、`@Getter`、`@Setter` が目印です。手で書いてあるものには、特別な処理があります。
- 使ってよいと決めたもののほかのLombokの機能を使うと、ビルドかテストが失敗します。設定は、プロジェクトの直下の [lombok.config](../lombok.config) にあります。書き方の決まりは、[共通の決まり](../doc/03_detailed_design/01_common.md)の2章にあります。

## 起動方法の選び方

| 方法 | 向いている場面 | 必要なもの |
|---|---|---|
| [VS Codeで動かす](#vs-codeで動かす) | コードを変更して試す、デバッグする | Java 21、Docker Desktop、VS Code |
| [Dockerだけで動かす](#dockerだけで動かす) | ふだん家計簿として使う | Docker Desktop |

どちらも同じ家計のデータベースを使うため、片方で登録したデータは、もう片方でも見えます。ポート8080も同じなので、同時には動かせません。切り替えるときは、動いているほうを先に止めてください。

## 必要なもの

初めて準備するときは、[環境構築ガイド](../doc/07_manuals/03_setup_guide.md)の手順で進めてください。

- Docker Desktop（起動しておく）
- Java 21（Dockerだけで動かすときは不要）
- VS Code（開いたときに表示される、おすすめの拡張機能を入れる。Dockerだけで動かすときは不要）

## VS Codeで動かす

| やりたいこと | 操作 |
|---|---|
| アプリを起動する | `Ctrl + Shift + B` |
| デバッグしながら起動する | `F5` |
| そのほかのタスクを選ぶ | `Ctrl + Shift + P` →「Tasks: Run Task」（タスクの実行） |

起動したら、ブラウザで <http://localhost:8080> を開きます。データベースの起動と、初回の `.env` の作成は自動で行われます。アプリは、実行中のターミナルで `Ctrl + C` を押すと止まります。

用意しているタスク: アプリを起動、DBを起動、DBを停止、テストとビルド、書式を直す、テスト用DBを起動、テスト用DBを停止、.envを準備

タスク「DBを停止」は、データベースと一緒に、Dockerで起動したアプリも止めます。データは残ります。

## Dockerだけで動かす

アプリもDockerの中で動かします。プロジェクトの直下で、PowerShellから実行します。`.env` がまだなければ、先に[コマンドで動かす](#コマンドで動かす)の「初回だけ」を行ってください。

```powershell
# 起動。終わったら http://localhost:8080 を開く
docker compose --env-file .env -f docker/compose.yaml --profile app up -d --build --wait

# 停止（データは残る）
docker compose --env-file .env -f docker/compose.yaml --profile app down

# ログを見る（Ctrl + C で終わる。アプリは止まらない）
docker compose --env-file .env -f docker/compose.yaml --profile app logs -f app
```

- **初回**は、ライブラリなどの取得に数分かかります。2回目からは、前に作ったものを使うため、すぐ終わります。
- **新しい版にする**ときは、`develop` で `git pull` を行い、起動と同じコマンドを実行します。先に止める必要はありません。作りかけのブランチでは実行しないでください。テーブルの変更が、家計のデータベースに適用されてしまいます。
- **起動に失敗した**ときは、上のコマンドでログを見て、[環境構築ガイド](../doc/07_manuals/03_setup_guide.md)の§9「困ったとき」を参照してください。
- **停止**のときも `--profile app` を付けます。付けないと、データベースだけが止まり、アプリが残ります。
- PCを再起動した後は、自動では動きません。もう一度、起動のコマンドを実行します。
- 画面は、起動したPCからだけ開けます。

## コマンドで動かす

プロジェクトの直下で、PowerShellから実行します。

```powershell
# 初回だけ。作成した .env の DB_PASSWORD を好きな値に書き換える
Copy-Item .env.example .env

# 起動
docker compose --env-file .env -f docker/compose.yaml up -d --wait
.\mvnw.cmd spring-boot:run

# DBを停止（データは残る）
docker compose --env-file .env -f docker/compose.yaml down

# 書式の確認、テスト、ビルド（テスト専用のDBを使う）
docker compose -f docker/compose.test.yaml up -d --wait
.\mvnw.cmd verify
docker compose -f docker/compose.test.yaml down

# 書式を自動で直す
.\mvnw.cmd spotless:apply
```

> **注意**: 家計のDBに対して `down -v` を実行すると、登録したデータがすべて消え、元に戻せません。

`DB_PASSWORD` は、データベースを初めて起動したときの値が使われ続けます。後から `.env` を書き換えたり、消して作り直したりすると、接続できなくなります。

## CI（自動の確認）

ブランチの作り方からマージまでの手順は、[ブランチ運用ガイド](../doc/07_manuals/02_branch_guide.md)を参照してください。

PRを作成したときと、PRのブランチにpushしたときに、GitHub Actionsが自動で `mvnw verify`（書式の確認、テスト、ビルド）を実行します。`develop` と `main` に反映されたときも実行します。設定は [ci.yml](../.github/workflows/ci.yml) にあります。

- 結果は、PRの下のほうに表示されます。失敗したら「Details」を開くと、どこで失敗したか分かります。
- 書式の違反で失敗したら、手元で `.\mvnw.cmd spotless:apply` を実行して直します。
- テスト専用のデータベースをGitHubの中で起動して使い、終わると消えます。家計のデータや `.env` は使いません。
- 公開リポジトリのため、CIのログは誰でも読めます。テストには架空のデータだけを使います。

## テストの決まり

- テストは、家計のデータとは別の、テスト専用のデータベースで行います。
- CSVファイルはGitの対象外です。取り込みのテストに使う架空のCSVは、ファイルではなくテストコードの中に文字列で書きます。
