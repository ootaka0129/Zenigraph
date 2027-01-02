package com.zenigraph.common;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 画面のURLと移動の、共通の決まり。Controllerで使う。 */
public final class PageUrl {

    /** URLのうち、1件の対象を表す番号の部分。bigint に入らない桁数と、数字以外は、404にする */
    public static final String ID = "/{id:\\d{1,18}}";

    private PageUrl() {}

    /**
     * 移動先で1回だけ表示するメッセージを付けて、移動させる。URLに残さず、再読み込みでは表示しないよう、フラッシュ属性で渡す。
     *
     * @param messageKey メッセージのキー。移動先の画面では、{@code layout.html} の {@code message} が表示する
     * @return Controllerの戻り値にする、移動の指示
     */
    public static String redirectWithMessage(
            String url, String messageKey, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("messageKey", messageKey);
        return "redirect:" + url;
    }

    /**
     * 件数を入れたメッセージを付けて移動させる。ほかは {@link #redirectWithMessage(String, String, RedirectAttributes)}
     * と同じ。
     *
     * @param count メッセージの {@code {0}} に入れる件数
     */
    public static String redirectWithMessage(
            String url, String messageKey, int count, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("messageCount", count);
        return redirectWithMessage(url, messageKey, redirectAttributes);
    }
}
