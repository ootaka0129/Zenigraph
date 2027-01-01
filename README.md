# Zenigraph

カードやQRコード決済、後払いの明細をCSVで取り込み、「何に使ったか」と「毎月の収入と支出」をグラフで見えるようにする、個人用の家計簿アプリです。

自分のPCの中だけで動かし、家計のデータを外部に送らずに使うことを前提としています。学習の記録を兼ねて、開発の過程を公開しています。

> **開発状況**: 要件定義と設計（画面、テーブル、API、処理の詳細）が終わり、これから実装を始める段階です。アプリは雛形だけで、家計簿の機能はまだありません。

## 作る予定の機能

- **CSVの取り込み**: 特定のカードやサービスに限定せず、形式の異なる明細を取り込む
- **手入力**: 収入と、現金などの支出を登録する
- **グラフ表示**: カテゴリ別の支出と、月ごとの収支の推移を表示する
- **利用ベースと支払いベースの切り替え**: 使った月と支払う月のどちらでも集計する
- **二重計上の防止**: 同じ支出を重ねて数えないようにする

詳しくは[要件定義書](doc/01_requirements/01_requirements.md)と[基本設計](doc/02_basic_design/README.md)をご覧ください。

## 技術スタック

Java 21、Spring Boot、MyBatis、Thymeleaf、JavaScript、PostgreSQL（Docker）

選定理由は[技術スタックの資料](doc/02_basic_design/01_tech_stack.md)、起動方法は[ソースコードの説明](src/README.md)をご覧ください。

## データの取り扱い

このリポジトリには、実際の家計データや個人情報を含めません。開発とテストには架空のデータだけを使います。

## ブランチ

- `main`: リリース用
- `develop`: 開発用（GitHubのデフォルトブランチ）

## フォルダ構成

フォルダやファイルの名前を押すと、その説明や中身に移動します。

<pre>
├── <a href="CLAUDE.md">CLAUDE.md</a>       # Claude Code への作業ルール
├── <a href=".claude/README.md">.claude/</a>        # Claude Code の設定とエージェント
├── <a href=".github">.github/</a>        # IssueとPRのテンプレート
├── .vscode/        # VS Code の設定（起動やテストのタスク）
├── <a href="doc/README.md">doc/</a>            # 要件定義、設計、作業ログなどのドキュメント
├── <a href="docker/README.md">docker/</a>         # データベースの設定（家計用とテスト用）
├── <a href="src/README.md">src/</a>            # ソースコードと自動テスト
├── <a href="work/README.md">work/</a>           # Git管理しないファイルの置き場
├── <a href=".env.example">.env.example</a>    # データベースのパスワードの設定例
├── mvnw、mvnw.cmd  # ビルド用のコマンド（Maven Wrapper）
└── <a href="pom.xml">pom.xml</a>         # ビルドの設定とライブラリ
</pre>

`work/` の中は、`README.md` 以外Gitに含まれません。

## 作業ログ

日々の作業は [doc/05_meeting_notes/work_log/](doc/05_meeting_notes/work_log/README.md) に1日1ファイルで記録します。

## コードレビュー

PRの作成とレビューは [コードレビューガイド](doc/07_manuals/01_code_review_guide.md) に沿って進めます。
