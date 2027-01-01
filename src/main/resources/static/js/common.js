"use strict";

/** JSONを取得する。通信できないときと、200以外のときは、同じ失敗として扱う。 */
async function fetchJson(url) {
    const response = await fetch(url);
    if (response.status !== 200) {
        throw new Error("読み込めませんでした");
    }
    return response.json();
}

/** 続けて押して二重に登録されるのを防ぐ。 */
function disableButtons(form) {
    form.querySelectorAll("button").forEach((button) => {
        button.disabled = true;
        button.dataset.sending = "";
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

// 「戻る」で、送信した直後の画面がそのまま復元された場合
window.addEventListener("pageshow", (event) => {
    if (!event.persisted) {
        return;
    }
    if (document.querySelector("[data-reload-on-back]")) {
        location.reload();
        return;
    }
    document.querySelectorAll("[data-sending]").forEach((button) => {
        button.disabled = false;
        delete button.dataset.sending;
    });
});

// 誤りのある最初の項目に移動する。画面の下のほうの誤りに気づけるようにするため
const invalid = document.querySelector("[aria-invalid]");
if (invalid) {
    (invalid.matches("input, textarea") ? invalid : invalid.querySelector("input"))?.focus();
}
