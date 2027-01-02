"use strict";

// 取り込む内容の確認画面。カテゴリの変更、未分類だけの表示、件数と合計の計算。
// ここでの計算は表示のためだけに使い、登録できるかは、送った後にサーバーで確認する

const registerForm = document.getElementById("register-form");
const monthInput = document.getElementById("paymentMonth");
const monthError = document.getElementById("paymentMonth-error");
const details = document.getElementById("details");
const uncategorizedOnly = document.getElementById("uncategorized-only");
const registerButton = document.getElementById("register");
// 取り込み済みの月がなければ、属性もない
const importedMonths = (monthInput.dataset.importedMonths ?? "").split(" ");

// すべての明細。表の行と、計算に使う値
const rows = [...details.rows].map(createRow);

/** 表の行から明細の値を読み取り、カテゴリの名前を、選択できる欄に置き換える。 */
function createRow(element) {
    const {row, amount, shopName, assigned} = element.dataset;
    const categoryCell = element.querySelector("[data-category]");
    const select = document.getElementById("category-select").content.querySelector("select").cloneNode(true);
    select.value = categoryCell.dataset.category;
    select.setAttribute("aria-label", fillText(details.dataset.categoryLabel, shopName ?? details.dataset.noShopName));
    categoryCell.replaceChildren(select);
    return {
        element,
        number: row,
        amount: Number(amount),
        // 店名がなければ undefined
        shopName,
        assigned,
        select,
        // 手入力の明細と重ならなければ null
        includeBox: element.querySelector("input[name=include]"),
    };
}

// --- カテゴリの変更 ---

/** 変えたカテゴリを、同じ店名のすべての明細に反映する。店名のない明細は、その1件だけを変える。 */
function applyCategory(changed) {
    const sameShopRows = rows.filter((row) => row === changed || (row.shopName && row.shopName === changed.shopName));
    sameShopRows.forEach((row) => {
        row.select.value = changed.select.value;
        showCategoryChange(row);
        // 「未分類だけを表示」で隠していた明細が、未分類に変わった場合
        if (isUncategorized(row)) {
            row.element.hidden = false;
        }
    });
}

/** カテゴリが、サーバーが割り当てたものから変わっているかを調べる。 */
function isCategoryChanged(row) {
    return row.select.value !== row.assigned;
}

/** カテゴリを変えた明細に、色を付ける。 */
function showCategoryChange(row) {
    row.element.classList.toggle("changed", isCategoryChanged(row));
}

/** 分類が決まっていない明細かを調べる。 */
function isUncategorized(row) {
    return row.select.value === details.dataset.uncategorized;
}

/** 変更したカテゴリを送るための隠し項目を作る。1回に送れる項目の数に上限があるため、同じ店名は1件だけにする。 */
function createCategoryInputs() {
    const sentShopNames = new Set();
    const inputs = [];
    for (const row of rows.filter(isCategoryChanged)) {
        if (row.shopName && sentShopNames.has(row.shopName)) {
            continue;
        }
        sentShopNames.add(row.shopName);
        const input = document.createElement("input");
        input.type = "hidden";
        input.name = "category";
        input.value = `${row.number}:${row.select.value}`;
        inputs.push(input);
    }
    document.getElementById("category-inputs").replaceChildren(...inputs);
}

// --- 未分類だけの表示 ---

/** 利用者の確認が必要な明細かを調べる。手入力と重なる明細、重なりが変わった明細、金額が分かれているおそれのある明細が当てはまる。 */
function needsCheck(row) {
    const {change, splitAmount} = row.element.dataset;
    return row.includeBox !== null || change !== undefined || splitAmount !== undefined;
}

/**
 * 「未分類だけを表示」の選択に合わせて、分類済みの明細を隠すか、すべて表示する。見落とさないよう、確認が必要な明細は隠さない。
 *
 * カテゴリを変えたときには呼ばない。変えた明細がすぐに消え、選び間違いに気づけなくなるのを防ぐため。
 */
function showUncategorizedOnly() {
    rows.forEach((row) => {
        row.element.hidden = uncategorizedOnly.checked && !isUncategorized(row) && !needsCheck(row);
    });
}

// --- 支払月、件数、合計 ---

