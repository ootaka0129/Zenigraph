package com.zenigraph.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 文字列のまま要求を送る。標準のクライアントでは、Host の変更と、壊れたURLの送信ができないため。 */
public final class RawHttp {

    private RawHttp() {}

    /** {@code requestLine} は「GET /entries」の形。{@code headers} には Host も含める。応答のヘッダーと本文をまとめて返す。 */
    public static String send(int port, String requestLine, String body, String... headers)
            throws IOException {
        byte[] bytes = body == null ? null : body.getBytes(StandardCharsets.UTF_8);
        return send(port, requestLine, "application/x-www-form-urlencoded", bytes, headers);
    }

    private static String send(
            int port, String requestLine, String contentType, byte[] body, String... headers)
            throws IOException {
        StringBuilder request = new StringBuilder(requestLine).append(" HTTP/1.1\r\n");
        for (String header : headers) {
            request.append(header).append("\r\n");
        }
        if (body != null) {
            request.append("Content-Type: ")
                    .append(contentType)
                    .append("\r\nContent-Length: ")
                    .append(body.length)
                    .append("\r\n");
        }
        request.append("Connection: close\r\n\r\n");
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(20_000);
            OutputStream output = socket.getOutputStream();
            output.write(request.toString().getBytes(StandardCharsets.UTF_8));
            if (body != null) {
                output.write(body);
            }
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

    /** 自分のPCの名前で、{@code Content-Type} と本文を、文字列のまま送る。壊れた形式を送るために使う。 */
    public static String post(int port, String url, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return send(port, "POST " + url, contentType, bytes, "Host: localhost:" + port);
    }

    /**
     * 自分のPCの名前で、ファイルを1つ選んだフォーム（{@code multipart/form-data}）を送る。
     *
     * @param field ファイルのほかに送る項目。「項目=値」の形
     * @param fileField ファイルの項目の名前
     */
    public static String postFile(
            int port, String url, String field, String fileField, byte[] file, String... headers)
            throws IOException {
        String boundary = "test-boundary";
        String[] nameAndValue = field.split("=", 2);
        String beforeFile =
                """
                --%1$s
                Content-Disposition: form-data; name="%2$s"

                %3$s
                --%1$s
                Content-Disposition: form-data; name="%4$s"; filename="sample.csv"
                Content-Type: text/csv

                """
                        .formatted(boundary, nameAndValue[0], nameAndValue[1], fileField)
                        .replace("\n", "\r\n");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(beforeFile.getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        List<String> allHeaders = new ArrayList<>(List.of(headers));
        allHeaders.add("Host: localhost:" + port);
        return send(
                port,
                "POST " + url,
                "multipart/form-data; boundary=" + boundary,
                body.toByteArray(),
                allHeaders.toArray(String[]::new));
    }

    /**
     * 応答から、ヘッダーの値を取り出す。
     *
     * @return ヘッダーがなければ null
     */
    public static String header(String response, String name) {
        return response.lines()
                .takeWhile(line -> !line.isEmpty())
                .filter(line -> line.startsWith(name + ": "))
                .map(line -> line.substring(name.length() + 2))
                .findFirst()
                .orElse(null);
    }
}
