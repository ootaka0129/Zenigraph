"use strict";

// 取り込み元の設定の画面。選んだCSVの中身の表示、締め日と支払日の例、除外条件の欄の追加と削除。
// CSVには家計の内容が含まれるため、このファイルの中だけで扱い、サーバーに送らず、ブラウザにも保存しない

const sourceForm = document.getElementById("source-form");
const csvFile = document.getElementById("csv-file");
const preview = document.getElementById("preview");
const previewTable = document.getElementById("preview-table");
const previewError = document.getElementById("preview-error");
const closingFields = document.getElementById("closing-fields");
const closingExample = document.getElementById("closing-example");
const noClosingHint = document.getElementById("no-closing-hint");
const keywords = document.getElementById("keywords");
const keywordTemplate = document.getElementById("keyword-template");
const addKeywordButton = document.getElementById("add-keyword");

// 取り込むときの上限と同じ1MB
const MAX_FILE_BYTES = 1024 * 1024;
// 表示する行数。これより多い行は、間を省略する
const SHOWN_HEAD_ROWS = 10;
const SHOWN_TAIL_ROWS = 5;

// 選んだファイルの中身。文字コードを変えたときに、変換し直すために持つ。選んでいなければ null
let csvBytes = null;
// 行と列に分けたCSV。読み取れていなければ空
let csvRows = [];

// --- 入力された値 ---

/** ラジオボタンで選ばれている値を返す。選ばれていなければ undefined を返す。 */
function selectedValue(name) {
    return sourceForm.querySelector(`input[name=${name}]:checked`)?.value;
}

/** 0以上の整数の入力を数で返す。空か、正しくない値なら null を返す。 */
function wholeNumber(name) {
    const text = sourceForm.elements[name].value;
    return /^\d+$/.test(text) ? Number(text) : null;
}

/** 文言の {0}、{1} などを、渡した値に順に置き換える。 */
function fillText(text, ...values) {
    return text.replace(/\{(\d)\}/g, (_, index) => values[index]);
}

// --- CSVの読み取り ---

/** 選ばれたファイルを読み込み、中身を表示する。選択が外れたら、表示も消す。 */
async function loadFile() {
    const file = csvFile.files[0];
    const isTooLarge = file && file.size > MAX_FILE_BYTES;
    // 先に消す。読み込みに失敗したときに、前のファイルの中身を見ながら設定してしまうのを防ぐ
    csvBytes = null;
    csvRows = [];
    showPreview(isTooLarge ? previewError.dataset.tooLarge : "");
    if (!file || isTooLarge) {
        return;
    }
    const bytes = await readBytes(file);
    // 読み込んでいる間に別のファイルが選ばれた場合は、古い中身も、読み込めなかった理由も使わない
    if (file !== csvFile.files[0]) {
        return;
    }
    if (bytes === null) {
        showPreview(previewError.dataset.unreadable);
        return;
    }
    csvBytes = bytes;
    readCsv();
}

/** ファイルの中身を読み込む。選んだ後に移動や削除をした場合など、読み込めなければ null を返す。 */
async function readBytes(file) {
    try {
        return await file.arrayBuffer();
    } catch {
        return null;
    }
}

/** 選ばれている文字コードでCSVを読み取り、中身か、読み取れない理由を表示する。 */
function readCsv() {
    if (!csvBytes) {
        return;
    }
    csvRows = [];
    // 変換の前に調べる。先に変換すると、UTF-16などのファイルで、どちらを選んでも「もう一方を選んでください」と案内することがある
    if (hasZeroByte(csvBytes)) {
        showPreview(previewError.dataset.unsupportedCharset);
        return;
    }
    const text = decode(csvBytes, selectedValue("charset"));
    if (text === null) {
        showPreview(previewError.dataset.undecodable);
        return;
    }
    const rows = parseCsv(text);
    if (rows === null) {
        showPreview(previewError.dataset.brokenQuote);
        return;
    }
    csvRows = withoutTrailingBlankRows(rows);
    showPreview(csvRows.length === 0 ? previewError.dataset.empty : "");
}

/** 値が0のバイトがあるかを調べる。UTF-8とShift_JISでは、番号が0の文字にしか使われず、UTF-16のCSVでは「,」や改行に必ず含まれる。 */
function hasZeroByte(bytes) {
    return new Uint8Array(bytes).includes(0);
}

/** バイト列を文字に変換する。先頭のBOM（文字コードを示す目印）は除かれる。変換できない文字があれば null を返す。 */
function decode(bytes, charset) {
    try {
        return new TextDecoder(charset, {fatal: true}).decode(bytes);
    } catch {
        return null;
    }
}

