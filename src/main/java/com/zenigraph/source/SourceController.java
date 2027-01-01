package com.zenigraph.source;

import com.zenigraph.common.PageUrl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 取り込み元の一覧、登録、編集の画面。表示する画面と、保存した後の移動先を決める。 */
@Controller
public class SourceController {

    /** 一覧のURL。登録の送り先も同じ */
    private static final String LIST_URL = "/sources";

    /** 1件の取り込み元のURL */
    private static final String SOURCE_URL = LIST_URL + PageUrl.ID;

    /** 除外条件が送られてくる項目の名前。1件ごとに、同じ名前で送られる */
    private static final String KEYWORD_PARAMETER = "keyword";

    private final SourceService sourceService;

    public SourceController(SourceService sourceService) {
        this.sourceService = sourceService;
    }

    /** 「締め日がない」では、送られた締め日と支払日を受け取らない。変換できない値や範囲の外の値でも誤りにしないよう、変換の前に除く。 */
    @InitBinder("sourceForm")
    void ignoreScheduleWithoutClosingDay(WebDataBinder binder, HttpServletRequest request) {
        if ("false".equals(request.getParameter("hasClosingDay"))) {
            binder.setDisallowedFields("closingDay", "paymentMonthOffset", "paymentDay");
        }
    }

    /** 登録済みの取り込み元の一覧を表示する。 */
    @GetMapping(LIST_URL)
    public String list(Model model) {
        model.addAttribute("sources", sourceService.findAll());
        return "sources/list";
    }

    /** 新しい取り込み元を登録する画面を表示する。 */
    @GetMapping(LIST_URL + "/new")
    public String newSource(Model model) {
        model.addAttribute(SourceForm.forNewSource());
        return showNewForm(model);
    }

    /**
     * 取り込み元を登録し、一覧に移動する。誤りがあれば、登録せずに入力の画面を表示し直す。
     *
     * @param parameters 送られたすべての値。除外条件は、ここから取り出す。{@link SourceForm}
     *     への自動の変換では、1件だけの「a,b」が「a」と「b」に分かれ、関係のない明細まで取り込まれなくなるため
     */
    @PostMapping(LIST_URL)
    public String create(
            @Valid SourceForm form,
            BindingResult result,
            @RequestParam MultiValueMap<String, String> parameters,
            Model model,
            RedirectAttributes redirectAttributes) {
        form.setKeywords(parameters.get(KEYWORD_PARAMETER));
        sourceService.validate(form, null, result);
        if (!saveIfValid(result, () -> sourceService.create(form))) {
            return showNewForm(model);
        }
        return redirectToList(redirectAttributes);
    }

    /** 編集の画面を表示する。取り込み元がなければ404にする。 */
    @GetMapping(SOURCE_URL + "/edit")
    public String edit(@PathVariable long id, Model model) {
        ImportSource source = sourceService.get(id);
        model.addAttribute(SourceForm.from(source, sourceService.findKeywords(id)));
        return showEditForm(id, model);
    }

    /**
     * 取り込み元を変更し、一覧に移動する。誤りがあれば、変更せずに編集の画面を表示し直す。
     *
     * <p>対象がないときに、入力の誤りではなく404を返すため、入力の確認より先に取り込み元を調べる。
     *
     * @param parameters 送られたすべての値。使う理由は {@link #create} と同じ
     */
    @PostMapping(SOURCE_URL)
    public String update(
            @PathVariable long id,
            @Valid SourceForm form,
            BindingResult result,
            @RequestParam MultiValueMap<String, String> parameters,
            Model model,
            RedirectAttributes redirectAttributes) {
        sourceService.get(id);
        form.setKeywords(parameters.get(KEYWORD_PARAMETER));
        sourceService.validate(form, id, result);
        if (!saveIfValid(result, () -> sourceService.update(id, form))) {
            return showEditForm(id, model);
        }
        return redirectToList(redirectAttributes);
    }

    /**
     * 誤りがなければ保存する。
     *
     * <p>確認と保存の間に、別のタブで同じ名前が登録されると、保存で一意制約の違反になる。その場合も、確認で見つけたときと同じ誤りにする。除外条件の重複は先に除いてあるため、違反は名前の重複だけで起こる。
     *
     * @param save 保存の処理
     * @return 保存したら true。誤りがあり、画面を表示し直す必要があれば false
     */
    private boolean saveIfValid(BindingResult result, Runnable save) {
        if (result.hasErrors()) {
            return false;
        }
        try {
            save.run();
            return true;
        } catch (DuplicateKeyException e) {
            sourceService.rejectDuplicatedName(result);
            return false;
        }
    }

    /** 新しい登録の画面を表示する。 */
    private static String showNewForm(Model model) {
        model.addAttribute("isNew", true);
        model.addAttribute("action", LIST_URL);
        return showForm(model);
    }

    /** 編集の画面を表示する。 */
    private static String showEditForm(long id, Model model) {
        model.addAttribute("isNew", false);
        model.addAttribute("action", LIST_URL + "/" + id);
        return showForm(model);
    }

    /** 登録と編集で共通の画面を表示する。 */
    private static String showForm(Model model) {
        model.addAttribute("backUrl", LIST_URL);
        model.addAttribute("charsets", SourceForm.CHARSETS);
        model.addAttribute("expenseSigns", ExpenseSign.values());
        model.addAttribute("trueOrFalse", List.of(true, false));
        return "sources/form";
    }

    /** 保存した後に、完了のメッセージを付けて一覧に移動する。 */
    private static String redirectToList(RedirectAttributes redirectAttributes) {
        return PageUrl.redirectWithMessage(LIST_URL, "source.message.saved", redirectAttributes);
    }
}
