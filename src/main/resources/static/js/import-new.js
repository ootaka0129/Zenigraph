"use strict";

// CSVを選ぶ画面。選んだ取り込み元の締め日の表示と、送る前のファイルの大きさの確認

const uploadForm = document.getElementById("upload-form");
const sourceSelect = document.getElementById("sourceId");
const closing = document.getElementById("closing");
const fileInput = document.getElementById("file");
const tooLargeError = document.getElementById("too-large-error");

/** 選ばれている取り込み元の、締め日と支払日を表示する。 */
function showClosing() {
    closing.textContent = sourceSelect.selectedOptions[0]?.dataset.closing ?? "";
}

/** 選ばれているファイルが、大きすぎて送れないかを調べる。 */
function isFileTooLarge() {
    return fileInput.files[0]?.size > MAX_CSV_BYTES;
}

/** ファイルの大きさを確認し、大きすぎれば理由を表示する。前に選んだファイルの理由は消す。 */
function showFileError() {
    const isTooLarge = isFileTooLarge();
    document.getElementById("file-error")?.remove();
    tooLargeError.hidden = !isTooLarge;
    fileInput.setAttribute("aria-describedby", isTooLarge ? "too-large-error" : "file-hint");
    if (isTooLarge) {
        fileInput.setAttribute("aria-invalid", "true");
    } else {
        fileInput.removeAttribute("aria-invalid");
    }
}

sourceSelect.addEventListener("change", showClosing);
fileInput.addEventListener("change", showFileError);
// 大きすぎるファイルは、サーバーが受け取りを打ち切り、理由を表示できないことがあるため、送る前に止める
uploadForm.addEventListener("submit", (event) => {
    if (isFileTooLarge()) {
        event.preventDefault();
        showFileError();
        fileInput.focus();
    }
});
// 「戻る」で開いたときは、ブラウザが後から選択を復元することがある
window.addEventListener("pageshow", showClosing);
