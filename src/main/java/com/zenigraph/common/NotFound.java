package com.zenigraph.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 操作の対象がないときに、404にする処理。Serviceで使う。どの機能でも、対象がないときの扱いを同じにするため、ここにまとめる。 */
public final class NotFound {

    private NotFound() {}

    /** 404にする例外を作る。 */
    public static ResponseStatusException exception() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    /**
     * 更新した件数が0件なら404にする。対象を取得した後に、別のタブで削除された場合などに起こる。
     *
     * @throws ResponseStatusException {@code updatedCount} が0のとき（404）
     */
    public static void throwIfNoneUpdated(int updatedCount) {
        if (updatedCount == 0) {
            throw exception();
        }
    }
}
