package com.zenigraph.csvimport;

import com.zenigraph.common.Months;
import com.zenigraph.common.PageUrl;
import com.zenigraph.csvimport.CsvResult.UnreadableRow;
import com.zenigraph.source.ImportSource;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 取り込みの履歴と取り消し、CSVを選ぶ画面、取り込む内容の確認画面と登録。確認中の内容をセッションに出し入れし、表示する画面と移動先を決める。 */
@Controller
@RequestMapping(ImportController.BASE_URL)
@RequiredArgsConstructor
public class ImportController {

    /** 取り込みのURLに共通の部分。履歴の画面と、登録の送り先も同じ */
    static final String BASE_URL = "/imports";

    /** CSVを選ぶ画面のURLの続き */
    private static final String NEW_PATH = "/new";

    /** 確認画面のURLの続き。CSVの送り先も同じ */
    private static final String CONFIRM_PATH = "/confirm";

    /** 確認中の内容（{@link ImportReview}）を、セッションに置くときの名前 */
    private static final String REVIEW_ATTRIBUTE = "importReview";

    /** 画面に表示する、読み取れない行の数の上限。残りは行数だけを示す */
    private static final int SHOWN_UNREADABLE_ROWS = 20;

    private final ImportService importService;

    /**
     * 空の入力内容を、画面の処理より先に用意する。
     *
     * <p>用意しておかないと、Springが入力内容を作る途中で要求の値を調べ、CSVが大きすぎるときに、{@link #showTooLarge}
     * で受け取れない、Tomcatの例外になる。
     */
    @ModelAttribute
    UploadForm uploadForm() {
        return new UploadForm();
    }

    /** 取り込みの履歴を表示する。 */
    @GetMapping
    public String list(Model model) {
        model.addAttribute("histories", importService.findHistories());
        return "imports/list";
    }

    /** 取り込みを、含まれる明細と一緒に取り消し、履歴に移動する。取り込みが存在しないか、取り消し済みなら404にする。 */
    @PostMapping(PageUrl.ID + "/cancel")
    public String cancel(@PathVariable long id, RedirectAttributes redirectAttributes) {
        importService.cancel(id);
        return PageUrl.redirectWithMessage(BASE_URL, "import.message.canceled", redirectAttributes);
    }

    /** 取り込み元とCSVを選ぶ画面を表示する。 */
    @GetMapping(NEW_PATH)
    public String newImport(Model model) {
        return showNewForm(model);
    }

    /**
     * CSVを読み取り、確認画面に移動する。取り込めなければ、理由を付けて、選ぶ画面を表示し直す。
     *
     * <p>取り込めなかったときは、確認中だった前の内容をセッションに残す。
     */
    @PostMapping(CONFIRM_PATH)
    public String read(
            @Valid UploadForm form, BindingResult result, HttpSession session, Model model)
            throws IOException {
        Optional<ImportSource> source = importService.findImportableSource(form, result);
        if (source.isEmpty() || result.hasErrors()) {
            return showNewForm(model);
        }
        CsvResult csv = importService.read(form.getFile().getBytes(), source.get());
        if (!csv.isReadable()) {
            return showUnreadable(csv, model);
        }
        ImportReview review = importService.createReview(source.get(), csv);
        session.setAttribute(REVIEW_ATTRIBUTE, review);
        return "redirect:" + BASE_URL + CONFIRM_PATH + "?token=" + review.token();
    }

    /**
     * CSVが大きすぎるときに、理由を付けて、選ぶ画面を表示し直す。
     *
     * <p>要求の全体を受け取れないため、選ばれていた取り込み元も分からず、選び直しになる。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String showTooLarge(Model model) {
        BindingResult result = new BeanPropertyBindingResult(new UploadForm(), "uploadForm");
        result.rejectValue("file", "import.file.tooLarge");
        model.addAllAttributes(result.getModel());
        return showNewForm(model);
    }

    /** 確認画面を、支払月の初期値を入れた状態で表示する。確認番号がセッションの内容と違えば、選ぶ画面に移動して案内する。 */
    @GetMapping(CONFIRM_PATH)
    public String confirm(
            ImportForm form,
            BindingResult result,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes) {
        Optional<ImportReview> found = findReview(session, form.getToken());
        if (found.isEmpty()) {
            return redirectToNewForm(redirectAttributes);
        }
        ImportReview review = found.get();
        form.setPaymentMonth(review.initialPaymentMonth());
        importService.validatePaymentMonth(form, review, result);
        return showConfirm(review, importService.createInitialPlan(review), model);
    }

