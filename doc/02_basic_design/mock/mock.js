// モックの共通部分。データはすべて架空のもので、保存はしない。
const CARD = "カードA";
const MANUAL = "手入力";

// 区分, 利用日, 支払日, 店名, カテゴリ, 金額, 入力元, 備考
const DATA = [
    ["in", "2030-04-25", "2030-04-25", "架空株式会社", "給与", 250000, MANUAL, ""],
    ["out", "2030-04-01", "2030-04-01", "見本不動産", "住居費", 70000, MANUAL, "4月分"],
    ["out", "2030-04-06", "2030-04-06", "サンプル食堂", "交際費", 4200, MANUAL, ""],
    ["out", "2030-04-10", "2030-04-10", "架空電力", "水道光熱費", 8600, MANUAL, ""],
    ["out", "2030-04-13", "2030-04-13", "見本青果店", "食費", 1350, MANUAL, ""],
    ["out", "2030-04-18", "2030-04-18", "架空クリニック", "医療", 2400, MANUAL, ""],
    ["out", "2030-03-08", "2030-04-20", "見本スーパー", "食費", 6480, CARD, ""],
    ["out", "2030-03-12", "2030-04-20", "架空モバイル", "通信費", 4980, CARD, ""],
    ["out", "2030-03-20", "2030-04-20", "サンプル書店", "娯楽", 3300, CARD, ""],
    ["out", "2030-03-24", "2030-04-20", "見本スーパー", "食費", 7210, CARD, ""],
    ["out", "2030-03-28", "2030-04-20", "架空鉄道", "交通費", 5000, CARD, ""],
    ["out", "2030-03-29", "2030-04-20", "見本雑貨店", "日用品", -1200, CARD, "返品"],
    ["out", "2030-04-03", "2030-05-20", "見本スーパー", "食費", 5980, CARD, ""],
    ["out", "2030-04-12", "2030-05-20", "架空モバイル", "通信費", 4980, CARD, ""],
    ["out", "2030-04-14", "2030-05-20", "サンプル書店", "娯楽", 1800, CARD, ""],
    ["out", "2030-04-16", "2030-05-20", "見本雑貨店", "日用品", 3260, CARD, ""],
    ["out", "2030-04-20", "2030-05-20", "見本スーパー", "食費", 8120, CARD, ""],
    ["out", "2030-04-27", "2030-05-20", "架空鉄道", "交通費", 5000, CARD, ""],
    ["out", "2030-04-28", "2030-05-20", "サンプルネットショップ", "未分類", 2980, CARD, ""],
].map(([type, used, paid, shop, cat, amount, src, memo], id) => ({id, type, used, paid, shop, cat, amount, src, memo}));

const CATS = {
    out: ["食費", "日用品", "住居費", "水道光熱費", "通信費", "交通費", "娯楽", "交際費", "医療", "その他", "未分類"],
    in: ["給与", "その他"],
};
const SOURCES = [
    {id: 1, name: CARD, charset: "UTF-8", closing: 31, offset: 1, pay: 20},
    {id: 2, name: "カードB", charset: "Shift_JIS", closing: 20, offset: 1, pay: 5},
    {id: 3, name: "コード決済C", charset: "UTF-8", closing: null, offset: null, pay: null},
];
const BASIS = [["paid", "支払いベース"], ["used", "利用ベース"]];
const QUERY = new URLSearchParams(location.search);

const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];
const yen = (n) => n.toLocaleString("ja-JP") + "円";
const ymd = (date) => date.replaceAll("-", "/");
const ymText = (month) => `${+month.slice(0, 4)}年${+month.slice(5)}月`;
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
const inMonth = (basis, month) => DATA.filter((e) => e[basis].startsWith(month));
const sum = (entries, type) => entries.filter((e) => e.type === type).reduce((n, e) => n + e.amount, 0);
const addMonth = (month, n) => {
    const d = new Date(Date.UTC(+month.slice(0, 4), +month.slice(5) - 1 + n, 1));
    return d.toISOString().slice(0, 7);
};
const closingText = (s) => {
    if (!s.closing) {
        return "締め日なし（まだ取り込めません）";
    }
    const day = (n, last) => (n === 31 ? last : `${n}日`);
    const month = s.offset === 0 ? "当月" : s.offset === 1 ? "翌月" : `${s.offset}か月後の`;
    return `${day(s.closing, "月末")}締め、${month}${day(s.pay, "末日")}払い`;
};

