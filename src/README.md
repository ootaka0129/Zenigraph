# ソースコード

[← トップに戻る](../README.md)

## 構成

| 場所 | 内容 |
|---|---|
| `main/java/com/zenigraph/` | Javaのコード。機能ごとにパッケージを分ける |
| `main/resources/mapper/` | MyBatisのSQL |
| `main/resources/templates/` | Thymeleafの画面 |
| `main/resources/messages.properties` | 画面の文言とメッセージ。JavaやHTMLに直接書かず、ここにまとめる |
| `main/resources/static/` | CSS、JavaScript |
| `main/resources/db/migration/` | Flywayのテーブル変更用SQL（最初のテーブルを作るときに追加する） |
| `test/` | 自動テスト |

ビルドの設定（`pom.xml`）はプロジェクトの直下、データベースの設定は [docker/](../docker/README.md) にあります。

## 必要なもの

- Java 21
- Docker Desktop（起動しておく）
- VS Code（開いたときに表示される、おすすめの拡張機能を入れる）

## VS Codeで動かす

| やりたいこと | 操作 |
|---|---|
| アプリを起動する | `Ctrl + Shift + B` |
| デバッグしながら起動する | `F5` |
| そのほかのタスクを選ぶ | `Ctrl + Shift + P` →「Tasks: Run Task」（タスクの実行） |

起動したら、ブラウザで <http://localhost:8080> を開きます。データベースの起動と、初回の `.env` の作成は自動で行われます。アプリは、実行中のターミナルで `Ctrl + C` を押すと止まります。

用意しているタスク: アプリを起動、DBを起動、DBを停止、テストとビルド、書式を直す、テスト用DBを起動、テスト用DBを停止、.envを準備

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

## テストの決まり

- テストは、家計のデータとは別の、テスト専用のデータベースで行います。
- CSVファイルはGitの対象外です。取り込みのテストに使う架空のCSVは、ファイルではなくテストコードの中に文字列で書きます。
