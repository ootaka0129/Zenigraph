"use strict";

// 明細の一覧の絞り込み。条件を変えたら、GETで一覧を開き直す。明細を表示し直す処理は、ここでは作らない

const filter = document.getElementById("filter");
const monthInput = filter.querySelector("input[name=month]");

// 年月の変更が、キー入力の途中のものかどうか
let isTypingMonth = false;

/** 今の条件で一覧を開き直す。年月が空か、範囲の外なら何もしない。 */
function openList() {
    if (filter.checkValidity()) {
        filter.submit();
    }
}

/** 年月が、画面を開いたときから変わっているかを調べる。 */
function isMonthChanged() {
    return monthInput.value !== monthInput.defaultValue;
}

// 基準、カテゴリ、カレンダーで選んだ年月は、変えたらすぐに開く。
// 年月のキー入力では「12」の「1」の時点でも change が起きるため、Enterを押すか、欄を離れるまで待つ
filter.addEventListener("change", (event) => {
    if (event.target === monthInput && isTypingMonth) {
        return;
    }
    openList();
});

monthInput.addEventListener("keydown", (event) => {
    if (event.key !== "Enter") {
        isTypingMonth = true;
    } else if (isMonthChanged()) {
        event.preventDefault();
        openList();
    }
});

// キー入力の後に、マウスでカレンダーを開いて選び直した場合
monthInput.addEventListener("pointerdown", () => {
    isTypingMonth = false;
});

monthInput.addEventListener("blur", () => {
    if (isTypingMonth && isMonthChanged()) {
        openList();
    }
});
