"use strict";

// ホームの集計。3つの表の中身を取得して表示し、基準とカテゴリの選択に合わせて取り直す。
// 選ばれている基準とカテゴリは、URLだけに持ち、表示は必ずURLから作る。月を移っても、「戻る」で戻っても、同じ表示にするため

const monthForm = document.getElementById("month-form");
const monthInput = monthForm.querySelector("input[name=month]");
// 表示している月。URLに年月がなくても、サーバーが今月を入れている
const shownMonth = monthInput.defaultValue;

const texts = document.getElementById("summary").dataset;
const bars = document.getElementById("bars");
const trendTitle = document.getElementById("trend-title");
const trendFilter = document.getElementById("trend-filter");
const trendFilterText = document.getElementById("trend-filter-text");
const trendCanvas = document.getElementById("trend-chart");

// URLにないときの基準。HomeController の初期値と同じ値にする
const DEFAULT_BASES = {balance: "PAID", category: "USED", trend: "PAID", trendBefore: "PAID"};

// 合計が1円以上のカテゴリの、棒の長さの最小（%）。短すぎて見えなくなるのを防ぐ
const MIN_BAR_PERCENT = 1;

// 縦軸の目盛りの数と、縦軸の最大を決めるときの、最大の値の下限（円）
const TICK_COUNT = 5;
const MIN_CHART_VALUE = 1000;
// グラフの幅がこれより狭ければ、横軸の「月」の文字を省く（px）
const NARROW_CHART_WIDTH = 420;

// --- URL ---

/** URLの項目の値を、サーバーと同じように、前後の空白を除いて返す。なければ空文字を返す。 */
function urlValue(name) {
    return (new URLSearchParams(location.search).get(name) ?? "").trim();
}

/** URLにある、選ばれている基準を返す。 */
function basisOf(name) {
    return urlValue(name) || DEFAULT_BASES[name];
}

/** 推移を絞り込んでいるカテゴリの番号を、文字で返す。絞り込んでいなければ null を返す。 */
function filteredCategoryId() {
    const value = urlValue("trendCategoryId");
    // 「01」のような値もサーバーは受け付けるため、ボタンの番号と比べられる「1」の形にそろえる
    return value === "" ? null : String(Number(value));
}

/** 今のURLの一部の項目だけを変えたURLを作る。値が null の項目は消す。 */
function homeUrl(changes) {
    const params = new URLSearchParams(location.search);
    for (const [name, value] of Object.entries(changes)) {
        if (value === null) {
            params.delete(name);
        } else {
            params.set(name, value);
        }
    }
    return `${location.pathname}?${params}`;
}

/** URLを書き換える。「戻る」で前の画面に戻れるよう、履歴は増やさない。 */
function changeUrl(changes) {
    history.replaceState(null, "", homeUrl(changes));
    updateMonthLinks();
}

/** 前後の月へのリンクに、今の基準と絞り込みを付ける。 */
function updateMonthLinks() {
    monthForm.querySelectorAll("a").forEach((link) => {
        link.href = homeUrl({month: new URL(link.href).searchParams.get("month")});
    });
}

/** 選ばれた月のホームを開く。年月が空か、範囲の外なら何もしない。 */
function openMonth() {
    if (monthForm.checkValidity()) {
        location.assign(homeUrl({month: monthInput.value}));
    }
}

// --- 表の取得 ---

/**
 * 1つの表の取得と表示をまとめる。返した load を呼ぶと、取得し直す。
 *
 * name は枠の id、createUrl は今の選択から取得先のURLを作る処理、show は取得した内容を表示する処理。
 */
function createPanel(name, createUrl, show) {
    const section = document.getElementById(name);
    const content = section.querySelector("[data-content]");
    const failure = section.querySelector("[data-load-failure]");
    let lastRequest = null;

    /** 内容を取得して表示する。続けて呼ばれたら前の要求を中止し、遅れて届いた古い内容で上書きしないようにする。 */
    async function load() {
        lastRequest?.abort();
        const request = new AbortController();
        lastRequest = request;
        content.setAttribute("aria-busy", "true");

        const result = await fetchJson(createUrl(), request.signal).catch(() => null);
        if (request.signal.aborted) {
            return;
        }
        content.removeAttribute("aria-busy");
        showFailure(result === null);
        if (result !== null) {
            show(result);
        }
    }

    /** 表の中身と、読み込めなかった案内の、どちらか一方を表示する。 */
    function showFailure(isFailed) {
        // 隠すほうにフォーカスがあれば、位置が分からなくならないよう、見出しに移す
        const hiding = isFailed ? content : failure;
        if (hiding.contains(document.activeElement)) {
            section.querySelector("h2").focus();
        }
        content.hidden = isFailed;
        failure.hidden = !isFailed;
    }

    failure.querySelector("button").addEventListener("click", load);
    section.addEventListener("change", (event) => {
        changeUrl({[name]: event.target.value});
        showSelection();
        load();
    });
    return {load};
}

