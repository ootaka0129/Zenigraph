package com.zenigraph.entry;

import com.zenigraph.category.CategoryService;
import com.zenigraph.category.EntryType;
import com.zenigraph.common.Months;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 明細の一覧、登録、編集、削除の画面。表示する画面と、送信した後の移動先を決める。 */
@Controller
public class EntryController {

    /** 一覧のURL。登録の送り先も同じ */
    static final String LIST_URL = "/entries";

    /** 1件の明細のURL。bigint に入らない桁数と、数字以外は、404にする */
    private static final String ENTRY_URL = LIST_URL + "/{id:\\d{1,18}}";

    private final EntryService entryService;
    private final CategoryService categoryService;
    private final Clock clock;

    public EntryController(
            EntryService entryService, CategoryService categoryService, Clock clock) {
        this.entryService = entryService;
        this.categoryService = categoryService;
        this.clock = clock;
    }

    /** 収入では、送られた支払方法を受け取らない。変換できない値でも誤りにしないよう、変換の前に除く。 */
    @InitBinder("entryForm")
    void ignorePaymentMethodOfIncome(WebDataBinder binder, HttpServletRequest request) {
        if (EntryType.INCOME.name().equals(request.getParameter("entryType"))) {
            binder.setDisallowedFields("paymentMethod");
        }
    }

    /**
     * 1か月分の明細の一覧を表示する。
     *
     * @param month null なら今月とする
     * @param categoryId null なら、すべてのカテゴリとする。存在しなければ404にする
     */
    @GetMapping(LIST_URL)
    public String list(
            @RequestParam(required = false) YearMonth month,
            @RequestParam(defaultValue = "PAID") Basis basis,
            @RequestParam(required = false) Long categoryId,
            Model model) {
        YearMonth shownMonth = month == null ? YearMonth.now(clock) : month;
        model.addAttribute("entries", entryService.findByMonth(shownMonth, basis, categoryId));
        model.addAttribute("month", shownMonth);
        model.addAttribute("minMonth", Months.MIN);
        model.addAttribute("maxMonth", Months.MAX);
        model.addAttribute("basis", basis);
        model.addAttribute("bases", Basis.values());
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("categories", categoryService.findAllByType());
        return "entries/list";
    }

    /** 手入力の画面を、支出と今日の日付を入れた状態で表示する。{@link EntryForm} は区分の初期値を持たないため、ここで入れる。 */
    @GetMapping(LIST_URL + "/new")
    public String newEntry(Model model) {
        EntryForm form = new EntryForm();
        form.setEntryType(EntryType.EXPENSE);
        form.setUsedOn(LocalDate.now(clock));
        model.addAttribute(form);
        return showNewForm(model);
    }

    /** 手入力の明細を登録し、利用日の月の一覧に移動する。誤りか同じ明細があれば、登録せずに入力の画面を表示し直す。 */
    @PostMapping(LIST_URL)
    public String create(
            @Valid EntryForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (needsCorrection(form, null, result, model)) {
            return showNewForm(model);
        }
        entryService.create(form);
        String usedMonthUrl = LIST_URL + "?month=" + YearMonth.from(form.getUsedOn());
        return redirect(usedMonthUrl, "entry.message.created", redirectAttributes);
    }

    /** 編集の画面を表示する。手入力とCSVの明細では変更できる項目が違うため、別の画面を使う。明細がなければ404にする。 */
    @GetMapping(ENTRY_URL + "/edit")
    public String edit(@PathVariable long id, ListFilter filter, Model model) {
        Entry entry = entryService.get(id);
        if (entry.isManual()) {
            model.addAttribute(EntryForm.from(entry));
            return showManualForm(entry, filter, model);
        }
        model.addAttribute(ImportedEntryForm.from(entry));
        return showImportedForm(entry, filter, model);
    }

    /**
     * 手入力の明細を変更し、元の一覧に移動する。誤りか同じ明細があれば、変更せずに編集の画面を表示し直す。
     *
     * <p>対象がないときに、入力の誤りではなく404を返すため、入力の確認より先に明細を調べる。
     */
    @PostMapping(ENTRY_URL)
    public String updateManual(
            @PathVariable long id,
            @Valid EntryForm form,
            BindingResult result,
            ListFilter filter,
            Model model,
            RedirectAttributes redirectAttributes) {
        Entry entry = entryService.getManual(id);
        if (needsCorrection(form, id, result, model)) {
            return showManualForm(entry, filter, model);
        }
        entryService.updateManual(id, form);
        // 支払日も利用日と同じ日に変わるため、保存した後の利用日を使う
        String backUrl = backUrl(filter, form.getUsedOn());
        return redirect(backUrl, "entry.message.saved", redirectAttributes);
    }

