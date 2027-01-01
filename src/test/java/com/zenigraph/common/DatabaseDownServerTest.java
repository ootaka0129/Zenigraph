package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.support.RawHttp;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 起動した後にデータベースにつながらなくなった場合。ほかのテストに影響しないよう、間に中継を置いて切る。 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FailingController.class)
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext
class DatabaseDownServerTest {

    private static final Relay RELAY = new Relay();

    @LocalServerPort private int port;

    @DynamicPropertySource
    static void connectThroughRelay(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:postgresql://127.0.0.1:" + RELAY.start(0) + "/zenigraph_test");
    }

    // T-C17。再開後に戻ることは、T-C18の自動で確かめられる部分
    @Test
    void つながらない間は数秒で503を返し_つながれば元に戻る(CapturedOutput output) throws Exception {
        assertThat(RawHttp.get(port, "/test/query")).startsWith("HTTP/1.1 200");

        int relayPort = RELAY.stop();
        // 使ってから0.5秒以内の接続は、切れているかを確認せずに使われる。実際に止めて開き直すときは、それより後になる
        Thread.sleep(600);
        for (String url : List.of("/test/query", "/test/query-in-transaction", "/")) {
            Instant start = Instant.now();
            assertThat(RawHttp.get(port, url))
                    .startsWith("HTTP/1.1 503")
                    .contains("データベースにつながりません</h1>");
            assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(8));
        }
        assertThat(RawHttp.get(port, "/api/shops?type=EXPENSE"))
                .startsWith("HTTP/1.1 503")
                .contains("application/problem+json");
        assertThat(output).contains("503 GET /test/query ", "SQLState=08");

        RELAY.start(relayPort);
        // 接続を試す間隔は少しずつ延びるため、戻るまでに数秒かかることがある
        Instant limit = Instant.now().plusSeconds(20);
        String response = RawHttp.get(port, "/test/query");
        while (!response.startsWith("HTTP/1.1 200") && Instant.now().isBefore(limit)) {
            response = RawHttp.get(port, "/test/query");
        }
        assertThat(response).startsWith("HTTP/1.1 200");
        RELAY.stop();
    }

    /** テスト用のデータベースへの中継。 */
    private static class Relay {

        private final List<Socket> sockets = new CopyOnWriteArrayList<>();
        private ServerSocket server;

        int start(int port) {
            try {
                server = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            ServerSocket current = server;
            Thread.ofVirtual().start(() -> accept(current));
            return current.getLocalPort();
        }

        /** 中継を止め、つないでいる接続もすべて切る。 */
        synchronized int stop() throws IOException {
            int port = server.getLocalPort();
            server.close();
            for (Socket socket : sockets) {
                socket.close();
            }
            sockets.clear();
            return port;
        }

        private void accept(ServerSocket current) {
            try {
                while (true) {
                    Socket client = current.accept();
                    Socket database = new Socket("127.0.0.1", 5433);
                    if (!register(current, client, database)) {
                        return;
                    }
                    Thread.ofVirtual().start(() -> copy(client, database));
                    Thread.ofVirtual().start(() -> copy(database, client));
                }
            } catch (IOException e) {
                // 中継を止めたとき
            }
        }

        /**
         * 中継を止めたときに切る対象に加える。
         *
         * <p>データベースにつないでいる間に中継が止められると、切る対象から漏れて、その接続だけが使え続ける。そのため、止める処理と同時に動かないようにし、すでに止められていれば、ここで切る。
         *
         * @return 中継がすでに止められていれば false
         */
        private synchronized boolean register(ServerSocket current, Socket client, Socket database)
                throws IOException {
            if (current.isClosed()) {
                client.close();
                database.close();
                return false;
            }
            sockets.addAll(List.of(client, database));
            return true;
        }

        private static void copy(Socket from, Socket to) {
            try (from;
                    to;
                    InputStream in = from.getInputStream();
                    OutputStream out = to.getOutputStream()) {
                in.transferTo(out);
            } catch (IOException e) {
                // 接続を切ったとき
            }
        }
    }
}
