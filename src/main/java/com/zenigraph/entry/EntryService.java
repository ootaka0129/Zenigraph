package com.zenigraph.entry;

import com.zenigraph.category.Category;
import com.zenigraph.category.CategoryService;
import com.zenigraph.category.EntryType;
import com.zenigraph.common.InputText;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;
import org.springframework.web.server.ResponseStatusException;

/**
 * 明細の検索、入力の確認、登録、変更、削除。
 *
 * <p>対象の明細がないときは、404にする例外を投げる。削除済みの明細や、手入力とCSVの種類が違う明細も、その操作の対象にできないため、ないものとして同じ扱いにする。
 */
@Service
public class EntryService {

    private final EntryMapper entryMapper;
    private final CategoryService categoryService;

    public EntryService(EntryMapper entryMapper, CategoryService categoryService) {
        this.entryMapper = entryMapper;
        this.categoryService = categoryService;
    }

    /**
     * 1か月分の明細を、利用日の新しい順に返す。
     *
     * @param categoryId null なら、すべてのカテゴリとする
     * @return なければ空の一覧
     * @throws ResponseStatusException カテゴリが存在しないとき（404）
     */
    public List<Entry> findByMonth(YearMonth month, Basis basis, Long categoryId) {
        if (categoryId != null && !categoryService.exists(categoryId)) {
            throw notFound();
        }
        return entryMapper.findByPeriod(
                basis, month.atDay(1), month.plusMonths(1).atDay(1), categoryId);
    }

    /**
     * 有効な明細を返す。
     *
     * @throws ResponseStatusException 存在しないか、削除済みのとき（404）
     */
    public Entry get(long id) {
        return entryMapper.findById(id).orElseThrow(EntryService::notFound);
    }

    /**
     * 手入力の有効な明細を返す。
     *
     * @throws ResponseStatusException 存在しないか、削除済みか、CSVの明細のとき（404）
     */
    public Entry getManual(long id) {
        return getMatching(id, Entry::isManual);
    }

    /**
     * CSVから取り込んだ有効な明細を返す。
     *
     * @throws ResponseStatusException 存在しないか、削除済みか、手入力の明細のとき（404）
     */
    public Entry getImported(long id) {
        return getMatching(id, Predicate.not(Entry::isManual));
    }

    /**
     * 店名の候補を、最後に使った日の新しい順に返す。
     *
     * @return なければ空の一覧
     */
    public List<String> findShopNames(EntryType entryType) {
        return entryMapper.findShopNames(entryType);
    }

    /**
     * 手入力の内容のうち、複数の項目やデータベースを使う確認をし、誤りを {@code errors} に加える。
     *
     * <p>1項目に出す理由を1つにするため、すでに誤りのある項目は確認しない。区分が誤りなら、どの区分のカテゴリが正しいか決まらないため、カテゴリも確認しない。
     *
     * <p>同じ内容の明細は、ほかに誤りがなく、備考もないときだけ調べる。備考が書かれていれば、別の明細として登録できる決まりのため。
     *
     * @param excludedId 編集中の明細。自身を同じ明細とみなさないために使う。新しい登録では null
     * @return 見つかった、同じ内容の明細。なければ空の一覧
     */
    public List<Entry> validate(EntryForm form, Long excludedId, Errors errors) {
        validatePaymentMethod(form, errors);
        if (!errors.hasFieldErrors("entryType")) {
            validateCategory(form.getCategoryId(), form.getEntryType(), errors);
        }
        validateLongNumber("shopName", form.getShopName(), errors);
        validateLongNumber("note", form.getNote(), errors);

        if (errors.hasErrors() || form.getNote() != null) {
            return List.of();
        }
        return entryMapper.findSame(form, excludedId);
    }

    /** CSVの明細の入力内容を確認し、誤りを {@code errors} に加える。同じ明細の警告は手入力だけの決まりのため、確認しない。 */
    public void validate(ImportedEntryForm form, Errors errors) {
        validateCategory(form.getCategoryId(), EntryType.EXPENSE, errors);
        validateLongNumber("note", form.getNote(), errors);
    }

    /** 確認の済んだ手入力の明細を登録する。店名とカテゴリの組み合わせは、カテゴリを変更したときだけ記録する決まりのため、ここでは記録しない。 */
    public void create(EntryForm form) {
        entryMapper.insert(form);
    }

