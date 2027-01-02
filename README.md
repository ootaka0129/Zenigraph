# Zenigraph

「何に使ったか」と「毎月の収入と支出」をグラフで見えるようにする、個人用の家計簿アプリです。カードやQRコード決済、後払いの明細は、CSVで取り込みます。

- 自分のPCの中だけで動かし、家計のデータを外部に送りません
- 学習の記録を兼ねて、開発の過程を公開しています

## 開発状況

設計が終わり、実装を進めています。明細の手入力と一覧、取り込み元の設定、CSVの取り込み、ホームの集計とグラフを使えます。

| 工程 | 状態 |
|---|---|
| [要件定義](doc/01_requirements/01_requirements.md) | 完了 |
| [基本設計](doc/02_basic_design/README.md)（画面、テーブル、API） | 完了 |
| [詳細設計](doc/03_detailed_design/README.md) | 完了 |
| 実装とテスト | 実装中（[Issue](https://github.com/ootaka0129/Zenigraph/issues)） |

## 作る予定の機能

| 機能 | 内容 |
|---|---|
| CSVの取り込み | 特定のカードやサービスに限定せず、形式の異なる明細を取り込む |
| 手入力 | 収入と、現金などの支出を登録する |
| グラフ表示 | カテゴリ別の支出と、月ごとの収支の推移を表示する |
| 集計の切り替え | 使った月（利用ベース）と支払う月（支払いベース）のどちらでも集計する |
| 二重計上の防止 | 同じ支出を重ねて数えないようにする |

画面の見本は、[モック](doc/02_basic_design/mock/README.md)で確認できます。

## 動かし方

Java 21とDocker Desktopを使います。VS Codeでこのフォルダを開き、`Ctrl + Shift + B` を押すと起動します。起動したら <http://localhost:8080> を開きます。VS CodeやJavaを使わずに、[Dockerだけで起動する](src/README.md)こともできます。

家計簿として、いつ何をすればいいかは、[家計簿の運用ガイド](doc/07_manuals/04_operation_guide.md)をご覧ください。新しいPCで準備する手順は、[環境構築ガイド](doc/07_manuals/03_setup_guide.md)をご覧ください。コマンドでの起動やテストの方法は、[ソースコードの説明](src/README.md)をご覧ください。

## 技術スタック

| 分類 | 技術 |
|---|---|
| サーバー | Java 21、Spring Boot、MyBatis |
| 画面 | Thymeleaf、JavaScript、Chart.js |
| データベース | PostgreSQL（Docker） |
| 自動の確認（CI） | GitHub Actions |

選んだ理由は、[技術スタックの資料](doc/02_basic_design/01_tech_stack.md)をご覧ください。

## フォルダ構成

名前を押すと、その説明や中身に移動します。

<pre>
├── <a href="doc/README.md">doc/</a>            # 要件定義、設計、作業ログなどのドキュメント
├── <a href="src/README.md">src/</a>            # ソースコードと自動テスト
├── <a href="docker/README.md">docker/</a>         # データベースの設定（家計用とテスト用）と、アプリをDockerで動かす設定
├── <a href="work/README.md">work/</a>           # Git管理しないファイルの置き場（README.md以外は含まれない）
├── <a href=".claude/README.md">.claude/</a>        # Claude Code の設定、エージェント、スキル
├── <a href=".github">.github/</a>        # IssueとPRのテンプレート、CI
├── .vscode/        # VS Code の設定（起動やテストのタスク）
├── <a href="CLAUDE.md">CLAUDE.md</a>       # Claude Code への作業ルール
├── <a href=".mcp.json">.mcp.json</a>       # Claude Code からテスト用のデータベースを見るための設定
├── <a href=".dockerignore">.dockerignore</a>   # アプリのイメージを作るときに、Dockerへ渡すファイルの指定
├── <a href=".env.example">.env.example</a>    # データベースのパスワードの設定例
├── <a href="pom.xml">pom.xml</a>         # ビルドの設定とライブラリ
├── <a href="lombok.config">lombok.config</a>   # Lombok（決まった形のコードの自動作成）の設定
└── mvnw、mvnw.cmd  # ビルド用のコマンド（Maven Wrapper）
</pre>

## 開発の進め方

1. [Issue](https://github.com/ootaka0129/Zenigraph/issues)を登録し、`develop` から `feature/〇〇` などのブランチを作る
2. 変更して、`develop` へのPRを作る。書式の確認、テスト、ビルドが自動で実行される
3. [コードレビューガイド](doc/07_manuals/01_code_review_guide.md)に沿って確認し、人がマージする
4. [作業ログ](doc/05_meeting_notes/work_log/README.md)に、その日に行ったことを記録する

| ブランチ | 用途 |
|---|---|
| `main` | リリース用 |
| `develop` | 開発用（GitHubのデフォルトブランチ） |
| `feature/〇〇` | 機能、資料、設定の変更 |
| `fix/〇〇` | 不具合の修正 |

詳しくは[ブランチ運用ガイド](doc/07_manuals/02_branch_guide.md)をご覧ください。

## データの取り扱い

このリポジトリには、実際の家計データや個人情報を含めません。開発とテストには架空のデータだけを使います。
