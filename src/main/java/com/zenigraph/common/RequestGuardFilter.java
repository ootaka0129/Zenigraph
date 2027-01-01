package com.zenigraph.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * ほかのサイトから家計簿を読み書きされないように、すべての要求を最初に確認する。
 *
 * <p>ログイン機能がないため、ここで止めなければ、ほかのサイトからの要求も受け付けてしまう。Spring
 * MVCのInterceptorではなくFilterにしているのは、静的なファイルや存在しないURLも含めて、必ず通すため。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestGuardFilter extends OncePerRequestFilter {

    /** 受け付けるホスト名。別のサイトの名前を自分のPCに向けて、家計の内容を読み取る攻撃を防ぐため、ほかの名前は拒否する */
    private static final Set<String> ALLOWED_HOSTS = Set.of("localhost", "127.0.0.1");

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");
    private static final Set<String> ALLOWED_FETCH_SITES = Set.of("same-origin", "none");

    private final ErrorReporter errorReporter;

    public RequestGuardFilter(ErrorReporter errorReporter) {
        this.errorReporter = errorReporter;
    }

    /** 応答ヘッダーを付け、受け付けてよい要求だけを先へ進める。拒否する要求は403にする。 */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        addSecurityHeaders(response);

        if (!isAllowed(request)) {
            errorReporter.reportForbidden(request);
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        try {
            chain.doFilter(request, response);
        } catch (Exception e) {
            // 画面を作る途中の例外など、ErrorHandler に届かないもの
            errorReporter.reportAndSendError(request, response, e);
        }
    }

    /** すべての応答に、家計の内容を守るためのヘッダーを付ける。ブラウザへの保存、ほかのサイトへの埋め込み、内容の種類の推測を禁止する。 */
    private static void addSecurityHeaders(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("X-Content-Type-Options", "nosniff");
    }

    /** 自分のPCの名前で開かれていて、読み取りか、自分の画面からの送信であるかを調べる。 */
    private static boolean isAllowed(HttpServletRequest request) {
        return ALLOWED_HOSTS.contains(request.getServerName())
                && (READ_METHODS.contains(request.getMethod()) || isSentFromOwnPage(request));
    }

    /** 自分の画面からの送信かを調べる。{@code Sec-Fetch-Site} がなければ {@code Origin} で調べ、どちらもなければ受け付ける。 */
    private static boolean isSentFromOwnPage(HttpServletRequest request) {
        String fetchSite = request.getHeader("Sec-Fetch-Site");
        if (fetchSite != null) {
            return ALLOWED_FETCH_SITES.contains(fetchSite);
        }
        String origin = request.getHeader("Origin");
        return origin == null || origin.equals("http://" + request.getHeader("Host"));
    }
}
