# Claude Code の設定

[← トップに戻る](../README.md)

| ファイル | 用途 | Git管理 |
|---|---|---|
| [settings.json](settings.json) | プロジェクト共通の設定 | する |
| [agents/requirements-analyst.md](agents/requirements-analyst.md) | 要件定義用のエージェント | する |
| [agents/system-designer.md](agents/system-designer.md) | 設計用のエージェント | する |
| [agents/implementer.md](agents/implementer.md) | 実装用のエージェント | する |
| [agents/code-reviewer.md](agents/code-reviewer.md) | コードレビュー用のエージェント | する |
| [skills/export-excel/](skills/export-excel/SKILL.md) | 資料をExcelに出力するスキル | する |
| `settings.local.json` | 個人用の設定（必要な人だけ作成） | しない |

Claudeへの作業ルールは [CLAUDE.md](../CLAUDE.md) に書きます。ブランチやPRをClaudeに頼むときの分担は、[ブランチ運用ガイド](../doc/07_manuals/02_branch_guide.md)の§7を参照してください。

## 共通設定の内容

- `git push` の前に確認を求める
- PRのマージ（`gh pr merge`）を禁止する。マージは必ず人が行う
- データベースの中身を消すおそれのあるコマンド（`docker compose down -v`、`docker volume rm`、`docker volume prune`、`docker system prune`）を禁止する。家計のデータにはバックアップがなく、消すと戻せないため。別の書き方までは防げないので、[CLAUDE.md](../CLAUDE.md) の決まりも守る
- すべての階層で、`.env`、`.env.local`、`.env.*.local` と、環境別の `.env.development`、`.env.test`、`.env.staging`、`.env.production` の読み取りを禁止する（`.env.example` は読み取り可）

## データベースを見る（MCP）

Claude Codeから、**テスト用のデータベースだけ**を見られます。テーブルの構成を調べたり、`SELECT` の結果を確かめたりするときに使います。MCPは、Claude Codeに外部の道具をつなぐ仕組みです。

