package com.zenigraph.common;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.HandlerMapping;
import org.thymeleaf.exceptions.TemplateProcessingException;

/** 例外から状態コードを決めて、ログに残す。例外のメッセージには店名や金額が含まれることがあるため、残さない。 */
@Component
public class ErrorReporter {

    private static final Logger log = LoggerFactory.getLogger(ErrorReporter.class);

    /** 原因が循環していても終わるようにする */
    private static final int MAX_CAUSES = 30;

    /** 状態コードを決めてログに残し、その状態コードを返す。 */
    public int report(HttpServletRequest request, Throwable exception) {
        List<Throwable> chain =
                Stream.iterate(exception, Objects::nonNull, Throwable::getCause)
                        .limit(MAX_CAUSES)
                        .toList();
        Optional<String> connectionError = connectionErrorState(chain);
        int status = connectionError.isPresent() ? 503 : statusOf(chain);

        String method = request.getMethod();
        String url = urlPattern(request);
        String type = exception.getClass().getName();
        if (connectionError.isPresent()) {
            log.warn("{} {} {} {} SQLState={}", status, method, url, type, connectionError.get());
        } else if (status < 500) {
            log.warn("{} {} {} {}", status, method, url, type);
        } else {
            log.error("{} {} {}{}", status, method, url, describe(chain));
        }
        return status;
    }

    /** 安全の確認で拒否したことを残す。例外はないため、クラス名の代わりに「-」とする。 */
    public void reportForbidden(HttpServletRequest request) {
        log.warn("403 {} {} -", request.getMethod(), urlPattern(request));
    }

    private static Optional<String> connectionErrorState(List<Throwable> chain) {
        return find(chain, SQLException.class)
                .map(SQLException::getSQLState)
                .filter(Objects::nonNull)
                .filter(state -> state.startsWith("08") || state.startsWith("57P"))
                .findFirst();
    }

    private static int statusOf(List<Throwable> chain) {
        Optional<ErrorResponse> response = find(chain, ErrorResponse.class).findFirst();
        if (response.isPresent()) {
            return response.get().getStatusCode().value();
        }
        boolean invalidValue =
                find(chain, TypeMismatchException.class).findAny().isPresent()
                        || find(chain, InvalidParameterException.class).findAny().isPresent();
        return invalidValue ? 400 : 500;
    }

    private static <T> Stream<T> find(List<Throwable> chain, Class<T> type) {
        return chain.stream().filter(type::isInstance).map(type::cast);
    }

    /** 受け取ったURLには入力された値が含まれるため、プログラムに書いた型を使う。 */
    private static String urlPattern(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        // 「/**」は静的なファイルの型で、存在しないURLもこれに当たる
        return pattern == null || pattern.equals("/**") ? "-" : pattern.toString();
    }

    private static String describe(List<Throwable> chain) {
        return chain.stream()
                .map(e -> "\n  " + e.getClass().getName() + template(e) + places(e))
                .collect(Collectors.joining());
    }

    private static String template(Throwable exception) {
        if (exception instanceof TemplateProcessingException e && e.getTemplateName() != null) {
            return " [" + e.getTemplateName() + ":" + e.getLine() + "]";
        }
        return "";
    }

    /** 発生した場所と、そこに至るまでに通った、このアプリの場所。 */
    private static String places(Throwable exception) {
        StackTraceElement[] trace = exception.getStackTrace();
        Stream<StackTraceElement> own =
                Stream.of(trace).filter(e -> e.getClassName().startsWith("com.zenigraph."));
        return Stream.concat(Stream.of(trace).limit(1), own.limit(3))
                .distinct()
                .map(e -> "\n    at " + e)
                .collect(Collectors.joining());
    }
}
