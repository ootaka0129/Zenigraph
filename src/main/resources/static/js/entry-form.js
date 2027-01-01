"use strict";

const entryForm = document.getElementById("entry-form");
const shopInput = document.getElementById("shopName");
const shopLabel = document.getElementById("shop-label");
const shopOptions = document.getElementById("shop-options");
const paymentMethod = document.getElementById("payment-method");

let shownType = null;
let shops = [];

// --- 区分の切り替え ---

function setShown(box, shown) {
    box.hidden = !shown;
    box.querySelectorAll("input").forEach((input) => {
        input.disabled = !shown;
    });
}

function showType() {
    const type = entryForm.querySelector("input[name=entryType]:checked")?.value;
    if (!type || type === shownType) {
        return;
    }
    shownType = type;
    setShown(paymentMethod, type === "EXPENSE");
    shopLabel.textContent = type === "INCOME" ? shopLabel.dataset.income : shopLabel.dataset.expense;
    entryForm.querySelectorAll("[data-type]").forEach((group) => {
        const shown = group.dataset.type === type;
        setShown(group, shown);
        if (!shown) {
            group.querySelectorAll("input").forEach((input) => {
                input.checked = false;
            });
        }
    });
    loadShops(type);
}

// --- 店名の候補 ---

async function loadShops(type) {
    shops = [];
    closeOptions();
    let loaded = [];
    try {
        loaded = await fetchJson(`/api/shops?type=${type}`);
    } catch {
        // 店名は自由に入力できるため、候補を出さないだけにする
    }
    // 取得している間に区分が変わった場合は、古い応答を使わない
    if (type === shownType) {
        shops = loaded;
        if (document.activeElement === shopInput) {
            showOptions();
        }
    }
}

function showOptions() {
    const text = shopInput.value.trim().toLowerCase();
    const matches = shops.filter((shop) => shop.toLowerCase().includes(text));
    shopOptions.replaceChildren(...matches.map((shop, index) => {
        const item = document.createElement("li");
        item.id = `shop-option-${index}`;
        item.setAttribute("role", "option");
        item.setAttribute("aria-selected", "false");
        item.textContent = shop;
        return item;
    }));
    shopOptions.hidden = matches.length === 0;
    shopInput.setAttribute("aria-expanded", String(matches.length > 0));
    shopInput.removeAttribute("aria-activedescendant");
}

function closeOptions() {
    shopOptions.hidden = true;
    shopInput.setAttribute("aria-expanded", "false");
    shopInput.removeAttribute("aria-activedescendant");
}

function choose(item) {
    shopInput.value = item.textContent;
    closeOptions();
}

function moveSelection(step) {
    if (shopOptions.hidden) {
        showOptions();
    }
    const items = [...shopOptions.children];
    if (items.length === 0) {
        return;
    }
    const current = items.findIndex((item) => item.getAttribute("aria-selected") === "true");
    const next = current < 0 && step < 0 ? items.length - 1 : (current + step + items.length) % items.length;
    items.forEach((item, index) => item.setAttribute("aria-selected", String(index === next)));
    items[next].scrollIntoView({block: "nearest"});
    shopInput.setAttribute("aria-activedescendant", items[next].id);
}

shopInput.addEventListener("keydown", (event) => {
    // 日本語の変換を決めるEnterなどで、候補が選ばれるのを防ぐ
    if (event.isComposing) {
        return;
    }
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
        event.preventDefault();
        moveSelection(event.key === "ArrowDown" ? 1 : -1);
    } else if (event.key === "Escape") {
        closeOptions();
    } else if (event.key === "Enter" && !shopOptions.hidden) {
        const selected = shopOptions.querySelector("[aria-selected=true]");
        if (selected) {
            event.preventDefault();
            choose(selected);
        }
    }
});
shopInput.addEventListener("focus", showOptions);
shopInput.addEventListener("input", showOptions);
shopInput.addEventListener("blur", closeOptions);

// click では、先に入力欄からフォーカスが外れて候補が閉じる
shopOptions.addEventListener("mousedown", (event) => {
    event.preventDefault();
    const item = event.target.closest("li");
    if (item) {
        choose(item);
    }
});

entryForm.addEventListener("change", (event) => {
    if (event.target.name === "entryType") {
        showType();
    }
});
// 「戻る」で開いたときは、ブラウザが後から区分を復元することがある
window.addEventListener("pageshow", showType);
showType();
