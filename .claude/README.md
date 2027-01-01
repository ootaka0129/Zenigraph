# Claude Code の設定

[← トップに戻る](../README.md)

| ファイル | 用途 | Git管理 |
|---|---|---|
| [settings.json](settings.json) | プロジェクト共通の設定 | する |
| [agents/requirements-analyst.md](agents/requirements-analyst.md) | 要件定義用のエージェント | する |
| [agents/system-designer.md](agents/system-designer.md) | 設計用のエージェント | する |
| [agents/code-reviewer.md](agents/code-reviewer.md) | コードレビュー用のエージェント | する |
| `settings.local.json` | 個人用の設定（必要な人だけ作成） | しない |

Claudeへの作業ルールは [CLAUDE.md](../CLAUDE.md) に書きます。

## 共通設定の内容

- `git push` の前に確認を求める
- PRのマージ（`gh pr merge`）を禁止する。マージは必ず人が行う
- すべての階層で、`.env`、`.env.local`、`.env.*.local` と、環境別の `.env.development`、`.env.test`、`.env.staging`、`.env.production` の読み取りを禁止する（`.env.example` は読み取り可）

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

## レビューエージェントの使い方

Claude Codeで次のように依頼します。

- 「code-reviewer で今のブランチをレビューして」
- 「code-reviewer で PR #1 をレビューして」

[コードレビューガイド](../doc/07_manuals/01_code_review_guide.md)に沿って指摘だけを行い、コードは変更しません。最終判断は人が行います。

`agents/` の中のmdファイルはエージェントの定義として読み込まれるため、`README.md` は置かず、説明はこのファイルに書きます。

## 必要になったら追加するフォルダ

- `skills/`: 繰り返し使う作業手順