/** 集計のURLを、表示している月と、指定した表の基準から作る。 */
function summaryUrl(path, basisName) {
    return `/api/summary/${path}?month=${shownMonth}&basis=${basisOf(basisName)}`;
}

/** 推移のURLを作る。絞り込んでいれば、カテゴリも付ける。 */
function trendUrl() {
    const url = summaryUrl("trend", "trend");
    const categoryId = filteredCategoryId();
    return categoryId === null ? url : `${url}&categoryId=${encodeURIComponent(categoryId)}`;
}

/** 金額を「1,350円」の形にする。 */
function yen(amount) {
    return fillText(texts.yen, formatNumber(amount));
}

// --- 月の収支 ---

/** 月の収支を表示する。差額は、色だけで区別しないよう、プラスにも符号を付ける。 */
function showBalance({income, expense, difference}) {
    document.getElementById("income").textContent = yen(income);
    document.getElementById("expense").textContent = yen(expense);
    document.getElementById("difference").textContent = (difference > 0 ? "+" : "") + yen(difference);
}

// --- カテゴリ別の支出 ---

/** カテゴリ別の支出を、大きい順のまま、棒の付いたボタンで表示する。 */
function showCategories({categories}) {
    // ボタンを作り直すとフォーカスが失われるため、フォーカスのあるカテゴリを控えておく
    const focusedBar = bars.contains(document.activeElement) ? document.activeElement : null;
    // 大きい順に並んでいるため、先頭が最も大きい
    const largestTotal = categories[0]?.total;
    bars.replaceChildren(...categories.map((category) => createBar(category, largestTotal)));
    if (focusedBar !== null) {
        focusBar(focusedBar.dataset.categoryId, document.querySelector("#category h2"));
    }
    const isEmpty = categories.length === 0;
    document.getElementById("category-empty").hidden = !isEmpty;
    document.getElementById("category-hint").hidden = isEmpty;
    showSelection();
    // 推移を取得できていなくても、どのカテゴリで絞り込んでいるかが分かるようにする
    const filteredBar = findBar(filteredCategoryId());
    if (filteredBar && trendFilterText.textContent === "") {
        showTrendTitle(filteredBar.dataset);
    }
}

/** 1つのカテゴリの、名前、棒、金額を並べたボタンを作る。 */
function createBar({categoryId, name, total}, largestTotal) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "bar";
    button.dataset.categoryId = categoryId;
    button.dataset.name = name;

    const nameText = document.createElement("span");
    nameText.textContent = name;
    const barArea = document.createElement("span");
    if (total > 0) {
        const bar = document.createElement("i");
        bar.style.width = `${Math.max((total / largestTotal) * 100, MIN_BAR_PERCENT)}%`;
        barArea.append(bar);
    }
    const totalText = document.createElement("span");
    totalText.className = "num";
    totalText.textContent = yen(total);

    button.append(nameText, barArea, totalText);
    return button;
}

/** カテゴリのボタンを探す。その月に支出がなければ undefined を返す。 */
function findBar(categoryId) {
    return [...bars.children].find((bar) => bar.dataset.categoryId === categoryId);
}

/** カテゴリのボタンにフォーカスを移す。その月になければ先頭のボタンに、ボタンが1つも見えていなければ fallback に移す。 */
function focusBar(categoryId, fallback) {
    // 読み込めなかったときは、前のボタンが隠れたまま残っている
    const isShown = !bars.closest("[data-content]").hidden;
    const bar = findBar(categoryId) ?? bars.firstElementChild;
    (isShown && bar ? bar : fallback).focus();
}

// --- 推移の絞り込み ---

