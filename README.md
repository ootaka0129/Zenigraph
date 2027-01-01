# Zenigraph

家計簿アプリ

## ブランチ

- `main`: リリース用
- `develop`: 開発用（GitHubのデフォルトブランチ）

## フォルダ構成

フォルダ名を押すと、各フォルダの説明に移動します。

<pre>
├── <a href="CLAUDE.md">CLAUDE.md</a>                         # Claude Code 用の補足ファイル
├── <a href=".claude/README.md">.claude/</a>                          # Claude Code の設定
├── <a href=".github/ISSUE_TEMPLATE/README.md">.github/ISSUE_TEMPLATE/</a>           # Issueテンプレート（機能の新規作成／機能の変更・修正）
├── <a href=".github/PULL_REQUEST_TEMPLATE/README.md">.github/PULL_REQUEST_TEMPLATE/</a>    # PRテンプレート（機能の新規作成／機能の変更・修正）
├── <a href="work/README.md">work/</a>                             # Git管理しないファイルの置き場（.gitignoreで除外）
├── <a href="doc/README.md">doc/</a>                              # ドキュメント
│   ├── <a href="doc/01_requirements/README.md">01_requirements/</a>              # 要件定義
│   ├── <a href="doc/02_basic_design/README.md">02_basic_design/</a>              # 基本設計（外部設計）
│   ├── <a href="doc/03_detailed_design/README.md">03_detailed_design/</a>           # 詳細設計（内部設計）
│   ├── <a href="doc/04_test/README.md">04_test/</a>                      # テスト計画・結果
│   ├── <a href="doc/05_meeting_notes/README.md">05_meeting_notes/</a>             # 議事録・作業ログ
│   ├── <a href="doc/06_reports/README.md">06_reports/</a>                   # 成果報告・振り返り
│   └── <a href="doc/07_manuals/README.md">07_manuals/</a>                   # マニュアル・ガイド
└── <a href="src/README.md">src/</a>                              # ソースコード
</pre>

`work/` の中は、`README.md` 以外Gitに含まれません。

## 作業ログ

日々の作業は [doc/05_meeting_notes/work_log/](doc/05_meeting_notes/work_log/README.md) に1日1ファイルで記録します。

## コードレビュー

PRの作成とレビューは [コードレビューガイド](doc/07_manuals/code_review_guide.md) に沿って進めます。
