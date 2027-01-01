package com.zenigraph.support;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** 文字列のまま要求を送る。標準のクライアントでは、Host の変更と、壊れたURLの送信ができないため。 */
public final class RawHttp {

    private RawHttp() {}

    /** {@code requestLine} は「GET /entries」の形。{@code headers} には Host も含める。応答のヘッダーと本文をまとめて返す。 */
    public static String send(int port, String requestLine, String body, String... headers)
            throws IOException {
        StringBuilder request = new StringBuilder(requestLine).append(" HTTP/1.1\r\n");
        for (String header : headers) {
            request.append(header).append("\r\n");
        }
        if (body != null) {
            request.append("Content-Type: application/x-www-form-urlencoded\r\n")
                    .append("Content-Length: ")
                    .append(body.length())
                    .append("\r\n");
        }
        request.append("Connection: close\r\n\r\n").append(body == null ? "" : body);
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(20_000);
            socket.getOutputStream().write(request.toString().getBytes(StandardCharsets.UTF_8));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** 自分のPCの名前で、GETの要求を送る。{@code url} は「/entries?month=2030-04」のような、ホスト名の後の部分。 */
    public static String get(int port, String url) throws IOException {
        return send(port, "GET " + url, null, "Host: localhost:" + port);
    }

    /** 自分のPCの名前で、フォームの内容（「項目=値」を「&」でつないだもの）を送る。 */
    public static String post(int port, String url, String body) throws IOException {
        return send(port, "POST " + url, body, "Host: localhost:" + port);
    }
}
