# 環境構築ガイド

[← マニュアル・ガイドに戻る](README.md)

開発メンバー（PG）向けに、新しいPCでZenigraphを動かし、開発を始められるようにするまでの手順をまとめたドキュメントです。

- 対象: Windows 11。VS Codeのタスクが、PowerShellを使う作りになっているため
- 作成日: 2027-01-02
- 状態: 作成中。新しいWindowsのPCで、最初から通した確認はまだ行っていない
- 関連資料: [ソースコードの説明](../../src/README.md)（ふだん使うコマンド）、[ブランチ運用ガイド](02_branch_guide.md)

---

## 1. 全体の流れ

```mermaid
flowchart LR
    A[ソフトを入れる] --> B[Gitの設定] --> C[リポジトリを取得] --> D[VS Codeで開く] --> E[テストで確認] --> F[アプリを起動]
```

アプリより先にテストを動かします。テストは専用のデータベースを使うため、家計のデータに触れずに、環境が正しくできたかを確かめられます。

---

## 2. 必要なソフトを入れる

| ソフト | 使い道 | 入れる理由 |
|---|---|---|
| Git | 変更の記録と、GitHubとのやり取り | ソースコードをGitHubで管理しているため |
| Java 21（JDK） | アプリのビルドと実行 | このアプリがJava 21で作られているため。実行だけのJREでは、ビルドできない |
| Docker Desktop | データベース（PostgreSQL）を動かす | PostgreSQLをPCに直接入れずに、全員が同じバージョンと設定で使えるため |
| VS Code | コードの編集、起動、テスト | 起動やテストの操作を、タスクとして用意しているため |
| GitHub CLI（任意） | `gh` コマンドで、PRの状態を確かめる | Claude Codeに、PRの作成や確認を頼むときに使うため |

Mavenとデータベースは、自分で入れる必要はありません。Mavenは `mvnw.cmd` が、PostgreSQLはDockerが、初回に自動で取得します。

PowerShellで、次のように入れられます。すでに入っているものは省いてください。

```powershell
winget install --id Git.Git -e
winget install --id EclipseAdoptium.Temurin.21.JDK -e
winget install --id Docker.DockerDesktop -e
winget install --id Microsoft.VisualStudioCode -e
winget install --id GitHub.cli -e                     # 任意
```

入れ終わったら、次の2つを行います。

1. PCを再起動する。Docker Desktopが使うWSL 2（Windowsの中でLinuxを動かす仕組み）の準備に、必要になることがあるため
2. Docker Desktopを起動し、画面の案内に従って使える状態にする

新しく開いたPowerShellで、確かめます。入れる前から開いていた画面では、追加したコマンドが見つからないことがあります。

```powershell
git --version
java -version      # 21 と表示される
docker version     # Client と Server の両方が表示される
```

`Server` が表示されないときは、Docker Desktopが起動していません。

---

## 3. Gitの設定

名前とメールアドレスを設定します。すでにほかのリポジトリで別の設定を使っている場合は、上書きしないように、4章でリポジトリを取得した後に、そのフォルダで `--global` を付けずに実行してください。

```powershell
git config --global user.name "GitHubのユーザー名"
git config --global user.email "GitHubのnoreplyのメールアドレス"
```

> **注意**: このリポジトリは公開されていて、コミットした人の名前とメールアドレスは誰でも見られます。本名や、ふだん使うメールアドレスを設定しないでください。一度pushすると、後から消すのは困難です。

