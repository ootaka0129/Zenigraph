# ブランチ運用ガイド

[← マニュアル・ガイドに戻る](README.md)

開発メンバー（PG）向けに、ブランチの作り方からマージ後の片付けまでをまとめたドキュメントです。

- 作成日: 2027-01-02
- 状態: 確定
- 関連資料: [コードレビューガイド](01_code_review_guide.md)、[ソースコードの説明](../../src/README.md)

---

## 1. ブランチの種類

| ブランチ | 用途 | 作る元 | マージ先 |
|---|---|---|---|
| `main` | リリースした状態 | なし | なし |
| `develop` | 次のリリースに向けた最新の状態（GitHubのデフォルトブランチ） | なし | `main` |
| `feature/〇〇` | 機能の追加と変更、資料や設定の変更 | `develop` | `develop` |
| `fix/〇〇` | 不具合の修正 | `develop` | `develop` |

```mermaid
gitGraph
    commit id: "最初"
    branch develop
    commit id: "開発の開始"
    branch feature/A
    commit id: "変更1"
    commit id: "変更2"
    checkout develop
    merge feature/A id: "PRでマージ"
    checkout main
    merge develop id: "リリース"
```

- `main` と `develop` には直接pushしない。必ずPRを通す
- 1つのブランチでは、1つの目的だけを扱う。途中で別のことに気づいたら、Issueに書くか、別のブランチで行う
- 長く残さない。PRの目安は400行以内とし、大きい機能は複数のブランチに分ける

---

## 2. 名前の付け方

`種類/内容` の形で、内容は英語の小文字と `-` で短く書く。

| 良い例 | 避ける例 | 理由 |
|---|---|---|
| `feature/entry-list` | `feature/update` | 何をするか分からない |
| `fix/payment-date` | `fix/bug1` | 何を直すか分からない |
| `feature/csv-import` | `feature/CSV取り込み` | 大文字や日本語は、環境によって扱いにくい |

ブランチ名は公開されます。カード会社、決済サービス、金融機関の名前や、個人情報を入れないでください。

---

## 3. 作業の流れ

### ① ブランチを作る

最新の `develop` から作ります。

```powershell
git switch develop
git pull --ff-only
git status                       # 「ahead」と出ないことを確認する
git switch -c feature/entry-list
```

`git pull` が止まったときや、`git status` に「ahead」と出たときは、手元の `develop` に余計なコミットがあります。そのままブランチを作るとPRに混ざるため、先に「5. 困ったとき」を見てください。

### ② 変更してコミットする

```powershell
git status              # 変更したファイルを確認する
git diff                # 変更した内容を確認する
git add <ファイル名>
git diff --staged       # コミットする内容をもう一度確認する
git commit -m "明細の一覧を追加 (#11)"
```

- メッセージには、何をしたかを日本語で短く書き、関連するIssueがあれば番号を付ける
- コミットの前に、家計のデータ、個人情報、パスワード、金融機関などの名前がないか確認する。一度pushすると、後で消しても履歴などに残ることがある
- 除外されたファイルを `git add -f` で追加しない

### ③ pushしてPRを作る

```powershell
git push -u origin feature/entry-list
```

GitHubで、`develop` へのPRを作ります。書き方は[コードレビューガイド](01_code_review_guide.md)の§3-1を見てください。PRを作ると、CI（書式の確認、テスト、ビルド）が自動で動きます。

### ④ マージする

CIの成功とレビューを確認してから、人がマージします。マージの方法は、マージ先によって変えます。

| PR | 選ぶ方法 | 理由 |
|---|---|---|
| `feature/`、`fix/` → `develop` | **Squash and merge** | 作業中の細かいコミットが1つにまとまり、履歴が読みやすい |
| `develop` → `main` | **Create a merge commit** | Squashを使うと、2回目からのリリースで、変更していない場所まで競合することがある |

マージのボタンの横の「▼」で選べます。前に選んだ方法が残るため、`main` へのマージでは必ず確かめてください。

### ⑤ 片付ける

