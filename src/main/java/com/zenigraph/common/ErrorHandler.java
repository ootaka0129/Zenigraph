package com.zenigraph.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Controllerまでの処理で起きたすべての例外を受け取る。
 *
 * <p>応答はここでは作らず、{@link ErrorPageController} に任せる。HTMLとJSONの出し分けを1か所にまとめるため。
 */
@ControllerAdvice
public class ErrorHandler {

    private final ErrorReporter errorReporter;

    public ErrorHandler(ErrorReporter errorReporter) {
        this.errorReporter = errorReporter;
    }

    /** 例外をログに残し、状態コードだけを返す。エラーの画面やJSONは、この後に {@code /error} で作られる。 */
    @ExceptionHandler(Exception.class)
    public void handle(
            Exception exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        errorReporter.reportAndSendError(request, response, exception);
    }
}
