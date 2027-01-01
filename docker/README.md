# データベースの設定

[← トップに戻る](../README.md)

| ファイル | 用途 |
|---|---|
| [compose.yaml](compose.yaml) | 家計のデータを保存するデータベース |
| [compose.test.yaml](compose.test.yaml) | 自動テスト専用のデータベース。止めるとデータは消える |
| [dbhub.toml](dbhub.toml) | Claude Codeからテスト用のデータベースを見るための設定。使い方は[Claude Codeの設定](../.claude/README.md)を参照 |

起動と停止の方法は[ソースコードの説明](../src/README.md)を参照してください。

> **注意**: `compose.yaml` に対して `down -v` を実行すると、登録した家計のデータがすべて消え、元に戻せません。
