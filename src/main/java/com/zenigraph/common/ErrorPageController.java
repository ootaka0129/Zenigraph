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

    /** 専用の文言を用意した状態コード。ほかは、400番台なら400、それ以外は500の文言を使う */
    private static final Set<Integer> STATUSES_WITH_TEXT = Set.of(400, 403, 404, 405, 503);

    /** JSONの {@code type}。個別の説明のページがないことを表す、規格で決められた値 */
    private static final String NO_DETAIL_PAGE = "about:blank";

    private final MessageSource messageSource;

    public ErrorPageController(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /** JSONのエラー。APIの設計で決めた4項目だけを返す。 */
    public record Problem(String type, String title, int status, String detail) {}

    /** エラーの応答を返す。JavaScriptから呼ばれるAPIでは画面を使えないため、元のURLが {@code /api/} で始まればJSON、それ以外は共通のエラー画面とする。 */
    @RequestMapping("/error")
    public Object error(HttpServletRequest request, Locale locale) {
        HttpStatus status = statusOf(request);
        String messageKey = "error." + textStatus(status);
        return isApi(request) ? json(status, messageKey, locale) : page(status, messageKey);
    }

    /** JSONの応答を作る。 */
    private ResponseEntity<Problem> json(HttpStatus status, String messageKey, Locale locale) {
        String detail = messageSource.getMessage(messageKey + ".detail", null, locale);
        Problem problem =
                new Problem(NO_DETAIL_PAGE, status.getReasonPhrase(), status.value(), detail);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    /** 共通のエラー画面を作る。 */
    private static ModelAndView page(HttpStatus status, String messageKey) {
        ModelAndView page = new ModelAndView("error", status);
        page.addObject("titleKey", messageKey + ".title");
        page.addObject("textKey", messageKey + ".text");
        return page;
    }

    /** 元の要求で決まった状態コードを返す。アドレス欄から {@code /error} を直接開いた場合は404とする。 */
    private static HttpStatus statusOf(HttpServletRequest request) {
        if (!(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer code)) {
            return HttpStatus.NOT_FOUND;
        }
        HttpStatus status = HttpStatus.resolve(code);
        return status == null ? HttpStatus.INTERNAL_SERVER_ERROR : status;
    }

    /** どの状態コードの文言を使うかを決める。応答の状態コードは変えない。 */
    private static int textStatus(HttpStatus status) {
        if (STATUSES_WITH_TEXT.contains(status.value())) {
            return status.value();
        }
        return status.is4xxClientError() ? 400 : 500;
    }

    /** エラーになった元のURLが、JSONを返すAPIかを調べる。 */
    private static boolean isApi(HttpServletRequest request) {
        return request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String uri
                && uri.startsWith("/api/");
    }
}