noreplyのメールアドレス（`〜@users.noreply.github.com`）は、GitHubの[メールの設定](https://github.com/settings/emails)で「Keep my email addresses private」を有効にすると表示されます。

---

## 4. リポジトリを取得する

ソースコードを置きたいフォルダで実行します。

```powershell
git clone https://github.com/ootaka0129/Zenigraph.git
cd Zenigraph
git branch --show-current      # develop と表示される
git config user.email          # noreplyのメールアドレスと表示される
code .                         # VS Codeで開く
```

OneDriveなど、クラウドと同期するフォルダには置かないでください。パスワードを書いた `.env` や、公開しないファイルを置く `work/` が、PCの外に送られてしまうためです。

---

## 5. VS Codeの準備

1. フォルダを開いたときに「作成者を信頼しますか」と聞かれたら、信頼する。信頼しないと、タスクを実行できないため
2. おすすめの拡張機能（Extension Pack for Java）の案内が出たら、入れる。案内が出ないときは、`Ctrl + Shift + X` で `@recommended` を検索する
3. 右下に表示される、Javaのプロジェクトの読み込みが終わるまで待つ。初回はライブラリを取得するため、時間がかかる

---

## 6. テストで確かめる

Docker Desktopを起動した状態で、`Ctrl + Shift + P` →「Tasks: Run Task」（タスクの実行）→「テストとビルド」を選びます。

ターミナルに `BUILD SUCCESS` と表示されれば、Java、Maven、Docker、データベースのすべてが正しく動いています。初回は、MavenとPostgreSQLの取得にも時間がかかります。

テスト用のデータベースは、終わった後も動き続けます。止めるときは、タスク「テスト用DBを停止」を選びます。中身は消えますが、次にテストやアプリを動かすとテーブルが作られるため、問題ありません。

---

## 7. アプリを起動する

このアプリは、2つのデータベースを使い分けます。

| データベース | 使う場面 | データ |
|---|---|---|
| 家計用（ポート5432） | 実際に家計簿として使う | 止めても残る |
| テスト用（ポート5433） | 自動テストと、開発中の動作の確認 | 止めると消える |

### 家計簿として使う

`Ctrl + Shift + B` を押します。次の3つが順に行われます。

1. `.env` がなければ、ランダムなパスワードで作る
2. 家計用のデータベースを起動する
3. アプリを起動し、データベースにテーブルを作る

ターミナルに `Started ZenigraphApplication` と表示されたら、<http://localhost:8080> を開きます。初めて使うときは「まだ明細がありません」という案内が、使ったことがあるときは月の収支が表示されれば完了です。

アプリは、ターミナルで `Ctrl + C` を押すと止まります。データベースは、タスク「DBを停止」で止めます。データは残ります。

### VS Codeを使わずに起動する（Docker）

ふだん家計簿として使うだけなら、VS Codeを開かずに、コマンド1つで起動できます。同じデータベースを使うため、どちらの方法で登録したデータも見えます。

1. VS CodeやPowerShellから起動したアプリ（テスト用につないだものも含む）があれば、そのターミナルで `Ctrl + C` を押して止める。同じポート8080を使うため
2. Docker Desktopを起動する
3. プロジェクトの直下で、PowerShellから次のコマンドを実行する。`.env` がまだなければ、先にVS Codeのタスク「.envを準備」で作る

   ```powershell
   git branch --show-current      # develop と表示されることを確かめる。違うときは git switch develop
   docker compose --env-file .env -f docker/compose.yaml --profile app up -d --build --wait
   ```

4. コマンドが終わったら、<http://localhost:8080> を開く。初回は、必要なものの取得に数分かかる

| やりたいこと | 操作 |
|---|---|
| 止める（データは残る） | `docker compose --env-file .env -f docker/compose.yaml --profile app down` |
| 新しい版にする | `develop` で `git pull` を実行した後、起動と同じコマンドを実行する |
| 古いイメージを片付ける（任意） | `docker image prune`。新しい版にすると、古いイメージが名前のない状態で残ることがあるため、それを消す。ほかのソフトで作った、名前のないイメージも消える。家計のデータは消えない |

`develop` で実行するのは、作りかけのコードで起動すると、後で書き換えるかもしれないテーブルの変更が、家計用のデータベースに適用されるためです。

> **注意**（どちらの方法で起動するときも同じです）:
> - `.env` は作り直さないでください。データベースは、初めて起動したときのパスワードを使い続けるため、値が変わるとつながらなくなります。
> - `docker compose down -v` と、ボリューム（データの保存場所）の削除は行わないでください。家計のデータがすべて消え、元に戻せません。

### 開発中の動作を確かめる

作りかけのコードは、テスト用のデータベースにつないで動かします。家計のデータを壊したり、後で書き換えるかもしれないテーブルの変更を、家計用のデータベースに適用したりするのを防ぐためです。

VS Codeの「アプリを起動」と `F5` は、どちらも家計用につながるため、ここでは使いません。

1. 家計簿として動かしているアプリがあれば、止める。VS Codeから起動したものはそのターミナルで `Ctrl + C` を押し、Dockerで起動したものは `docker compose --env-file .env -f docker/compose.yaml --profile app down` を実行する。同じポート8080を使うため、止めないと、ブラウザには家計用のアプリが表示される
2. プロジェクトの直下で、PowerShellから次のコマンドを実行する

   ```powershell
   docker compose -f docker/compose.test.yaml up -d --wait

   $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:5433/zenigraph_test"
   $env:SPRING_DATASOURCE_USERNAME = "zenigraph_test"
   $env:SPRING_DATASOURCE_PASSWORD = "zenigraph_test"
   .\mvnw.cmd spring-boot:run
   ```

3. ターミナルの `Database:` の行に `127.0.0.1:5433/zenigraph_test` と表示され、その後に `Started ZenigraphApplication` と表示されたことを確かめてから、<http://localhost:8080> を開く。画面だけでは、どちらのデータベースか見分けられないため。`Started` が出ずに止まったときは、家計用のアプリが動いたままのおそれがあるので、開かずに手順1に戻る

> **注意**: `5432/zenigraph` と表示されたら、家計用につながっています。何も入力せず、`Ctrl + C` で止めてください。

- `$env:` の設定は、その画面を閉じるまで続き、ほかの画面には引き継がれません。新しい画面では、3行とも設定し直してください。設定せずに起動すると、家計用につながります。
- 家計簿として使うときは、テスト用につないだアプリを止めてから、`Ctrl + Shift + B` か、Dockerのコマンドで起動してください。
- テスト用のパスワードを公開しているのは、自分のPCの中からしかつながらず、架空のデータだけを入れるためです。実際の家計データを入力しないでください。
- アプリを動かしたまま、自動テストを実行しないでください。同じデータベースを使うため、テストが失敗したり、入力したデータが消えたりします。

---

## 8. Claude Codeを使う場合（任意）

- 作業のルールは [CLAUDE.md](../../CLAUDE.md) にあり、Claude Codeが自動で読み込みます。
- エージェントの使い方と、テスト用のデータベースを見る設定（MCP）は、[Claude Codeの設定](../../.claude/README.md)を参照してください。

---

## 9. 困ったとき

| 表示や症状 | 原因 | 対応 |
|---|---|---|
| `java` や `git` が見つからない | 入れる前から開いていた画面を使っている | PowerShellとVS Codeを開き直す。直らなければPCを再起動する |
| Javaのバージョンが違うというエラーが出る | 別のバージョンのJavaが使われている | `.\mvnw.cmd -version` で確かめ、環境変数 `JAVA_HOME` をJava 21のフォルダに変える |
| Dockerにつながらないというエラーが出る | Docker Desktopが起動していない | 起動し、準備が終わってからやり直す |
| `couldn't find env file` | `.env` がない | 初めて使うときは、タスク「.envを準備」を実行する。使ったことがあるときは、元の `.env` を戻す |
| `.env に DB_PASSWORD を設定してください` | `.env` の中身か値が空 | 初めて使うときは、空の `.env` を消し、タスク「.envを準備」を実行する。使ったことがあるときは、元の値を書く |
| `password authentication failed` | `.env` の値が、データベースを初めて起動したときと違う | 元の値に戻す。**ボリュームを消して直さない**（家計のデータが消えるため） |
| 8080を含み、`already in use`、`already allocated`、`ports are not available` などと出る | アプリが別の方法で動いているか、ほかのソフトが使っている | 動いているほうを止める。VS Codeのアプリはターミナルで `Ctrl + C`、Dockerのアプリは `docker compose --env-file .env -f docker/compose.yaml --profile app down` |
| Dockerで起動すると `exited (1)` と出る | アプリが起動の途中で止まった。理由は画面に出ず、ログに残る | `docker compose --env-file .env -f docker/compose.yaml --profile app logs app` でログを見て、この表の当てはまる行を探す。**ボリュームを消して直さない**（家計のデータが消えるため） |
| ポート5432か5433を使えないというエラーが出る | PCに直接入れたPostgreSQLなどが使っている | そのソフトを止める |
| 画面に「データベースにつながりません」と出る | データベースが止まっている | 家計用は、タスク「DBを起動」を実行し、画面を開き直す。テスト用は、タスク「テスト用DBを起動」の後、アプリも起動し直す（止めるとテーブルも消え、アプリの起動時に作り直されるため） |
| `Migration checksum mismatch` | テーブルを作るSQLを、データベースに適用した後で書き換えた | まだ `develop` に入れていないSQLなら、タスク「テスト用DBを停止」の後に「テスト用DBを起動」を実行する。`develop` にあるSQLは元に戻し、新しいファイルを追加する。家計用で出たときは、**ボリュームを消さずに**、SQLの変更を元に戻す |
| 書式の違反（`spotless`）でビルドが失敗する | Javaの書式が決まりと違う | タスク「書式を直す」を実行する |

---

## 10. 準備ができたら

1. リポジトリに書き込む権限があるか、管理者に確かめる。取得は誰でもできるが、pushには権限が必要なため
2. GitHub CLIを入れた場合は、`gh auth login` でログインする。入れただけでは使えないため
3. [ブランチ運用ガイド](02_branch_guide.md)を読み、`develop` からブランチを作る
4. [ソースコードの説明](../../src/README.md)で、フォルダ構成とコマンドを確かめる
5. PRを出す前に、[コードレビューガイド](01_code_review_guide.md)のセルフチェックを行う