// 空白の範囲は、サーバーの処理とそろえる。
// 列が空かどうかは、InputText.java と同じく、ノーブレークスペースも空白とみなす
const BLANK = /^[\t-\r\x1c-\x1f\p{Z}]*$/u;
// 引用符で始まる値と、その後ろの空白。空白は、サーバーで使うCSVのライブラリと同じく、ノーブレークスペースを含めない
const QUOTED_VALUE = /"([^"]*(?:""[^"]*)*)"(?:(?![\u00a0\u2007\u202f])[\t\v\f\x1c-\x1f\p{Z}])*(?=,|\n|$)/uy;
const PLAIN_VALUE = /[^,\n]*/uy;

/**
 * CSVを行と列に分ける。引用符の中の「,」と改行は、区切りとみなさない。
 * 引用符の対応が正しくなければ null を返す。サーバーと違う列で表示しないよう、推測で読み取らない。
 */
function parseCsv(text) {
    const csv = text.replace(/\r\n?/g, "\n");
    const rows = [];
    let row = [];
    let position = 0;
    while (position <= csv.length) {
        const cell = readValue(csv, position);
        if (cell === null) {
            return null;
        }
        row.push(cell.value);
        const isRowEnd = csv[cell.end] !== ",";
        if (isRowEnd) {
            rows.push(row);
            row = [];
        }
        position = cell.end + 1;
    }
    return rows;
}

/** position から始まる値を1つ読み取り、値と、その終わりの位置を返す。引用符の対応が正しくなければ null を返す。 */
function readValue(csv, position) {
    // 引用符は、値の先頭にあるときだけ特別に扱う
    const isQuoted = csv[position] === '"';
    const pattern = isQuoted ? QUOTED_VALUE : PLAIN_VALUE;
    pattern.lastIndex = position;
    const match = pattern.exec(csv);
    if (!match) {
        return null;
    }
    const value = isQuoted ? match[1].replaceAll('""', '"') : match[0];
    return {value, end: pattern.lastIndex};
}

/** すべての列が空の行かを調べる。「,,,」だけの行も、空行とみなす。 */
function isBlankRow(row) {
    return row.every((value) => BLANK.test(value));
}

/** 末尾の空行を除く。末尾の行数を数えるときに、見えない空行を数えないようにするため。 */
function withoutTrailingBlankRows(rows) {
    const last = rows.findLastIndex((row) => !isBlankRow(row));
    return rows.slice(0, last + 1);
}

// --- CSVの表示 ---

/**
 * 行の扱いを、上から順に当てはめて決める。index は0から数えた行の位置。
 * サーバーの読み取りと同じ決まりのため、変えるときは両方を合わせて変える。
 */
function rowKind(index) {
    const rowNumber = index + 1;
    const headRows = wholeNumber("skipHeadRows") ?? 0;
    const lastRow = csvRows.length - (wholeNumber("skipTailRows") ?? 0);
    if (rowNumber <= headRows || rowNumber > lastRow) {
        return "skipped";
    }
    if (selectedValue("hasHeaderRow") === "true" && rowNumber === headRows + 1) {
        return "header";
    }
    if (selectedValue("hasTotalRow") === "true" && rowNumber === lastRow) {
        return "total";
    }
    return isBlankRow(csvRows[index]) ? "skipped" : "detail";
}

/** 列の番号（1から）に選ばれている項目の名前を返す。同じ列を2つ以上選んでいれば、並べて返す。 */
function columnNames(columnNumber) {
    return ["date", "shop", "amount"]
        .filter((item) => wholeNumber(`${item}Column`) === columnNumber)
        .map((item) => previewTable.dataset[item]);
}

/** 今の設定でCSVの中身を表示する。errorText があれば、表の代わりにその理由を表示する。 */
function showPreview(errorText = "") {
    previewError.textContent = errorText;
    previewError.hidden = !errorText;
    preview.hidden = csvRows.length === 0;
    previewTable.replaceChildren(...(preview.hidden ? [] : createPreviewRows()));
}

/** 見出し、先頭の行、省略の案内、末尾の行を、表に並べる順に作る。行が少なければ、省略せずにすべて作る。 */
function createPreviewRows() {
    const columnCount = csvRows.reduce((count, row) => Math.max(count, row.length), 0);
    const names = Array.from({length: columnCount}, (_, index) => columnNames(index + 1));
    const createRows = (start, end) =>
        csvRows.slice(start, end).map((row, offset) => createDataRow(row, start + offset, names));

    const header = createHeaderRow(names);
    const omittedCount = csvRows.length - SHOWN_HEAD_ROWS - SHOWN_TAIL_ROWS;
    if (omittedCount <= 0) {
        return [header, ...createRows(0, csvRows.length)];
    }
    return [
        header,
        ...createRows(0, SHOWN_HEAD_ROWS),
        createOmittedRow(omittedCount, columnCount),
        ...createRows(csvRows.length - SHOWN_TAIL_ROWS, csvRows.length),
    ];
}

/** 列の番号と、その列に選ばれている項目の名前を並べた行を作る。 */
function createHeaderRow(names) {
    const columns = names.map((selected, index) => {
        const cell = createCell("th", fillText(previewTable.dataset.column, index + 1), selected);
        if (selected.length > 0) {
            cell.append(document.createElement("br"), selected.join("・"));
        }
        return cell;
    });
    return createRow(
        createCell("th", previewTable.dataset.row), createCell("th", previewTable.dataset.kind), ...columns);
}

/** CSVの1行に、行の番号と扱いを付けた行を作る。列が足りない行は、空の列で埋める。 */
function createDataRow(row, index, names) {
    const kind = rowKind(index);
    const values = names.map((selected, column) => createCell("td", row[column] ?? "", selected));
    const tableRow = createRow(
        createCell("th", index + 1), createCell("td", previewTable.dataset[kind]), ...values);
    // 明細と合計のほかは、取り込む値ではないため、目立たなくする
    tableRow.classList.toggle("skipped", kind === "skipped" || kind === "header");
    return tableRow;
}

/** 省略した行数を知らせる行を作る。 */
function createOmittedRow(omittedCount, columnCount) {
    const cell = createCell("td", fillText(previewTable.dataset.omitted, omittedCount));
    // 行の番号と扱いの2列を足す
    cell.colSpan = columnCount + 2;
    return createRow(cell);
}

/** セルを並べた行を作る。 */
function createRow(...cells) {
    const row = document.createElement("tr");
    row.append(...cells);
    return row;
}

/** セルを作る。CSVの値は、HTMLではなく文字として入れる。selected に項目の名前があれば、選ばれた列の色を付ける。 */
function createCell(tagName, text, selected = []) {
    const cell = document.createElement(tagName);
    cell.textContent = text;
    cell.classList.toggle("selected", selected.length > 0);
    return cell;
}

// --- 締め日と支払日 ---

/**
 * 利用日から支払日を計算する。年、月（1〜12）、日の配列で受け取り、同じ形で返す。
 * 保存する前に例を見せるため、サーバーの PaymentSchedule.java と同じ計算をする。変えるときは、両方を合わせて変える。
 */
function paymentDateOf([year, month, day], closingDay, monthOffset, paymentDay) {
    const isAfterClosing = day > Math.min(closingDay, lastDayOf(year, month));
    // 年またぎを計算しやすいよう、0年1月から数えた月数にする
    const paymentMonths = year * 12 + (month - 1) + (isAfterClosing ? 1 : 0) + monthOffset;
    const paymentYear = Math.floor(paymentMonths / 12);
    const paymentMonth = (paymentMonths % 12) + 1;
    return [paymentYear, paymentMonth, Math.min(paymentDay, lastDayOf(paymentYear, paymentMonth))];
}

/** 月の最後の日を返す。month は1から12。 */
function lastDayOf(year, month) {
    // 「翌月の0日」は、その月の最後の日を表す。JavaScriptの月は0から数えるため、month がそのまま翌月になる
    return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

/** 締め日の有無に合わせて項目を切り替え、3つとも選ばれていれば、支払日の例を表示する。 */
function showClosing() {
    const hasNoClosingDay = selectedValue("hasClosingDay") === "false";
    closingFields.hidden = hasNoClosingDay;
    noClosingHint.hidden = !hasNoClosingDay;

    const schedule = ["closingDay", "paymentMonthOffset", "paymentDay"].map(wholeNumber);
    closingExample.hidden = schedule.includes(null);
    if (!closingExample.hidden) {
        closingExample.textContent = exampleText(schedule);
    }
}

/** 月の初めのほうと終わりのほうの、2つの利用日で、支払日の例の文を作る。 */
function exampleText(schedule) {
    const usedDates = [[2030, 4, 4], [2030, 4, 25]];
    const dates = usedDates
        .flatMap((usedOn) => [usedOn, paymentDateOf(usedOn, ...schedule)])
        .map((date) => fillText(closingExample.dataset.date, ...date));
    return fillText(closingExample.dataset.text, ...dates);
}

// --- 除外条件 ---

/** 空の入力欄を1つ増やし、続けて入力できるように移動する。 */
function addKeyword() {
    keywords.append(keywordTemplate.content.cloneNode(true));
    keywords.lastElementChild.querySelector("input").focus();
}

addKeywordButton.addEventListener("click", addKeyword);
keywords.addEventListener("click", (event) => {
    const removeButton = event.target.closest("button");
    if (removeButton) {
        removeButton.parentElement.remove();
        // 押したボタンがなくなり、キーボードでの操作の位置が画面の先頭に戻るのを防ぐ
        addKeywordButton.focus();
    }
});

// --- 画面を開いたときと、設定を変えたとき ---

/** 今の入力に合わせて、画面のすべての表示を作り直す。 */
function showAll() {
    showClosing();
    loadFile();
}

sourceForm.addEventListener("input", (event) => {
    if (event.target === csvFile) {
        loadFile();
    } else if (event.target.name === "charset") {
        readCsv();
    } else if (closingFields.contains(event.target) || event.target.name === "hasClosingDay") {
        showClosing();
    } else if (csvRows.length > 0) {
        showPreview();
    }
});
// 選択中と同じファイルを選び直すと、ブラウザは input を送らず、cancel だけを送る。
// 同じ名前で保存し直したときに、前の中身や理由が残らないよう、読み込み直す
csvFile.addEventListener("cancel", loadFile);
// 「戻る」で開いたときは、ブラウザが後から入力とファイルを復元することがある
window.addEventListener("pageshow", showAll);
showClosing();