/** 推移を1つのカテゴリに絞り込む。基準はカテゴリ別の支出に合わせ、解除したときに戻せるよう、絞り込む前の基準を残す。 */
function filterTrend({categoryId, name}) {
    const changes = {trend: basisOf("category"), trendCategoryId: categoryId};
    if (filteredCategoryId() === null) {
        changes.trendBefore = basisOf("trend");
    }
    changeUrl(changes);
    showSelection();
    // 取得に失敗したときに、前のカテゴリの見出しが残らないよう、先に変える
    showTrendTitle({name});
    trendPanel.load();
}

/** 絞り込みを解除し、推移の基準も絞り込む前に戻す。「絞り込みを解除」は消えるため、フォーカスを、押していたカテゴリに移す。 */
function clearTrendFilter() {
    const categoryId = filteredCategoryId();
    changeUrl({trend: basisOf("trendBefore"), trendBefore: null, trendCategoryId: null});
    focusBar(categoryId, trendTitle);
    showSelection();
    showTrendTitle(undefined);
    trendPanel.load();
}

/** URLの選択に合わせて、推移の基準、押されているカテゴリ、絞り込みの操作、明細へのリンクを表示し直す。 */
function showSelection() {
    const categoryId = filteredCategoryId();
    document.querySelector(`#trend input[value=${basisOf("trend")}]`).checked = true;
    for (const bar of bars.children) {
        bar.setAttribute("aria-pressed", String(bar.dataset.categoryId === categoryId));
    }
    trendFilter.hidden = categoryId === null;
    if (categoryId !== null) {
        const params = new URLSearchParams({month: shownMonth, basis: basisOf("trend"), categoryId});
        document.getElementById("trend-entries").href = `/entries?${params}`;
    }
}

// --- 月ごとの推移 ---

/** 推移を、見出し、グラフ、表に表示する。絞り込んでいれば category があり、収入は表示しない。 */
function showTrend({category, months}) {
    showTrendTitle(category);
    document.getElementById("trend-legend").hidden = category !== undefined;
    document.getElementById("trend-income-head").hidden = category !== undefined;
    document.getElementById("trend-rows").replaceChildren(...months.map(createTrendRow));
    updateChart(category, months);
}

/** 見出しと、絞り込んでいるカテゴリの説明を表示する。絞り込んでいなければ、category は undefined。 */
function showTrendTitle(category) {
    const isFiltered = category !== undefined;
    trendTitle.textContent = isFiltered
        ? fillText(trendTitle.dataset.filteredText, category.name)
        : trendTitle.dataset.text;
    const filterText = isFiltered ? fillText(trendFilterText.dataset.text, category.name) : "";
    // 基準だけを変えたときに、同じ文がもう一度読み上げられるのを防ぐ
    if (trendFilterText.textContent !== filterText) {
        trendFilterText.textContent = filterText;
    }
}

/** 表の1か月分の行を作る。絞り込んでいるときは income がないため、収入の列を作らない。 */
function createTrendRow({month, income, expense}) {
    const row = document.createElement("tr");
    row.insertCell().textContent = monthText(month);
    for (const amount of [income, expense]) {
        if (amount !== undefined) {
            const cell = row.insertCell();
            cell.className = "num";
            cell.textContent = yen(amount);
        }
    }
    return row;
}

/** 「2030-04」を「2030年4月」の形にする。 */
function monthText(month) {
    return fillText(texts.month, ...month.split("-").map(Number));
}

/** 目盛りの間隔を返す。最大の値が5目盛りに収まる、1、2、5、10に10の累乗を掛けた数のうち、最も小さいものにする。 */
function tickStep(largestValue) {
    const smallestStep = Math.max(largestValue, MIN_CHART_VALUE) / TICK_COUNT;
    const unit = 10 ** Math.floor(Math.log10(smallestStep));
    return [1, 2, 5, 10].map((multiple) => multiple * unit).find((step) => step >= smallestStep);
}

/** 縦軸の金額を、場所を取らないよう、1万円以上は「5万」の形にする。 */
function tickText(amount) {
    return amount >= 10000
        ? fillText(trendCanvas.dataset.tenThousands, formatNumber(amount / 10000))
        : formatNumber(amount);
}

