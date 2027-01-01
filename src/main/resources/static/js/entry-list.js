"use strict";

const filter = document.getElementById("filter");

filter.addEventListener("change", () => {
    // 年月を入力している途中の値や、範囲の外の値では開き直さない
    if (filter.checkValidity()) {
        filter.submit();
    }
});