GitHubで、マージしたPRの「Delete branch」を押してから、手元のブランチも消します。

```powershell
git status                           # 作業していたブランチで、「ahead」とコミットしていない変更がないことを確認する
git switch develop
git pull --ff-only
git fetch --prune                    # GitHubで消したブランチの情報を、手元からも消す
git branch -D feature/entry-list
```

- Squashでマージしたブランチは、Gitからは未マージに見えるため、`-d` では消せないことがあります。`-D` は確認なしで消すので、**PRがマージ済みか、先にGitHubで確かめてください**
- `git status` に「ahead」と出たら、pushしていないコミットがあり、PRには入っていません。必要な変更なら、消さずに残してください
- マージしたブランチは使い回さず、次の作業では新しく作ります。使い続けると、同じ変更どうしで競合することがあります

---

## 4. 作業中に develop が進んだとき

PRに「競合している」と表示されたときや、ほかの変更を使いたいときは、作業中のブランチに `develop` を取り込みます。

```powershell
git fetch origin
git merge origin/develop
```

競合したら、次の順に直します。

1. `git status` で、競合したファイルを確認する
2. ファイルを開き、`<<<<<<<`、`=======`、`>>>>>>>` で囲まれた部分を、正しい内容に直す。3種類の印はすべて消す
3. `.\mvnw.cmd verify` を通す（テスト用のデータベースの起動は[ソースコードの説明](../../src/README.md)を参照）
4. `git add <ファイル名>` の後、`git commit` を実行する

競合しなかった場合も、最後に `git push` を実行します。pushするまで、PRには反映されません。PRの競合の表示が消えたことと、CIの成功を確認してください。

途中でやめるときは `git merge --abort` を実行すると、取り込む前に戻ります。

`git rebase` は使いません。pushした履歴を書き換えることになり、強制的なpush（`--force`）が必要になるためです。

---

## 5. 困ったとき

### develop に直接コミットしてしまった（pushする前）

コミットを新しいブランチに移し、手元の `develop` をGitHubと同じ状態に戻します。

```powershell
git switch -c feature/entry-list
git branch -f develop origin/develop
```

必ずこの順に実行してください。1行目で、コミットが新しいブランチに残ります。

### 途中の変更を残して、別のブランチに移りたい

```powershell
git stash push -u -m "一覧の途中"
git switch <別のブランチ>

# 元のブランチに戻ったら
git stash list                  # 戻したい退避の番号を確認する
git stash apply 'stash@{0}'     # 確認した番号を指定する
```

`git stash apply` は、退避した内容も残します。戻したことを確かめてから、`git stash drop 'stash@{0}'` で消してください。番号は新しい退避ほど小さく、退避や削除のたびに変わります。省くと最新の退避が対象になるため、毎回 `git stash list` で確かめて指定します。

### 公開してはいけない情報をpushしてしまった

1. パスワードやAPIキーなら、すぐに無効にして作り直す
2. 新しいコミットで消すだけでは、履歴から見えたままになる。それ以上pushせず、GitHubの[機密データの削除の説明](https://docs.github.com/ja/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)に従う

---

## 6. リリース

1. `develop` のCIが成功していることを確認する
2. `develop` から `main` へのPRを作る
3. 人が確認し、**Create a merge commit** でマージする
4. `develop` は消さない。マージした後に表示される「Delete branch」も押さない

リリースした後に見つかった不具合も、`develop` から `fix/〇〇` を作って直し、もう一度リリースします。自分だけが使うアプリのため、`main` から直接直すための専用のブランチは作りません。

---

## 7. Claude Codeに頼むとき

頼み方、PRの確かめ方、マージの後にすることは、[作業の進め方ガイド](04_workflow_guide.md)にまとめています。

- ブランチの作成、コミット、push、PRの作成は頼めます。pushの前には、許可を求める確認が出ます
- マージは必ず人が行います。Claudeは、頼まれてもマージしません
- マージしたら、そのことを伝えてください。Claudeがマージを確認し、最新の `develop` から次のブランチを作ります
