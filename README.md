# Zenigraph

カードやQRコード決済、後払いの明細をCSVで取り込み、「何に使ったか」と「毎月の収入と支出」をグラフで見えるようにする、個人用の家計簿アプリです。

自分のPCの中だけで動かし、家計のデータを外部に送らずに使うことを前提としています。学習の記録を兼ねて、開発の過程を公開しています。

> **開発状況**: 要件定義（一部の未決事項を除く）と技術スタックの選定が終わり、アプリの雛形ができた段階です。家計簿の機能はまだありません。

## 作る予定の機能

- **CSVの取り込み**: 特定のカードやサービスに限定せず、形式の異なる明細を取り込む
- **手入力**: 収入と、現金などの支出を登録する
- **グラフ表示**: カテゴリ別の支出と、月ごとの収支の推移を表示する
- **利用ベースと支払いベースの切り替え**: 使った月と支払う月のどちらでも集計する
- **二重計上の防止**: 同じ支出を重ねて数えないようにする

詳しくは[要件定義書](doc/01_requirements/01_requirements.md)をご覧ください。

## 技術スタック

Java 21、Spring Boot、MyBatis、Thymeleaf、JavaScript、PostgreSQL（Docker）

選定理由は[技術スタックの資料](doc/02_basic_design/01_tech_stack.md)、起動方法は[ソースコードの説明](src/README.md)をご覧ください。

## データの取り扱い

このリポジトリには、実際の家計データや個人情報を含めません。開発とテストには架空のデータだけを使います。

## ブランチ

- `main`: リリース用
- `develop`: 開発用（GitHubのデフォルトブランチ）

## フォルダ構成

フォルダ名を押すと、各フォルダの説明に移動します。

<pre>
├── <a href="CLAUDE.md">CLAUDE.md</a>                         # Claude Code 用の補足ファイル
├── <a href=".claude/README.md">.claude/</a>                          # Claude Code の設定
├── <a href=".github/ISSUE_TEMPLATE/README.md">.github/ISSUE_TEMPLATE/</a>           # Issueテンプレート（機能の新規作成／機能の変更・修正）
├── <a href=".github/PULL_REQUEST_TEMPLATE.md">.github/PULL_REQUEST_TEMPLATE.md</a>  # PRテンプレート
├── <a href="work/README.md">work/</a>                             # Git管理しないファイルの置き場（.gitignoreで除外）
├── <a href="doc/README.md">doc/</a>                              # ドキュメント
│   ├── <a href="doc/01_requirements/README.md">01_requirements/</a>              # 要件定義
│   ├── <a href="doc/02_basic_design/README.md">02_basic_design/</a>              # 基本設計（外部設計）
│   ├── <a href="doc/03_detailed_design/README.md">03_detailed_design/</a>           # 詳細設計（内部設計）
│   ├── <a href="doc/04_test/README.md">04_test/</a>                      # テスト計画・結果
│   ├── <a href="doc/05_meeting_notes/README.md">05_meeting_notes/</a>             # 議事録・作業ログ
│   ├── <a href="doc/06_reports/README.md">06_reports/</a>                   # 成果報告・振り返り
│   └── <a href="doc/07_manuals/README.md">07_manuals/</a>                   # マニュアル・ガイド
├── <a href="src/README.md">src/</a>                              # ソースコード
├── <a href="pom.xml">pom.xml</a>                           # ビルドの設定
├── <a href="docker/README.md">docker/</a>                           # データベースの設定
└── .vscode/                          # VS Code の設定（起動やテストのタスク）
</pre>

`work/` の中は、`README.md` 以外Gitに含まれません。

## 作業ログ

日々の作業は [doc/05_meeting_notes/work_log/](doc/05_meeting_notes/work_log/README.md) に1日1ファイルで記録します。

## コードレビュー

PRの作成とレビューは [コードレビューガイド](doc/07_manuals/01_code_review_guide.md) に沿って進めます。