| ファイル | 内容 |
|---|---|
| [.mcp.json](../.mcp.json) | MCPサーバー（[DBHub](https://github.com/bytebase/dbhub)）をDockerで起動する設定 |
| [docker/dbhub.toml](../docker/dbhub.toml) | 接続先と、読み取り専用などの制限 |

### 最初の準備

1. Docker Desktopを起動する
2. プロジェクトの直下のターミナルで、DBHubを取得する

   ```powershell
   docker pull bytebase/dbhub:2.9.0
   ```

3. プロジェクトの直下でClaude Codeを新しく始め、`zenigraph-test-db` を使うか聞かれたら許可する
4. `/mcp` と入力し、`zenigraph-test-db` が接続済みになっていることを確かめる

VS Codeの拡張機能で許可の確認が出ないときは、`.claude/settings.local.json`（Git管理しない個人用の設定）に次の内容を書き、新しい会話を始めます。

```json
{
  "enabledMcpjsonServers": ["zenigraph-test-db"]
}
```

### 使い方

VS Codeのタスク「テスト用DBを起動」でデータベースを起動し、次のように依頼します。

- 「テスト用のデータベースにあるテーブルを教えて」
- 「テスト用のデータベースで、このSQLの結果を見せて」

データベースが止まっていると、接続できないというエラーが返ります。起動すれば、そのまま使えます。テスト用のデータベースは、止めると中身が消えます。

### 家計のデータベースにつながない理由

MCPで読んだ内容は、Claudeに渡すためにPCの外へ送られます。家計のデータを外部に送らない方針のため、接続先に家計のデータベースを追加しないでください。自分で中身を見たいときは、アプリの画面を使います。

### 制限

- 実行できるのは読み取りだけで、追加、変更、削除は拒否される
- 1回に返すのは200件まで、実行時間は15秒まで
- DBHubは、確認した版から変わらないように、バージョンとハッシュ値（`sha256`）で固定する。更新するときは両方を書き換え、書き込みが拒否されることを確かめる

## エージェントを分けている理由

作業の工程ごとに、エージェントを4つに分けています。

| エージェント | 変更してよいもの | しないこと |
|---|---|---|
| `requirements-analyst` | 要件定義書 | 設計や実装の方法を決める |
| `system-designer` | 設計書 | 要件の変更、実装 |
| `implementer` | コードとテスト。設計書に書かれた設定に必要な場合だけ、`pom.xml` と `docker/` | 設計の変更、コミット、push |
| `code-reviewer` | なし（指摘だけ） | コードの修正 |

- **思い込みを引き継がないため**: エージェントは、それまでの会話を知らない状態で始まり、資料とコードを読んで作業します。作ったときの会話では分かっていても、資料には書かれていないことに気づきやすくなります。
- **前の工程を勝手に変えないため**: 実装しにくいからといって、設計を書き換えることを防ぎます。問題があれば報告が返り、どうするかは人が決めます。
- **指示を絞るため**: 工程ごとに注意することが違います。1つにまとめると指示が長くなり、守られにくくなります。

「しないこと」の多くは文章での指示のため、必ず守られるとは限りません。最後に人が差分を確認します。

毎回資料を読み直すので、時間と利用量は余分にかかります。小さな修正は普段の会話で行い、次のような場面で使います。

- 1つの機能をまとめて実装する: `implementer`
- PRを作る前に差分を確認する: `code-reviewer`
- 資料どうしの食い違いを確認する: `requirements-analyst`、`system-designer`

## 要件定義エージェントの使い方

Claude Codeで次のように依頼します。

- 「requirements-analyst で、〇〇の機能を要件に追加して」
- 「requirements-analyst で、要件定義書に矛盾や漏れがないか確認して」

[要件定義書](../doc/01_requirements/01_requirements.md)を更新し、確認が必要な質問をまとめて返します。要件を決定するのは人です。

## 設計エージェントの使い方

Claude Codeで次のように依頼します。

- 「system-designer で、CSVの取り込みの詳細設計を作って」
- 「system-designer で、画面設計とテーブル設計に食い違いがないか確認して」

[設計書](../doc/02_basic_design/README.md)を更新し、判断の理由と確認が必要な質問を返します。要件は変更しません。設計を決定するのは人です。

## 実装エージェントの使い方

Claude Codeで次のように依頼します。

- 「implementer で、詳細設計の『明細の登録と一覧』を実装して」
- 「implementer で、〇〇の不具合を直して」

確定した[設計書](../doc/03_detailed_design/README.md)に沿ってコードと自動テストを書き、確認の結果と設計の疑問点を返します。設計書の変更、コミット、pushは行いません。使うデータベースはテスト用だけです。読みやすさ、共通化、Javadoc、機能ごとのREADMEの決まりは、[implementer.md](agents/implementer.md)の「書き方」にあり、レビュー用のエージェントも同じ決まりで確認します。できたコードは、人が読んで確認します。

## レビューエージェントの使い方

Claude Codeで次のように依頼します。

- 「code-reviewer で今のブランチをレビューして」
- 「code-reviewer で PR #1 をレビューして」

[コードレビューガイド](../doc/07_manuals/01_code_review_guide.md)に沿って指摘だけを行い、コードは変更しません。最終判断は人が行います。

`agents/` の中のmdファイルはエージェントの定義として読み込まれるため、`README.md` は置かず、説明はこのファイルに書きます。

## スキルの使い方

スキルは、繰り返し使う作業の手順をまとめたものです。`skills/` の中に、1つのスキルを1つのフォルダで置きます。

### 資料をExcelに出力する（export-excel）

「設計書をExcelにして」と頼むか、`/export-excel` と入力します。毎回、次のどれを作るかを聞かれるので、必要なものだけを選びます（複数可）。使わない資料まで作らないためです。

| 資料 | 元のフォルダ |
|---|---|
| 要件定義書 | `doc/01_requirements/` |
| 基本設計書 | `doc/02_basic_design/`。最後のシートに、画面のモックの画像が付く |
| 詳細設計書 | `doc/03_detailed_design/` |
| テスト仕様書 | `doc/04_test/`。確認項目の表に、結果、実施日、備考の欄が付く |

- 出力先は `work/excel/` で、GitHubには公開されない。同じ名前のファイルがあっても上書きしない
- 必要なのはJava 21だけ。追加のライブラリは使わない
- Excelを直しても、元のMarkdownには反映されない。内容を変えるときは、Markdownを直して出力し直す
- モックの画像は、出力するたびに、PCのEdgeかChromeで撮影する。モックを直したときに、古い画像が残らないようにするため。どちらもなければ、画像なしで出力する
- 図（Mermaid）は画像にならず、元の文とGitHubへのリンクになる
