"use strict";

// すべての画面で使う処理。ほかのJavaScriptより先に読み込まれる

// 取り込めるCSVの大きさの上限（1MB）。サーバーの application.properties の上限と同じ値にする
const MAX_CSV_BYTES = 1024 * 1024;

/** JSONを取得する。通信できないときと、200以外のときは、同じ失敗として例外を投げる。 */
async function fetchJson(url) {
    const response = await fetch(url);
    if (response.status !== 200) {
        throw new Error("読み込めませんでした");
    }
    return response.json();
}

/** 文言の {0}、{1} などを、渡した値に順に置き換える。 */
function fillText(text, ...values) {
    return text.replace(/\{(\d)\}/g, (_, index) => values[index]);
}

// --- フォームの送信 ---

/** フォームのボタンを押せなくし、続けて押して二重に登録されるのを防ぐ。 */
function disableButtons(form) {
    form.querySelectorAll("button").forEach((button) => {
        button.disabled = true;
        button.dataset.sending = "";
    });
}

/** disableButtons で押せなくしたボタンを、元に戻す。 */
function restoreButtons() {
    document.querySelectorAll("[data-sending]").forEach((button) => {
        button.disabled = false;
        delete button.dataset.sending;
    });
}

/** 確認のダイアログを開き、実行を選んだときだけ送信する。 */
function confirmAndSubmit(form) {
    const dialog = document.getElementById(form.dataset.confirm);
    dialog.querySelector("[data-summary]").textContent = form.dataset.summary;
    // Escで閉じると値が変わらないため、前に選んだ値を消しておく
    dialog.returnValue = "";
    dialog.onclose = () => {
        if (dialog.returnValue === "ok") {
            disableButtons(form);
            form.submit();
        }
    };
    dialog.showModal();
}

document.addEventListener("submit", (event) => {
    const form = event.target;
    // ダイアログを閉じる form と、一覧を絞り込む form は対象にしない
    if (event.defaultPrevented || form.method !== "post") {
        return;
    }
    if (form.dataset.confirm) {
        event.preventDefault();
        confirmAndSubmit(form);
    } else {
        disableButtons(form);
    }
});

// --- 画面を開いたとき ---

// JavaScriptが動くときだけ使えるものは、HTMLでは隠してある
document.querySelectorAll("[data-needs-script]").forEach((element) => {
    element.hidden = false;
});

/** 誤りのある最初の項目に移動し、画面の下のほうの誤りにも気づけるようにする。選択肢の並びでは、隠れて使えないものを除いた最初のものに移る。 */
function focusFirstInvalid() {
    const invalid = document.querySelector("[aria-invalid]");
    if (!invalid) {
        return;
    }
    const input = invalid.matches("input, select, textarea") ? invalid : invalid.querySelector("input:enabled");
    input?.focus();
}

// 先に移動すると、その後に画面ごとのJavaScriptが項目を隠したときに、フォーカスが外れる。隠し終わるまで待つ
document.addEventListener("DOMContentLoaded", focusFirstInvalid);

// 「戻る」で、送信した直後の画面がそのまま復元された場合。ボタンは押せないままで、一覧の内容も古いため、直す
window.addEventListener("pageshow", (event) => {
    if (!event.persisted) {
        return;
    }
    if (document.querySelector("[data-reload-on-back]")) {
        location.reload();
    } else {
        restoreButtons();
    }
});
