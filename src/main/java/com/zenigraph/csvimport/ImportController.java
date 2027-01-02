package com.zenigraph.csvimport;

import com.zenigraph.csvimport.CsvResult.UnreadableRow;
import com.zenigraph.source.ImportSource;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** CSVを選ぶ画面と、取り込む内容の確認画面。確認中の内容をセッションに出し入れし、表示する画面と移動先を決める。 */
@Controller
@RequestMapping(ImportController.BASE_URL)
@RequiredArgsConstructor
public class ImportController {

    /** 取り込みのURLに共通の部分 */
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

    /**
     * 確認画面を表示する。確認番号がセッションの内容と違えば、選ぶ画面に移動して案内する。
     *
     * @param token 確認番号。送られなければ null とし、違うものとして扱う
     */
    @GetMapping(CONFIRM_PATH)
    public String confirm(
            @RequestParam(required = false) String token,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes) {
        Optional<ImportReview> found = findReview(session, token);
        if (found.isEmpty()) {
            redirectAttributes.addFlashAttribute("reviewNotFound", true);
            return "redirect:" + BASE_URL + NEW_PATH;
        }
        ImportReview review = found.get();
        model.addAttribute("review", review);
        model.addAttribute("paymentMonth", review.initialPaymentMonth());
        model.addAttribute("overlaps", importService.findOverlaps(review));
        model.addAttribute("sameImportedCount", importService.countSameImported(review));
        return "imports/confirm";
    }

    /** 確認中の内容を破棄し、選ぶ画面に移動する。確認番号が違えば、別のタブで確認中の内容のため、破棄しない。 */
    @PostMapping(CONFIRM_PATH + "/discard")
    public String discard(@RequestParam(required = false) String token, HttpSession session) {
        if (findReview(session, token).isPresent()) {
            session.removeAttribute(REVIEW_ATTRIBUTE);
        }
        return "redirect:" + BASE_URL + NEW_PATH;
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
