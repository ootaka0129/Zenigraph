"use strict";

// 手入力の登録と編集の画面。区分による項目の切り替えと、店名の候補

const entryForm = document.getElementById("entry-form");
const shopInput = document.getElementById("shopName");
const shopLabel = document.getElementById("shop-label");
const shopOptions = document.getElementById("shop-options");
const paymentMethod = document.getElementById("payment-method");

// 今の画面に表示している区分（EXPENSE か INCOME）
let shownType = null;
// 今の区分の、すべての店名の候補
let shops = [];

// --- 区分の切り替え ---

/** 選ばれている区分に合わせて、表示する項目、店名の見出し、店名の候補を切り替える。 */
function showSelectedType() {
    const type = entryForm.querySelector("input[name=entryType]:checked")?.value;
    if (!type || type === shownType) {
        return;
    }
    shownType = type;
    setShown(paymentMethod, type === "EXPENSE");
    shopLabel.textContent = type === "INCOME" ? shopLabel.dataset.income : shopLabel.dataset.expense;
    entryForm.querySelectorAll("[data-type]").forEach((categories) => showCategories(categories, type));
    loadShops(type);
}

/** 項目を表示するか隠す。隠した項目は、送信もしない。 */
function setShown(field, shown) {
    field.hidden = !shown;
    field.querySelectorAll("input").forEach((input) => {
        input.disabled = !shown;
    });
}

/** 選ばれた区分のカテゴリだけを表示する。隠すほうは、選択も外す。 */
function showCategories(categories, type) {
    const shown = categories.dataset.type === type;
    setShown(categories, shown);
    if (!shown) {
        categories.querySelectorAll("input").forEach((input) => {
            input.checked = false;
        });
    }
}

// --- 店名の候補 ---

/** 区分に合う店名の候補を取得する。店名は自由に入力できるため、取得できなければ候補を出さないだけにする。 */
async function loadShops(type) {
    shops = [];
    closeOptions();
    const loaded = await fetchJson(`/api/shops?type=${type}`).catch(() => []);
    // 取得している間に区分が変わった場合は、古い応答を使わない
    if (type !== shownType) {
        return;
    }
    shops = loaded;
    if (document.activeElement === shopInput) {
        showOptions();
    }
}

/** 入力した文字を含む候補を表示する。大文字と小文字は区別しない。 */
function showOptions() {
    const text = shopInput.value.trim().toLowerCase();
    const matches = shops.filter((shop) => shop.toLowerCase().includes(text));
    shopOptions.replaceChildren(...matches.map(createOption));
    setOptionsOpen(matches.length > 0);
}

/** 候補の一覧を閉じる。入力した店名は変えない。 */
function closeOptions() {
    setOptionsOpen(false);
}

/** 候補の一覧を開くか閉じ、読み上げソフトにも伝える。どちらの場合も、選んでいる候補はない状態にする。 */
function setOptionsOpen(open) {
    shopOptions.hidden = !open;
    shopInput.setAttribute("aria-expanded", String(open));
    shopInput.removeAttribute("aria-activedescendant");
}

/** 候補1件の要素を作る。店名は、HTMLではなく文字として入れる。 */
function createOption(shop, index) {
    const option = document.createElement("li");
    option.id = `shop-option-${index}`;
    option.setAttribute("role", "option");
    option.setAttribute("aria-selected", "false");
    option.textContent = shop;
    return option;
}

/** 候補を店名の欄に入れて、一覧を閉じる。 */
function choose(option) {
    shopInput.value = option.textContent;
    closeOptions();
}

/** 候補の選択を、下（1）か上（-1）に1つ動かす。端まで来たら、反対の端に移る。 */
function moveSelection(step) {
    if (shopOptions.hidden) {
        showOptions();
    }
    const options = [...shopOptions.children];
    if (options.length === 0) {
        return;
    }
    const current = options.indexOf(selectedOption());
    const isFirstMoveUp = current < 0 && step < 0;
    const next = isFirstMoveUp ? options.length - 1 : (current + step + options.length) % options.length;
    options.forEach((option, index) => option.setAttribute("aria-selected", String(index === next)));
    options[next].scrollIntoView({block: "nearest"});
    shopInput.setAttribute("aria-activedescendant", options[next].id);
}

/** 上下キーで選んでいる候補を返す。なければ null を返す。 */
function selectedOption() {
    return shopOptions.querySelector("[aria-selected=true]");
}

/** 候補を選んでいるときだけ、Enterで決定する。選んでいなければ、通常の送信に任せる。 */
function chooseByEnter(event) {
    const selected = shopOptions.hidden ? null : selectedOption();
    if (selected) {
        event.preventDefault();
        choose(selected);
    }
}

shopInput.addEventListener("keydown", (event) => {
    // 日本語の変換を決めるEnterなどで、候補が選ばれるのを防ぐ
    if (event.isComposing) {
        return;
    }
    switch (event.key) {
        case "ArrowDown":
            event.preventDefault();
            moveSelection(1);
            break;
        case "ArrowUp":
            event.preventDefault();
            moveSelection(-1);
            break;
        case "Escape":
            closeOptions();
            break;
        case "Enter":
            chooseByEnter(event);
            break;
    }
});
shopInput.addEventListener("focus", showOptions);
shopInput.addEventListener("input", showOptions);
shopInput.addEventListener("blur", closeOptions);

// click では、先に入力欄からフォーカスが外れて候補が閉じる
shopOptions.addEventListener("mousedown", (event) => {
    event.preventDefault();
    const option = event.target.closest("li");
    if (option) {
        choose(option);
    }
});

// --- 画面を開いたとき ---

entryForm.addEventListener("change", (event) => {
    if (event.target.name === "entryType") {
        showSelectedType();
    }
});
// 「戻る」で開いたときは、ブラウザが後から区分を復元することがある
window.addEventListener("pageshow", showSelectedType);
showSelectedType();
