package com.zenigraph.common;

import static com.zenigraph.support.RawHttp.header;
import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.support.RawHttp;
import com.zenigraph.support.TestData;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** 実際のサーバーで確かめる。MockMvcでは /error への転送が行われないため。 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestData.class, FailingController.class})
@ExtendWith(OutputCaptureExtension.class)
class ErrorPageServerTest {

    @LocalServerPort private int port;

    @Autowired private TestData data;

    @BeforeEach
    void cleanDatabase() {
        data.clean();
    }

    // T-C01
    @ParameterizedTest
    @ValueSource(strings = {"localhost", "127.0.0.1", "localhost:8080", "127.0.0.1:9999"})
    void 自分のPCの名前を受け付ける(String host) throws IOException {
        assertThat(RawHttp.send(port, "GET /entries", null, "Host: " + host))
                .startsWith("HTTP/1.1 200");
    }

    // T-C02
    @ParameterizedTest
    @ValueSource(strings = {"example.com", "localhost.example.com", "192.0.2.1:8080"})
    void 別の名前を拒否する(String host) throws IOException {
        String html = RawHttp.send(port, "GET /entries", null, "Host: " + host);
        assertThat(html).startsWith("HTTP/1.1 403").contains("この操作は受け付けられません</h1>");

        String json = RawHttp.send(port, "GET /api/shops?type=EXPENSE", null, "Host: " + host);
        assertThat(json)
                .startsWith("HTTP/1.1 403")
                .contains("application/problem+json")
                .contains(problem("Forbidden", 403, "この操作は受け付けられません。"));
    }

    // T-C06
    @ParameterizedTest
    @CsvSource({
        "/entries, 200",
        "/api/shops?type=EXPENSE, 200",
        "/nai, 404",
        "/api/nai, 404",
        "/test/exception, 500",
        "/css/style.css, 200",
    })
    void すべての応答に3つのヘッダーが付く(String url, int status) throws IOException {
        assertHeaders(RawHttp.get(port, url), status);
    }

    // T-C06、T-C07
    @Test
    void 移動の応答にもヘッダーが付き_セッションのCookieは専用の名前になる() throws IOException {
        String body =
                "entryType=EXPENSE&usedOn=2030-04-13&amount=1350&paymentMethod=CASH&categoryId="
                        + data.food();
        String response = RawHttp.post(port, "/entries", body);

        assertHeaders(response, 302);
        assertThat(header(response, "Location"))
                .isEqualTo("http://localhost:" + port + "/entries?month=2030-04");
        assertThat(header(response, "Set-Cookie"))
                .startsWith("ZENIGRAPH_SESSION=")
                .contains("HttpOnly", "SameSite=Strict");
    }

    // T-C14
    @ParameterizedTest
    @CsvSource({
        "GET /nai, 404, ページが見つかりません",
        "GET /entries/5, 405, このページは直接開けません",
        "DELETE /entries, 405, このページは直接開けません",
        "GET /entries?month=%zz, 400, 表示できませんでした",
        "GET /error, 404, ページが見つかりません",
    })
    void エラーの画面を表示する(String requestLine, int status, String title) throws IOException {
        assertThat(RawHttp.send(port, requestLine, null, "Host: localhost:" + port))
                .startsWith("HTTP/1.1 " + status)
                .contains("text/html")
                .contains(title + "</h1>");
    }

    // T-C15
    @ParameterizedTest
    @CsvSource({
        "GET /api/nai, 404, Not Found, 見つかりません。",
        "POST /api/shops, 405, Method Not Allowed, このメソッドは使えません。",
        "GET /api/shops?type=%zz, 400, Bad Request, URLの値が正しくありません。",
        "GET /api/shops, 400, Bad Request, URLの値が正しくありません。",
        // T-H22、T-H23
        "GET /api/summary/balance, 400, Bad Request, URLの値が正しくありません。",
        "GET /api/summary/categories?month=2030-13&basis=PAID, 400, Bad Request, URLの値が正しくありません。",
        "GET /api/summary/trend?month=2030-04&basis=PAID&categoryId=x, 400, Bad Request, URLの値が正しくありません。",
        "GET /api/summary/trend?month=2030-04&basis=PAID&categoryId=999999, 404, Not Found, 見つかりません。",
        "GET /api/test/violation, 500, Internal Server Error, エラーが発生しました。",
    })
    void APIのエラーは4項目だけのJSONで返す(String requestLine, int status, String title, String detail)
            throws IOException {
        // ブラウザのアドレス欄から開いた場合も、HTMLにしない
        String[] headers = {"Host: localhost:" + port, "Accept: text/html"};
        assertThat(RawHttp.send(port, requestLine, null, headers))
                .startsWith("HTTP/1.1 " + status)
                .contains("application/problem+json")
                .contains(problem(title, status, detail));
    }

    // T-C16
    @ParameterizedTest
    @ValueSource(strings = {"/test/exception", "/test/broken-page"})
    void 予期しない例外では_作りかけの画面を出さずにエラー画面を出す(String url, CapturedOutput output) throws IOException {
        assertThat(RawHttp.get(port, url))
                .startsWith("HTTP/1.1 500")
                .contains("エラーが発生しました</h1>")
                .doesNotContain("作りかけの画面", "SAMPLE-SHOP", "IllegalStateException");

        assertThat(output)
                .contains("500 GET " + url, "IllegalStateException")
                .contains("FailingController.java:")
                .doesNotContain("SAMPLE-SHOP", "98765");
        if (url.contains("broken")) {
            assertThat(output).contains("[test/broken:6]");
        }
    }

    // T-C21
    @ParameterizedTest
    @ValueSource(strings = {"/test/violation", "/api/test/violation"})
    void 制約違反の内容をログと応答に出さない(String url, CapturedOutput output) throws IOException {
        String[] secrets = {"SAMPLE-SHOP", "98765", "SAMPLE-NOTE", "INSERT"};

        assertThat(RawHttp.get(port, url)).startsWith("HTTP/1.1 500").doesNotContain(secrets);

        assertThat(output)
                .contains("DataIntegrityViolationException", "PSQLException")
                .doesNotContain(secrets);
    }

    // T-C23
    @Test
    void 変換できない値をログに出さない(CapturedOutput output) throws IOException {
        assertThat(RawHttp.get(port, "/entries?month=himitsu1")).startsWith("HTTP/1.1 400");
        assertThat(RawHttp.get(port, "/entries?month=himitsu2%zz")).startsWith("HTTP/1.1 400");
        assertThat(RawHttp.get(port, "/himitsu3")).startsWith("HTTP/1.1 404");
        assertThat(RawHttp.get(port, "/entries/himitsu4/edit")).startsWith("HTTP/1.1 404");
        String body = "entryType=himitsu5&usedOn=himitsu6&amount=himitsu7&categoryId=himitsu8";
        assertThat(RawHttp.post(port, "/entries", body)).startsWith("HTTP/1.1 200");

        assertThat(output).contains("400 GET /entries ").doesNotContain("himitsu");
    }

    private static void assertHeaders(String response, int status) {
        assertThat(response).startsWith("HTTP/1.1 " + status);
        assertThat(header(response, "Cache-Control")).isEqualTo("no-store");
        assertThat(header(response, "X-Frame-Options")).isEqualTo("DENY");
        assertThat(header(response, "X-Content-Type-Options")).isEqualTo("nosniff");
    }

    private static String problem(String title, int status, String detail) {
        return "{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}"
                .formatted(title, status, detail);
    }
}
