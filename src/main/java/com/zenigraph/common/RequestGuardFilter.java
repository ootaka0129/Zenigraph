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

/** ほかのサイトから家計簿を読み書きされないように、すべての要求を最初に確認する。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestGuardFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_HOSTS = Set.of("localhost", "127.0.0.1");
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");
    private static final Set<String> ALLOWED_FETCH_SITES = Set.of("same-origin", "none");

    private final ErrorReporter errorReporter;

    public RequestGuardFilter(ErrorReporter errorReporter) {
        this.errorReporter = errorReporter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("X-Content-Type-Options", "nosniff");

        if (!isAllowed(request)) {
            errorReporter.reportForbidden(request);
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        try {
            chain.doFilter(request, response);
        } catch (Exception e) {
            // 画面を作る途中の例外など、ErrorHandler に届かないもの
            int status = errorReporter.report(request, e);
            if (!response.isCommitted()) {
                response.sendError(status);
            }
        }
    }

    private static boolean isAllowed(HttpServletRequest request) {
        return ALLOWED_HOSTS.contains(request.getServerName())
                && (READ_METHODS.contains(request.getMethod()) || isSentFromOwnPage(request));
    }

    private static boolean isSentFromOwnPage(HttpServletRequest request) {
        String fetchSite = request.getHeader("Sec-Fetch-Site");
        if (fetchSite != null) {
            return ALLOWED_FETCH_SITES.contains(fetchSite);
        }
        String origin = request.getHeader("Origin");
        return origin == null || origin.equals("http://" + request.getHeader("Host"));
    }
}
