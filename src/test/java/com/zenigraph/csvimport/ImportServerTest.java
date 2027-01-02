package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.support.RawHttp;
import com.zenigraph.support.TestData;
import jakarta.servlet.ServletContext;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchService;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.apache.catalina.Context;
import org.apache.catalina.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Import;

/** 実際のサーバーで確かめる。MockMvcでは、ファイルの受け取りと、セッションの時間切れが行われないため。 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestData.class)
@ExtendWith(OutputCaptureExtension.class)
class ImportServerTest {

    private static final int ONE_MEGABYTE = 1_048_576;

    private static final String CSV = "利用日,金額,店名\n2030/4/1,1000,見本書店\n";

    @LocalServerPort private int port;

    @Autowired private TestData data;

    @Autowired private ServletContext servletContext;

    @Autowired private ServletWebServerApplicationContext applicationContext;

    private long sourceId;

    @BeforeEach
    void createSource() {
        data.clean();
        sourceId = data.importableSource("カードA");
    }

    // T-I01。ファイルがない場合は、ImportNewTest で確かめる
    @Test
    void ちょうど1MBのCSVを受け付け_1バイトでも超えれば理由を出す() throws IOException {
        assertThat(upload(csvOfSize(ONE_MEGABYTE))).startsWith("HTTP/1.1 302");

        assertThat(upload(csvOfSize(ONE_MEGABYTE + 1)))
                .startsWith("HTTP/1.1 200")
                .contains("id=\"file-error\">ファイルは1MB以下にしてください。</span>")
                .contains(">カードA</option>");
    }

    // T-I02。受け取りが終わると消えるファイルにも気づけるよう、送る前から見張る
    @Test
    void 受け取ったCSVを_一時ファイルに書き出さない() throws Exception {
        Path uploadDirectory =
                ((File) servletContext.getAttribute(ServletContext.TEMPDIR)).toPath();
        try (WatchService watcher = uploadDirectory.getFileSystem().newWatchService()) {
            uploadDirectory.register(watcher, StandardWatchEventKinds.ENTRY_CREATE);

            assertThat(upload(csvOfSize(ONE_MEGABYTE))).startsWith("HTTP/1.1 302");
            assertThat(upload(csvOfSize(ONE_MEGABYTE + 1))).startsWith("HTTP/1.1 200");

            assertThat(watcher.poll(1, TimeUnit.SECONDS)).isNull();
        }
    }

    // T-I05。本文は、終わりの区切りがないもの、ヘッダーの途中で切れたもの、正しいものの順
    @ParameterizedTest
    @CsvSource({
        "; boundary=x, '--x|Content-Disposition: form-data; name=\"sourceId\"||1'",
        "; boundary=x, '--x|Content-Disposition: form-data; na'",
        "'', '--x|Content-Disposition: form-data; name=\"sourceId\"||1|--x--|'",
    })
    void 送る形式が壊れていれば_400にする(String boundary, String body, CapturedOutput output)
            throws IOException {
        String response =
                RawHttp.post(
                        port,
                        "/imports/confirm",
                        "multipart/form-data" + boundary,
                        body.replace("|", "\r\n"));

        assertThat(response).startsWith("HTTP/1.1 400").contains("表示できませんでした</h1>");
        assertThat(output).contains("400 POST /imports/confirm ").doesNotContain("500 POST");
    }

    // T-I23
    @Test
    void CSVの値を_誤りの表示とログに出さない(CapturedOutput output) throws IOException {
        String header = "利用日,金額,店名\n";
        String secretLine = "himitsu-date,98765x,HIMITSU-SHOP\n";

        String unreadable = upload(bytes(header + secretLine));
        String tooManyColumns = upload(bytes(header + "2030/4/1,1,HIMITSU-SHOP,98765\n"));
        String brokenQuote = upload(bytes(header + secretLine + "\"HIMITSU\"x\n"));
        String undecodable = upload(bytes(header + secretLine + "\0"));
        String noDetails = upload(bytes("HIMITSU-HEADER\n"));
        String tooLarge = upload(bytes("HIMITSU".repeat(ONE_MEGABYTE / 7 + 1)));

        assertThat(unreadable).contains("読み取れない行が1件", "日付として読み取れません", "数字として読み取れません");
        assertThat(tooManyColumns).contains("列の数が見出しより多くなっています");
        assertThat(brokenQuote).contains("3行目の引用符を読み取れません。");
        assertThat(undecodable).contains("文字を読み取れませんでした。");
        assertThat(noDetails).contains("取り込む明細が1件もありません。");
        assertThat(tooLarge).contains("ファイルは1MB以下にしてください。");
        assertThat(unreadable + tooManyColumns + brokenQuote + undecodable + noDetails + tooLarge)
                .doesNotContainIgnoringCase("himitsu")
                .doesNotContain("98765");
        assertThat(output).doesNotContain("himitsu", "HIMITSU", "98765", "sample.csv");
    }

    // T-I46。期限が30分であることを確かめてから、期限だけを1秒に縮め、実際に時間切れにする
    @Test
    void セッションは30分で切れ_切れた後は_確認の内容が見つからないと案内する() throws Exception {
        String uploaded = upload(bytes(CSV));
        String cookie = cookieOf(uploaded);
        String confirmUrl = RawHttp.header(uploaded, "Location").replaceFirst("http://[^/]+", "");
        assertThat(get(confirmUrl, cookie)).startsWith("HTTP/1.1 200").contains("見本書店");

        Session session = findSession(cookie);
        assertThat(session.getMaxInactiveInterval())
                .isEqualTo(Math.toIntExact(Duration.ofMinutes(30).toSeconds()));
        session.setMaxInactiveInterval(1);
        Thread.sleep(1500);

        String expired = get(confirmUrl, cookie);
        assertThat(expired).startsWith("HTTP/1.1 302").doesNotContain("見本書店");
        assertThat(RawHttp.header(expired, "Location")).endsWith("/imports/new");
        assertThat(get("/imports/new", cookieOf(expired))).contains("確認の内容が見つかりません。");
    }

    private String upload(byte[] csv) throws IOException {
        return RawHttp.postFile(port, "/imports/confirm", "sourceId=" + sourceId, "file", csv);
    }

    private String get(String url, String cookie) throws IOException {
        return RawHttp.send(
                port, "GET " + url, null, "Host: localhost:" + port, "Cookie: " + cookie);
    }

    /** 応答から、次の要求に付けるセッションのCookieを取り出す。 */
    private static String cookieOf(String response) {
        return RawHttp.header(response, "Set-Cookie").split(";")[0];
    }

    /** サーバーの中から、Cookieの番号のセッションを探す。 */
    private Session findSession(String cookie) throws IOException {
        TomcatWebServer server = (TomcatWebServer) applicationContext.getWebServer();
        Context context = (Context) server.getTomcat().getHost().findChildren()[0];
        return context.getManager().findSession(cookie.substring(cookie.indexOf('=') + 1));
    }

    /** 読み取れるCSVの後ろに改行を足して、大きさをそろえる。末尾の空行は、読み取りに影響しない。 */
    private static byte[] csvOfSize(int size) {
        byte[] csv = bytes(CSV);
        byte[] padded = Arrays.copyOf(csv, size);
        Arrays.fill(padded, csv.length, size, (byte) '\n');
        return padded;
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