    /**
     * 手入力の明細を変更し、支出のカテゴリを変えた場合は、店名とカテゴリの組み合わせも記録する。
     *
     * <p>記録に失敗したら明細の変更も取り消し、片方だけが残らないようにするため、1つのトランザクションにする。
     *
     * @throws ResponseStatusException 手入力の有効な明細がないとき（404）
     */
    @Transactional
    public void updateManual(long id, EntryForm form) {
        Entry before = getManual(id);
        requireUpdated(entryMapper.updateManual(id, form));

        boolean staysExpense =
                before.entryType() == EntryType.EXPENSE && form.getEntryType() == EntryType.EXPENSE;
        if (staysExpense) {
            recordCategoryChange(before, form.getShopName(), form.getCategoryId());
        }
    }

    /**
     * CSVの明細のカテゴリと備考を変更し、カテゴリを変えた場合は、店名とカテゴリの組み合わせも記録する。
     *
     * <p>1つのトランザクションにする理由は、{@link #updateManual} と同じ。
     *
     * @throws ResponseStatusException CSVの有効な明細がないとき（404）
     */
    @Transactional
    public void updateImported(long id, ImportedEntryForm form) {
        Entry before = getImported(id);
        requireUpdated(entryMapper.updateImported(id, form));
        recordCategoryChange(before, before.shopName(), form.getCategoryId());
    }

    /**
     * 手入力の明細を論理削除する。
     *
     * @return 削除する前の内容。戻り先の一覧を決めるために使う
     * @throws ResponseStatusException 手入力の有効な明細がないとき（404）
     */
    public Entry deleteManual(long id) {
        Entry entry = getManual(id);
        requireUpdated(entryMapper.deleteManual(id));
        return entry;
    }

    /**
     * 有効な明細のうち、条件に合うものだけを返す。
     *
     * @throws ResponseStatusException 明細がないか、条件に合わないとき（404）
     */
    private Entry getMatching(long id, Predicate<Entry> condition) {
        Entry entry = get(id);
        if (!condition.test(entry)) {
            throw notFound();
        }
        return entry;
    }

    /** 支出に支払方法があることを確認する。変換の誤りがすでにあれば、重ねて加えない。 */
    private static void validatePaymentMethod(EntryForm form, Errors errors) {
        if (form.getEntryType() != EntryType.EXPENSE || errors.hasFieldErrors("paymentMethod")) {
            return;
        }
        if (form.getPaymentMethod() == null) {
            errors.rejectValue("paymentMethod", "entry.paymentMethod.required");
        }
    }

    /** カテゴリが存在し、区分も合っていることを確認する。必須などの誤りがすでにあれば、重ねて加えない。 */
    private void validateCategory(Long categoryId, EntryType entryType, Errors errors) {
        if (errors.hasFieldErrors("categoryId")) {
            return;
        }
        Optional<Category> category = categoryService.find(categoryId);
        if (category.isEmpty() || category.get().entryType() != entryType) {
            errors.rejectValue("categoryId", "entry.categoryId.required");
        }
    }

    /** カード番号のような長い数字がないことを確認する。文字数などの誤りがすでにあれば、重ねて加えない。 */
    private static void validateLongNumber(String field, String value, Errors errors) {
        if (!errors.hasFieldErrors(field) && InputText.hasLongNumber(value)) {
            errors.rejectValue(field, "common.longNumber");
        }
    }

    /**
     * カテゴリが変わり、店名もあるときだけ、店名とカテゴリの組み合わせを記録する。次のCSVの取り込みで、同じ店名の明細に割り当てるために使う。
     *
     * @param before 変更する前の明細
     * @param shopName 変更した後の店名。なければ null
     * @param categoryId 変更した後のカテゴリ
     */
    private void recordCategoryChange(Entry before, String shopName, long categoryId) {
        if (before.categoryId() != categoryId && shopName != null) {
            categoryService.recordShopCategory(shopName, categoryId);
        }
    }

    /** 更新した件数が0件なら404にする。明細を取得した後に、別のタブで削除された場合に起こる。 */
    private static void requireUpdated(int count) {
        if (count == 0) {
            throw notFound();
        }
    }

    /** 404にする例外を作る。 */
    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