    /**
     * CSVの明細のカテゴリと備考を変更し、元の一覧に移動する。誤りがあれば、変更せずに編集の画面を表示し直す。
     *
     * <p>対象がないときに、入力の誤りではなく404を返すため、入力の確認より先に明細を調べる。
     */
    @PostMapping(ENTRY_URL + "/imported")
    public String updateImported(
            @PathVariable long id,
            @Valid ImportedEntryForm form,
            BindingResult result,
            ListFilter filter,
            Model model,
            RedirectAttributes redirectAttributes) {
        Entry entry = entryService.getImported(id);
        entryService.validate(form, result);
        if (result.hasErrors()) {
            return showImportedForm(entry, filter, model);
        }
        entryService.updateImported(id, form);
        String backUrl = backUrl(filter, entry.paidOn());
        return redirect(backUrl, "entry.message.saved", redirectAttributes);
    }

    /** 手入力の明細を削除し、元の一覧に移動する。手入力の有効な明細がなければ404にする。 */
    @PostMapping(ENTRY_URL + "/delete")
    public String delete(
            @PathVariable long id, ListFilter filter, RedirectAttributes redirectAttributes) {
        Entry entry = entryService.deleteManual(id);
        String backUrl = backUrl(filter, entry.paidOn());
        return redirect(backUrl, "entry.message.deleted", redirectAttributes);
    }

    /**
     * 手入力の内容を確認し、入力の画面を表示し直す必要があるかを返す。見つかった同じ明細は、警告に出すために画面へ渡す。登録と編集で同じ確認をするため、ここにまとめる。
     *
     * @param editingId 編集中の明細。新しい登録では null
     */
    private boolean needsCorrection(
            EntryForm form, Long editingId, BindingResult result, Model model) {
        List<Entry> sameEntries = entryService.validate(form, editingId, result);
        model.addAttribute("sameEntries", sameEntries);
        return result.hasErrors() || !sameEntries.isEmpty();
    }

    /** 新しい登録の画面を表示する。 */
    private String showNewForm(Model model) {
        model.addAttribute("action", LIST_URL);
        model.addAttribute("backUrl", LIST_URL);
        return showForm(model);
    }

    /** 手入力の明細の編集の画面を表示する。 */
    private String showManualForm(Entry entry, ListFilter filter, Model model) {
        addEditedEntry(entry, filter, model);
        model.addAttribute("action", LIST_URL + "/" + entry.id());
        return showForm(model);
    }

    /** 登録と、手入力の明細の編集で共通の画面を表示する。画面は、{@code entry} の有無でどちらかを見分ける。 */
    private String showForm(Model model) {
        model.addAttribute("entryTypes", EntryType.values());
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("minDate", Months.FIRST_DATE);
        model.addAttribute("maxDate", Months.LAST_DATE);
        model.addAttribute("categories", categoryService.findAllByType());
        return "entries/form";
    }

    /** CSVの明細の編集の画面を表示する。CSVの明細は支出だけのため、支出のカテゴリだけを出す。 */
    private String showImportedForm(Entry entry, ListFilter filter, Model model) {
        addEditedEntry(entry, filter, model);
        model.addAttribute("categories", categoryService.findAllByType().get(EntryType.EXPENSE));
        return "entries/imported-form";
    }

    /** 編集中の明細と、「一覧に戻る」の移動先を画面へ渡す。 */
    private void addEditedEntry(Entry entry, ListFilter filter, Model model) {
        model.addAttribute("entry", entry);
        model.addAttribute("backUrl", backUrl(filter, entry.paidOn()));
    }

    /**
     * 元の一覧に戻るURLを作る。変更、削除、「一覧に戻る」のリンクで、戻り先をそろえるために使う。
     *
     * @param paidOn 絞り込みの値が正しくないときに、どの月に戻るかを決める支払日
     */
    private String backUrl(ListFilter filter, LocalDate paidOn) {
        return filter.toListUrl(paidOn, categoryService::exists);
    }

    /** 移動先で1回だけ表示するメッセージを付けて、移動させる。URLに残さず、再読み込みでは表示しないよう、フラッシュ属性で渡す。 */
    private static String redirect(
            String url, String messageKey, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("messageKey", messageKey);
        return "redirect:" + url;
    }
}
