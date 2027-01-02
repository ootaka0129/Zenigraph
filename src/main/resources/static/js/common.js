"use strict";

// すべての画面で使う処理。ほかのJavaScriptより先に読み込まれる

// 取り込めるCSVの大きさの上限（1MB）。サーバーの application.properties の上限と同じ値にする
const MAX_CSV_BYTES = 1024 * 1024;

/**
 * JSONを取得する。通信できないときと、200以外のときは、同じ失敗として例外を投げる。
 *
 * signal は、途中で中止するための AbortSignal。中止した場合も例外になる。中止しないなら省く。
 */
async function fetchJson(url, signal) {
    const response = await fetch(url, {signal});
    if (response.status !== 200) {
        throw new Error("読み込めませんでした");
    }
    return response.json();
}

/** 文言の {0}、{1} などを、渡した値に順に置き換える。 */
function fillText(text, ...values) {
    return text.replace(/\{(\d)\}/g, (_, index) => values[index]);
}

/** 数を3桁ごとに「,」で区切る。 */
function formatNumber(number) {
    return number.toLocaleString("ja-JP");
}

// --- 表示する月の切り替え ---

/**
 * 年月の欄を変えたときに open を呼ぶ。欄の値が空か、範囲の外のときに何もしないことは、open の側で決める。
 *
 * カレンダーで選んだ年月は、変えたらすぐに開く。キー入力では「12」の「1」の時点でも change が起きるため、Enterを押すか、欄を離れるまで待つ。
 */
function watchMonthInput(monthInput, open) {
    // 年月の変更が、キー入力の途中のものかどうか
    let isTyping = false;
    // 年月が、画面を開いたときから変わっているか
    const isChanged = () => monthInput.value !== monthInput.defaultValue;

    monthInput.addEventListener("change", () => {
        if (!isTyping) {
            open();
        }
    });
    monthInput.addEventListener("keydown", (event) => {
        if (event.key !== "Enter") {
            isTyping = true;
        } else if (isChanged()) {
            event.preventDefault();
            open();
        }
    });
    // キー入力の後に、マウスでカレンダーを開いて選び直した場合
    monthInput.addEventListener("pointerdown", () => {
        isTyping = false;
    });
    monthInput.addEventListener("blur", () => {
        if (isTyping && isChanged()) {
            open();
        }
    });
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