/** 横軸の「2030-04」を「4月」の形にする。狭いときは、文字が重ならないよう「4」とする。 */
function axisMonthText(month, chartWidth) {
    const monthOfYear = Number(month.split("-")[1]);
    return chartWidth > NARROW_CHART_WIDTH ? fillText(trendCanvas.dataset.monthOfYear, monthOfYear) : monthOfYear;
}

/** CSSの変数から色を取得する。ほかの部分と色をそろえるため。 */
function cssColor(name) {
    return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

/** 中身のないグラフを作る。データと縦軸は updateChart が入れる。 */
function createChart() {
    Chart.defaults.font.family = getComputedStyle(document.body).fontFamily;
    Chart.defaults.color = cssColor("--sub");
    return new Chart(trendCanvas, {
        type: "bar",
        data: {labels: [], datasets: []},
        options: {
            animation: false,
            maintainAspectRatio: false,
            // 棒がない月でも金額を見られるよう、棒の上でなくても、月ごとにまとめて吹き出しを出す。
            // includeInvisible がないと、0円より小さい月では、隣の月の金額が出る
            interaction: {mode: "index", intersect: false, includeInvisible: true},
            scales: {
                x: {
                    grid: {display: false},
                    border: {color: cssColor("--line")},
                    ticks: {
                        autoSkip: false,
                        maxRotation: 0,
                        callback(index) {
                            return axisMonthText(this.getLabelForValue(index), this.chart.width);
                        },
                    },
                },
                y: {
                    // 0以下の月は、棒だけが消え、吹き出しには金額が出る
                    min: 0,
                    grid: {color: cssColor("--line")},
                    border: {display: false},
                    ticks: {callback: tickText},
                },
            },
            plugins: {
                legend: {display: false},
                tooltip: {
                    backgroundColor: cssColor("--panel"),
                    borderColor: cssColor("--line"),
                    borderWidth: 1,
                    titleColor: cssColor("--ink"),
                    bodyColor: cssColor("--ink"),
                    callbacks: {
                        title: ([item]) => monthText(item.label),
                        label: (item) => `${item.dataset.label} ${yen(item.raw)}`,
                    },
                },
            },
        },
    });
}

/** グラフの1種類の棒を作る。 */
function createDataset(label, color, data) {
    return {label, data, backgroundColor: cssColor(color), borderRadius: 4, maxBarThickness: 20};
}

/** グラフのデータと縦軸を入れ替える。絞り込んでいれば、支出の棒だけにする。 */
function updateChart(category, months) {
    const expenses = months.map(({expense}) => expense);
    const datasets = [createDataset(trendCanvas.dataset.expense, "--out", expenses)];
    if (category === undefined) {
        const incomes = months.map(({income}) => income);
        datasets.unshift(createDataset(trendCanvas.dataset.income, "--in", incomes));
    }
    chart.data.labels = months.map(({month}) => month);
    chart.data.datasets = datasets;

    const step = tickStep(Math.max(...datasets.flatMap(({data}) => data)));
    chart.options.scales.y.ticks.stepSize = step;
    chart.options.scales.y.max = step * TICK_COUNT;
    chart.update();

    const label = category === undefined
        ? trendCanvas.dataset.text
        : fillText(trendCanvas.dataset.filteredText, category.name);
    trendCanvas.setAttribute("aria-label", label);
}

// --- 操作したとき ---

watchMonthInput(monthInput, openMonth);
// Enterで送られると、選んだ基準と絞り込みが失われるため、代わりにURLを作って開く
monthForm.addEventListener("submit", (event) => {
    event.preventDefault();
    openMonth();
});
bars.addEventListener("click", (event) => {
    const bar = event.target.closest(".bar");
    if (!bar) {
        return;
    }
    if (bar.dataset.categoryId === filteredCategoryId()) {
        clearTrendFilter();
    } else {
        filterTrend(bar.dataset);
    }
});
document.getElementById("trend-clear").addEventListener("click", clearTrendFilter);

// --- 画面を開いたとき ---

const chart = createChart();
const balancePanel = createPanel("balance", () => summaryUrl("balance", "balance"), showBalance);
const categoryPanel = createPanel("category", () => summaryUrl("categories", "category"), showCategories);
const trendPanel = createPanel("trend", trendUrl, showTrend);

updateMonthLinks();
showSelection();
balancePanel.load();
categoryPanel.load();
trendPanel.load();
