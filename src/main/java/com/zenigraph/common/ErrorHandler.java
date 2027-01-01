package com.zenigraph.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/** Controllerまでの処理で起きたすべての例外を受け取る。応答は {@link ErrorPageController} で作る。 */
@ControllerAdvice
public class ErrorHandler {

    private final ErrorReporter errorReporter;

    public ErrorHandler(ErrorReporter errorReporter) {
        this.errorReporter = errorReporter;
    }

    @ExceptionHandler(Exception.class)
    public void handle(
            Exception exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        int status = errorReporter.report(request, exception);
        if (!response.isCommitted()) {
            response.sendError(status);
        }
    }
}