/** 支払月が選ばれていて、アプリで扱う範囲の中かを調べる。 */
function isMonthSelected() {
    return monthInput.value !== "" && monthInput.validity.valid;
}

/** 選ばれている支払月を、年と月の数に分ける。 */
function yearAndMonth() {
    return monthInput.value.split("-").map(Number);
}

/** 選ばれている支払月が、取り込み済みかを調べる。 */
function isMonthImported() {
    return isMonthSelected() && importedMonths.includes(monthInput.value);
}

/** 支払月を登録に使えない理由を返す。使えれば、空文字を返す。 */
function monthErrorText() {
    if (!isMonthSelected()) {
        return monthInput.dataset.required;
    }
    if (isMonthImported()) {
        return fillText(monthInput.dataset.imported, ...yearAndMonth());
    }
    return "";
}

/** 支払月を登録に使えない理由を表示する。空文字なら、表示を消す。 */
function showMonthError(errorText) {
    monthError.textContent = errorText;
    monthError.hidden = errorText === "";
    if (errorText) {
        monthInput.setAttribute("aria-invalid", "true");
    } else {
        monthInput.removeAttribute("aria-invalid");
    }
}

/** 明細の件数と金額の合計を、「3件　4,300円」の形にする。 */
function countAndTotal(targetRows) {
    const total = targetRows.reduce((sum, row) => sum + row.amount, 0);
    const text = document.getElementById("included").dataset.text;
    return fillText(text, formatNumber(targetRows.length), formatNumber(total));
}

/** 3桁ごとに「,」で区切る。 */
function formatNumber(number) {
    return number.toLocaleString("ja-JP");
}

/** 画面の下の帯に、登録する支払月と件数を表示する。支払月が選ばれていなければ、何も表示しない。 */
function showActionSummary(includedCount) {
    document.getElementById("summary").hidden = !isMonthSelected();
    if (!isMonthSelected()) {
        return;
    }
    const month = document.getElementById("summary-month");
    const count = document.getElementById("summary-count");
    month.textContent = fillText(month.dataset.text, ...yearAndMonth());
    count.textContent = fillText(count.dataset.text, formatNumber(includedCount));
}

/** 今の選択に合わせて、件数、合計、支払月の誤りの表示と、「登録する」を押せるかを変える。 */
function showSummary() {
    const includedRows = rows.filter((row) => row.includeBox?.checked ?? true);
    const leftOutRows = rows.filter((row) => row.includeBox?.checked === false);
    document.getElementById("included").textContent = countAndTotal(includedRows);
    document.getElementById("left-out").textContent = countAndTotal(leftOutRows);
    document.getElementById("left-out-box").hidden = leftOutRows.length === 0;
    document.getElementById("uncategorized-count").textContent = formatNumber(rows.filter(isUncategorized).length);
    showActionSummary(includedRows.length);

    const errorText = monthErrorText();
    showMonthError(errorText);
    document.getElementById("imported-month-link").hidden = !isMonthImported();
    const isMismatched = registerButton.dataset.mismatched !== undefined;
    registerButton.disabled = isMismatched || errorText !== "" || includedRows.length === 0;
}

// --- 操作したとき ---

details.addEventListener("change", (event) => {
    const changed = rows.find((row) => row.select === event.target);
    if (changed) {
        applyCategory(changed);
    }
    showSummary();
});
monthInput.addEventListener("input", showSummary);
uncategorizedOnly.addEventListener("change", showUncategorizedOnly);
// 重なる明細がなければ、ボタンもない
document.getElementById("overlap-count")?.addEventListener("click", () => {
    const firstBox = details.querySelector("input[name=include]");
    firstBox.scrollIntoView({block: "center"});
    firstBox.focus();
});
registerForm.addEventListener("submit", createCategoryInputs);
// 入力の欄やチェックでEnterを押すと、確認の途中でも登録されるため止める。「登録する」の上では、Enterでも登録できる
registerForm.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && event.target.matches("input")) {
        event.preventDefault();
    }
});

// --- 画面を開いたとき ---

rows.forEach(showCategoryChange);
// 「戻る」で開いたときは、common.js がすべてのボタンを押せる状態に戻すため、今の選択に合わせ直す
window.addEventListener("pageshow", showSummary);
showSummary();
