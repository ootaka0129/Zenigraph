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

@Controller
public class EntryController {

    /** bigint に入らない桁数と、数字以外は、404にする */
    private static final String ENTRY_URL = "/entries/{id:\\d{1,18}}";

    private final EntryService entryService;
    private final CategoryService categoryService;
    private final Clock clock;

    public EntryController(
            EntryService entryService, CategoryService categoryService, Clock clock) {
        this.entryService = entryService;
        this.categoryService = categoryService;
        this.clock = clock;
    }

    /** 収入では支払方法を無視する。変換できない値でも誤りにしないよう、変換の前に除く。 */
    @InitBinder("entryForm")
    void ignorePaymentMethodOfIncome(WebDataBinder binder, HttpServletRequest request) {
        if (EntryType.INCOME.name().equals(request.getParameter("entryType"))) {
            binder.setDisallowedFields("paymentMethod");
        }
    }

    @GetMapping("/entries")
    public String list(
            @RequestParam(required = false) YearMonth month,
            @RequestParam(defaultValue = "PAID") Basis basis,
            @RequestParam(required = false) Long categoryId,
            Model model) {
        YearMonth shown = month == null ? YearMonth.now(clock) : month;
        model.addAttribute("entries", entryService.findByMonth(shown, basis, categoryId));
        model.addAttribute("month", shown);
        model.addAttribute("minMonth", Months.MIN);
        model.addAttribute("maxMonth", Months.MAX);
        model.addAttribute("basis", basis);
        model.addAttribute("bases", Basis.values());
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("categories", categoryService.findAllByType());
        return "entries/list";
    }

    @GetMapping("/entries/new")
    public String newEntry(Model model) {
        EntryForm form = new EntryForm();
        form.setEntryType(EntryType.EXPENSE);
        form.setUsedOn(LocalDate.now(clock));
        model.addAttribute(form);
        return showNewForm(model);
    }

    @PostMapping("/entries")
    public String create(
            @Valid EntryForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {
        List<Entry> sameEntries = entryService.validate(form, null, result);
        if (result.hasErrors() || !sameEntries.isEmpty()) {
            model.addAttribute("sameEntries", sameEntries);
            return showNewForm(model);
        }
        entryService.create(form);
        redirectAttributes.addFlashAttribute("messageKey", "entry.message.created");
        return "redirect:/entries?month=" + YearMonth.from(form.getUsedOn());
    }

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

    @PostMapping(ENTRY_URL)
    public String updateManual(
            @PathVariable long id,
            @Valid EntryForm form,
            BindingResult result,
            ListFilter filter,
            Model model,
            RedirectAttributes redirectAttributes) {
        // 対象がないときに、入力の誤りではなく404を返すため、確認より先に調べる
        Entry entry = entryService.getManual(id);
        List<Entry> sameEntries = entryService.validate(form, id, result);
        if (result.hasErrors() || !sameEntries.isEmpty()) {
            model.addAttribute("sameEntries", sameEntries);
            return showManualForm(entry, filter, model);
        }
        entryService.updateManual(id, form);
        redirectAttributes.addFlashAttribute("messageKey", "entry.message.saved");
        return "redirect:" + listUrl(filter, form.getUsedOn());
    }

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
        redirectAttributes.addFlashAttribute("messageKey", "entry.message.saved");
        return "redirect:" + listUrl(filter, entry.paidOn());
    }

    @PostMapping(ENTRY_URL + "/delete")
    public String delete(
            @PathVariable long id, ListFilter filter, RedirectAttributes redirectAttributes) {
        Entry entry = entryService.deleteManual(id);
        redirectAttributes.addFlashAttribute("messageKey", "entry.message.deleted");
        return "redirect:" + listUrl(filter, entry.paidOn());
    }

    private String showNewForm(Model model) {
        model.addAttribute("action", "/entries");
        model.addAttribute("backUrl", "/entries");
        return showForm(model);
    }

    private String showManualForm(Entry entry, ListFilter filter, Model model) {
        model.addAttribute("entry", entry);
        model.addAttribute("action", "/entries/" + entry.id());
        model.addAttribute("backUrl", listUrl(filter, entry.paidOn()));
        return showForm(model);
    }

    private String showForm(Model model) {
        model.addAttribute("entryTypes", EntryType.values());
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("minDate", Months.MIN.atDay(1));
        model.addAttribute("maxDate", Months.MAX.atEndOfMonth());
        model.addAttribute("categories", categoryService.findAllByType());
        return "entries/form";
    }

    private String showImportedForm(Entry entry, ListFilter filter, Model model) {
        model.addAttribute("entry", entry);
        model.addAttribute("backUrl", listUrl(filter, entry.paidOn()));
        model.addAttribute("categories", categoryService.findAllByType().get(EntryType.EXPENSE));
        return "entries/imported-form";
    }

    private String listUrl(ListFilter filter, LocalDate paidOn) {
        return filter.toListUrl(paidOn, id -> categoryService.find(id).isPresent());
    }
}
