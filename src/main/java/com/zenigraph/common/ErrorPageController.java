package com.zenigraph.common;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

/** エラーの応答を作る。データベースにつながらないときにも表示するため、データベースは使わない。 */
@Controller
public class ErrorPageController implements ErrorController {

    private static final Set<Integer> STATUSES_WITH_TEXT = Set.of(400, 403, 404, 405, 503);

    private final MessageSource messageSource;

    public ErrorPageController(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /** JSONのエラー。APIの設計で決めた4項目だけを返す。 */
    public record Problem(String type, String title, int status, String detail) {}

    @RequestMapping("/error")
    public Object error(HttpServletRequest request, Locale locale) {
        HttpStatus status = statusOf(request);
        String key = "error." + textStatus(status);
        if (isApi(request)) {
            String detail = messageSource.getMessage(key + ".detail", null, locale);
            return ResponseEntity.status(status)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(
                            new Problem(
                                    "about:blank",
                                    status.getReasonPhrase(),
                                    status.value(),
                                    detail));
        }
        ModelAndView page = new ModelAndView("error", status);
        page.addObject("titleKey", key + ".title");
        page.addObject("textKey", key + ".text");
        return page;
    }

    private static HttpStatus statusOf(HttpServletRequest request) {
        // アドレス欄から /error を直接開いた場合は、値がない
        if (!(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer code)) {
            return HttpStatus.NOT_FOUND;
        }
        HttpStatus status = HttpStatus.resolve(code);
        return status == null ? HttpStatus.INTERNAL_SERVER_ERROR : status;
    }

    private static int textStatus(HttpStatus status) {
        if (STATUSES_WITH_TEXT.contains(status.value())) {
            return status.value();
        }
        return status.is4xxClientError() ? 400 : 500;
    }

    private static boolean isApi(HttpServletRequest request) {
        return request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String uri
                && uri.startsWith("/api/");
    }
}