/** 2つ以上から1つを選ぶボタン。label は読み上げ用の名前 */
const seg = (name, options, value, label) => `<span class="seg" role="radiogroup" aria-label="${label}">${options.map(([v, text]) =>
    `<label><input type="radio" name="${name}" value="${v}" ${v === value ? "checked" : ""}><span>${text}</span></label>`).join("")}</span>`;
const segValue = (name) => $(`input[name=${name}]:checked`).value;

/** 入力の誤りを、それぞれの項目の下に表示する。誤りがなければ true を返す */
function checkFields(errors) {
    $$(".fielderror").forEach((e) => e.remove());
    $$("[aria-invalid]").forEach((e) => e.removeAttribute("aria-invalid"));
    errors.forEach(([selector, text], i) => {
        const target = $(selector);
        const message = document.createElement("span");
        message.className = "error fielderror";
        message.id = `error${i}`;
        message.textContent = text;
        (target.closest(".field") || target.parentElement).append(message);
        target.setAttribute("aria-invalid", "true");
        target.setAttribute("aria-describedby", message.id);
    });
    if (errors.length) {
        const first = $(errors[0][0]);
        (first.matches("input,select,textarea") ? first : first.querySelector("input")).focus();
    }
    return !errors.length;
}

/** 月の切り替え。前後のボタンと、年月の直接指定（K-06） */
function monthPicker(box, value, onChange) {
    box.innerHTML = `<div class="month"><button type="button" aria-label="前の月">‹</button>
        <input type="month" aria-label="表示する年月" min="2000-01" max="2099-12" value="${value}">
        <button type="button" aria-label="次の月">›</button></div>`;
    const input = box.querySelector("input");
    const [previous, next] = box.querySelectorAll("button");
    const limit = () => {
        previous.disabled = input.value <= input.min;
        next.disabled = input.value >= input.max;
    };
    const set = (month) => {
        input.value = month;
        onChange(month);
        limit();
    };
    previous.onclick = () => set(addMonth(input.value, -1));
    next.onclick = () => set(addMonth(input.value, 1));
    input.onchange = () => input.value && set(input.value);
    limit();
}

/** 確認のダイアログ。実行を選んだときだけ onOk を呼ぶ */
function ask(title, html, okText, onOk) {
    const dialog = document.createElement("dialog");
    dialog.setAttribute("aria-label", title);
    dialog.innerHTML = `<form method="dialog" class="stack"><h2>${title}</h2><div>${html}</div>
        <div class="inline"><button class="btn ng" value="ok">${okText}</button>
        <button class="btn sub" value="" autofocus>やめる</button></div></form>`;
    dialog.onclose = () => {
        dialog.remove();
        if (dialog.returnValue === "ok") {
            onOk();
        }
    };
    document.body.append(dialog);
    dialog.showModal();
}

/** 画面の上の帯に、表示する状態の切り替えを出す（モックだけの機能） */
const STATE = QUERY.get("state") || "";
function states(options) {
    $("#mockstate").innerHTML = `<label>表示する状態: <select>${options.map(([v, text]) =>
        `<option value="${v}" ${v === STATE ? "selected" : ""}>${text}</option>`).join("")}</select></label>`;
    $("#mockstate select").onchange = (event) => {
        location.search = event.target.value ? `?state=${event.target.value}` : "";
    };
}

document.body.insertAdjacentHTML("afterbegin", `
    <div class="backdrop" aria-hidden="true"><i class="orb a"></i><i class="orb b"></i>
        <svg class="wave" viewBox="0 0 2880 360" preserveAspectRatio="none"><path d="M0 200Q360 80 720 200T1440 200T2160 200T2880 200" stroke="#3b82f6" stroke-opacity=".45"/></svg>
        <svg class="wave b" viewBox="0 0 2880 360" preserveAspectRatio="none"><path d="M0 180Q240 300 480 180T960 180T1440 180T1920 180T2400 180T2880 180" stroke="#22c55e" stroke-opacity=".4"/></svg></div>
    <div class="mockbar"><span>モック（データは架空）</span><span id="mockstate"></span></div>
    <header class="top"><div><a class="brand" href="01_home.html">Zenigraph</a><nav>${[
        ["home", "01_home.html", "ホーム"],
        ["entries", "02_entries.html", "明細"],
        ["imports", "06_imports.html", "CSV取り込み"],
        ["sources", "07_sources.html", "取り込み元"],
    ].map(([page, href, text]) =>
        `<a href="${href}" ${page === document.body.dataset.page ? 'aria-current="page"' : ""}>${text}</a>`).join("")}</nav></div></header>`);
