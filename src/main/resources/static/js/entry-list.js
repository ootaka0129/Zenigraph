"use strict";

// 明細の一覧の絞り込み。条件を変えたら、GETで一覧を開き直す。明細を表示し直す処理は、ここでは作らない

const filter = document.getElementById("filter");
const monthInput = filter.querySelector("input[name=month]");

/** 今の条件で一覧を開き直す。年月が空か、範囲の外なら何もしない。 */
function openList() {
    if (filter.checkValidity()) {
        filter.submit();
    }
}

watchMonthInput(monthInput, openList);

// 基準とカテゴリは、変えたらすぐに開く
filter.addEventListener("change", (event) => {
    if (event.target !== monthInput) {
        openList();
    }
});
