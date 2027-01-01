package com.zenigraph.support;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** 文字列のまま要求を送る。標準のクライアントでは、Host の変更と、壊れたURLの送信ができないため。 */
public final class RawHttp {

    private RawHttp() {}

    /** {@code requestLine} は「GET /entries」の形。{@code headers} には Host も含める。 */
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

    public static String get(int port, String url) throws IOException {
        return send(port, "GET " + url, null, "Host: localhost:" + port);
    }
}
