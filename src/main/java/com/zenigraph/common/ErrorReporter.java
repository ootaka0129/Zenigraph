package com.zenigraph.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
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
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.HandlerMapping;
import org.thymeleaf.exceptions.TemplateProcessingException;

/**
 * 例外から状態コードを決めて、ログに残す。
 *
 * <p>例外のメッセージは残さない。制約違反では、登録しようとした店名や金額が含まれるなど、家計の内容がログに出ることがあるため。代わりに、クラス名と発生した場所から原因を調べられるようにする。
 */
@Component
public class ErrorReporter {

    private static final Logger log = LoggerFactory.getLogger(ErrorReporter.class);

    /** たどる原因の数の上限。原因が循環していても終わるようにする */
    private static final int MAX_CAUSES = 30;

    /** 接続の失敗を表す {@code SQLState} の先頭 */
    private static final String CONNECTION_FAILURE = "08";

    /** データベースの停止や起動の途中を表す {@code SQLState} の先頭 */
    private static final String DATABASE_NOT_RUNNING = "57P";

    /** 静的なファイルのURLの型。存在しないURLもこれに当たる */
    private static final String STATIC_FILE_PATTERN = "/**";

    private static final String APP_PACKAGE = "com.zenigraph.";

    /** 例外1つにつき、ログに残すこのアプリの場所の数 */
    private static final int MAX_APP_PLACES = 3;

    /**
     * 例外をログに残し、決めた状態コードでエラーの応答を始める。
     *
     * <p>すでに応答を送り始めていれば、状態コードを変えられないため、ログに残すだけとする。
     */
    public void reportAndSendError(
            HttpServletRequest request, HttpServletResponse response, Throwable exception)
            throws IOException {
        int status = report(request, exception);
        if (!response.isCommitted()) {
            response.sendError(status);
        }
    }

    /**
     * 例外から状態コードを決めてログに残す。500番台（503を除く）では、原因と発生した場所も残す。
     *
     * @return 決めた状態コード
     */
    public int report(HttpServletRequest request, Throwable exception) {
        List<Throwable> chain = causeChain(exception);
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

    /** 例外と、その原因を、外側から順に並べる。 */
    private static List<Throwable> causeChain(Throwable exception) {
        return Stream.iterate(exception, Objects::nonNull, Throwable::getCause)
                .limit(MAX_CAUSES)
                .toList();
    }

    /**
     * データベースにつながらないことを表す {@code SQLState} を探す。
     *
     * <p>例外の種類は、トランザクションの有無で変わるため、見分けるのに使わない。
     *
     * @return つながらないことが原因でなければ空
     */
    private static Optional<String> connectionErrorState(List<Throwable> chain) {
        return find(chain, SQLException.class)
                .map(SQLException::getSQLState)
                .filter(Objects::nonNull)
                .filter(ErrorReporter::isConnectionError)
                .findFirst();
    }

    /** {@code SQLState} が、データベースにつながらないことを表すかを調べる。 */
    private static boolean isConnectionError(String sqlState) {
        return sqlState.startsWith(CONNECTION_FAILURE) || sqlState.startsWith(DATABASE_NOT_RUNNING);
    }

    /** 状態コードを決める。例外が状態コードを持てばその値、値の変換の失敗か、ファイルを送る形式の誤りなら400、それ以外は500とする。 */
    private static int statusOf(List<Throwable> chain) {
        Optional<ErrorResponse> response = find(chain, ErrorResponse.class).findFirst();
        if (response.isPresent()) {
            return response.get().getStatusCode().value();
        }
        boolean isInvalidRequest =
                find(chain, TypeMismatchException.class).findAny().isPresent()
                        || find(chain, InvalidParameterException.class).findAny().isPresent()
                        || find(chain, MultipartException.class).findAny().isPresent();
        return isInvalidRequest ? 400 : 500;
    }

    /** 例外の並びから、指定した種類のものだけを取り出す。 */
    private static <T> Stream<T> find(List<Throwable> chain, Class<T> type) {
        return chain.stream().filter(type::isInstance).map(type::cast);
    }

    /**
     * ログに残すURLを返す。受け取ったURLには入力された値が含まれるため、プログラムに書いた型（例: {@code /entries/{id}/edit}）を使う。
     *
     * @return 型がなければ「-」
     */
    private static String urlPattern(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (pattern == null || pattern.equals(STATIC_FILE_PATTERN)) {
            return "-";
        }
        return pattern.toString();
    }

    /** すべての例外のクラス名と発生した場所を、改行でつないだ文字列にする。メッセージは含めない。 */
    private static String describe(List<Throwable> chain) {
        return chain.stream()
                .map(e -> "\n  " + e.getClass().getName() + template(e) + places(e))
                .collect(Collectors.joining());
    }

    /**
     * 画面を作る途中の例外から、テンプレートの名前と行番号を取り出す。
     *
     * @return 画面の例外でなければ空文字
     */
    private static String template(Throwable exception) {
        if (exception instanceof TemplateProcessingException e && e.getTemplateName() != null) {
            return " [" + e.getTemplateName() + ":" + e.getLine() + "]";
        }
        return "";
    }

    /** 例外が発生した場所と、そこに至るまでに通った、このアプリの場所を並べる。 */
    private static String places(Throwable exception) {
        StackTraceElement[] trace = exception.getStackTrace();
        Stream<StackTraceElement> origin = Stream.of(trace).limit(1);
        Stream<StackTraceElement> appPlaces =
                Stream.of(trace)
                        .filter(place -> place.getClassName().startsWith(APP_PACKAGE))
                        .limit(MAX_APP_PLACES);
        return Stream.concat(origin, appPlaces)
                .distinct()
                .map(place -> "\n    at " + place)
                .collect(Collectors.joining());
    }
}