    /**
     * 確認した内容を登録し、取り込みの履歴に移動する。誤りか、手入力の明細との重なりの変化があれば、登録せずに、選んだ内容を残して確認画面を表示し直す。
     *
     * <p>同じ内容が続けて届いても1回だけ登録するよう、確認番号を調べてから内容を破棄するまでを、1件ずつ処理する。{@code synchronized}
     * は、トランザクションの外側になるここに付ける。内側では、登録が確定する前に次の要求が進んでしまうため。
     *
     * @param parameters 送られたすべての値。同じ名前の項目は、ここから取り出す。{@link ImportForm}
     *     への自動の変換では、1件だけの「a,b」が「a」と「b」に分かれ、正しくない形式に気づけないため
     */
    @PostMapping
    public synchronized String register(
            ImportForm form,
            BindingResult result,
            @RequestParam MultiValueMap<String, String> parameters,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes) {
        Optional<ImportReview> found = findReview(session, form.getToken());
        if (found.isEmpty()) {
            return redirectToNewForm(redirectAttributes);
        }
        ImportReview review = found.get();
        form.setCategoryChanges(parameters.getOrDefault("category", List.of()));
        form.setShownOverlaps(parameters.getOrDefault("overlap", List.of()));
        form.setIncludedRows(parameters.getOrDefault("include", List.of()));
        ImportSelection selection = parseSelection(form, review);

        importService.validate(form, review, selection, result);
        OptionalInt registeredCount = registerIfValid(form, review, selection, result);
        if (registeredCount.isEmpty()) {
            return showConfirm(review, importService.createPlan(review, selection), model);
        }
        discardReview(session, review.token());
        return PageUrl.redirectWithMessage(
                BASE_URL,
                "import.message.registered",
                registeredCount.getAsInt(),
                redirectAttributes);
    }

    /** 確認中の内容を破棄し、選ぶ画面に移動する。確認番号が違えば、別のタブで確認中の内容のため、破棄しない。 */
    @PostMapping(CONFIRM_PATH + "/discard")
    public String discard(@RequestParam(required = false) String token, HttpSession session) {
        discardReview(session, token);
        return "redirect:" + BASE_URL + NEW_PATH;
    }

    /**
     * 確認番号が同じときだけ、確認中の内容をセッションから破棄する。
     *
     * <p>登録している間に、別のタブで新しいCSVを読み取ると、内容が入れ替わっているため、登録の後でも確かめる。
     */
    private static void discardReview(HttpSession session, String token) {
        if (findReview(session, token).isPresent()) {
            session.removeAttribute(REVIEW_ATTRIBUTE);
        }
    }

    /** 確認中の内容が見つからないことを案内するために、選ぶ画面に移動する。 */
    private static String redirectToNewForm(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("reviewNotFound", true);
        return "redirect:" + BASE_URL + NEW_PATH;
    }

    /**
     * 確認画面から送られた選択を読み取る。
     *
     * @throws ResponseStatusException 画面の操作では送られない値があるとき（400）
     */
    private ImportSelection parseSelection(ImportForm form, ImportReview review) {
        try {
            return importService.parseSelection(form, review);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, null, e);
        }
    }

    /**
     * 誤りがなければ登録する。
     *
     * <p>アプリを2つ起動した場合などは、確認と登録の間に同じ月が登録され、一意制約の違反になる。その場合も、確認で見つけたときと同じ誤りにする。
     *
     * @return 登録した明細の件数。登録しなかったときは空
     */
    private OptionalInt registerIfValid(
            ImportForm form, ImportReview review, ImportSelection selection, BindingResult result) {
        if (result.hasErrors()) {
            return OptionalInt.empty();
        }
        try {
            return importService.register(review, selection, form.getPaymentMonth());
        } catch (DuplicateKeyException e) {
            importService.rejectImportedMonth(form, result);
            return OptionalInt.empty();
        }
    }

    /**
     * セッションから、確認番号が同じ、確認中の内容を探す。
     *
     * @return 時間切れなどで内容がないか、確認番号が違えば空
     */
    private static Optional<ImportReview> findReview(HttpSession session, String token) {
        ImportReview review = (ImportReview) session.getAttribute(REVIEW_ATTRIBUTE);
        return Optional.ofNullable(review).filter(found -> found.token().equals(token));
    }

    /** 確認画面を表示する。 */
    private String showConfirm(ImportReview review, ImportPlan plan, Model model) {
        model.addAttribute("review", review);
        model.addAttribute("plan", plan);
        model.addAttribute("minMonth", Months.MIN);
        model.addAttribute("maxMonth", Months.MAX);
        model.addAttribute("importedMonths", importService.findImportedMonths(review.source()));
        model.addAttribute("sameImportedCount", importService.countSameImported(review));
        model.addAttribute("categories", importService.findCategories());
        model.addAttribute("uncategorized", importService.getUncategorized());
        return "imports/confirm";
    }

    /** CSVを読み取れない理由を付けて、選ぶ画面を表示し直す。 */
    private String showUnreadable(CsvResult csv, Model model) {
        List<UnreadableRow> rows = csv.unreadableRows();
        List<UnreadableRow> shownRows = rows.stream().limit(SHOWN_UNREADABLE_ROWS).toList();
        model.addAttribute("failure", csv.failure());
        model.addAttribute("unreadableRows", shownRows);
        model.addAttribute("unreadableCount", rows.size());
        model.addAttribute("omittedCount", rows.size() - shownRows.size());
        return showNewForm(model);
    }

    /** 取り込み元の選択肢を付けて、選ぶ画面を表示する。 */
    private String showNewForm(Model model) {
        model.addAttribute("sources", importService.findSources());
        return "imports/new";
    }
}
