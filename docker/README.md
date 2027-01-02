# データベースと、アプリをDockerで動かす設定

[← トップに戻る](../README.md)

| ファイル | 用途 |
|---|---|
| [compose.yaml](compose.yaml) | 家計のデータを保存するデータベースと、アプリ。アプリは、`--profile app` を付けたときだけ動く |
| [Dockerfile](Dockerfile) | アプリのイメージ（起動に必要なものをまとめたもの）の作り方。Dockerに渡すファイルは、プロジェクトの直下の [.dockerignore](../.dockerignore) で決める |
| [compose.test.yaml](compose.test.yaml) | 自動テスト専用のデータベース。止めるとデータは消える |
| [dbhub.toml](dbhub.toml) | Claude Codeからテスト用のデータベースを見るための設定。使い方は[Claude Codeの設定](../.claude/README.md)を参照 |

起動と停止の方法は[ソースコードの説明](../src/README.md)を参照してください。アプリをDockerで動かす設定の理由は、[Dockerでの起動](../doc/03_detailed_design/06_docker.md)にあります。

> **注意**: `compose.yaml` のデータベースは、VS Codeから起動したときも、Dockerでアプリを起動したときも使われます。`compose.yaml` に対して `down -v` を実行すると、登録した家計のデータがすべて消え、元に戻せません。
