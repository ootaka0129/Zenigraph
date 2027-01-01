package com.zenigraph.entry;

import com.zenigraph.category.Category;
import com.zenigraph.category.CategoryService;
import com.zenigraph.category.EntryType;
import com.zenigraph.common.InputText;
import java.time.YearMonth;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EntryService {

    private final EntryMapper entryMapper;
    private final CategoryService categoryService;

    public EntryService(EntryMapper entryMapper, CategoryService categoryService) {
        this.entryMapper = entryMapper;
        this.categoryService = categoryService;
    }

    /** 1か月分の明細を返す。{@code categoryId} が null なら、すべてのカテゴリとする。 */
    public List<Entry> findByMonth(YearMonth month, Basis basis, Long categoryId) {
        if (categoryId != null && categoryService.find(categoryId).isEmpty()) {
            throw notFound();
        }
        return entryMapper.findByPeriod(
                basis, month.atDay(1), month.plusMonths(1).atDay(1), categoryId);
    }

    public Entry get(long id) {
        return entryMapper.findById(id).orElseThrow(EntryService::notFound);
    }

    public Entry getManual(long id) {
        Entry entry = get(id);
        if (!entry.isManual()) {
            throw notFound();
        }
        return entry;
    }

    public Entry getImported(long id) {
        Entry entry = get(id);
        if (entry.isManual()) {
            throw notFound();
        }
        return entry;
    }

    public List<String> findShopNames(EntryType entryType) {
        return entryMapper.findShopNames(entryType);
    }

    /**
     * 手入力の内容を確認し、誤りを {@code errors} に加える。
     *
     * @param excludedId 編集中の明細。新しい登録では null
     * @return 備考がなく、ほかに誤りもないときに見つかった、同じ内容の明細
     */
    public List<Entry> validate(EntryForm form, Long excludedId, Errors errors) {
        if (form.getEntryType() == EntryType.EXPENSE
                && form.getPaymentMethod() == null
                && !errors.hasFieldErrors("paymentMethod")) {
            errors.rejectValue("paymentMethod", "entry.paymentMethod.required");
        }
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

    /** CSVの明細の入力内容を確認し、誤りを {@code errors} に加える。同じ明細があるかは確認しない。 */
    public void validate(ImportedEntryForm form, Errors errors) {
        validateCategory(form.getCategoryId(), EntryType.EXPENSE, errors);
        validateLongNumber("note", form.getNote(), errors);
    }

    public void create(EntryForm form) {
        entryMapper.insert(form);
    }

    @Transactional
    public void updateManual(long id, EntryForm form) {
        Entry before = getManual(id);
        requireUpdated(entryMapper.updateManual(id, form));
        if (before.entryType() == EntryType.EXPENSE && form.getEntryType() == EntryType.EXPENSE) {
            recordCategoryChange(before, form.getShopName(), form.getCategoryId());
        }
    }

    @Transactional
    public void updateImported(long id, ImportedEntryForm form) {
        Entry before = getImported(id);
        requireUpdated(entryMapper.updateImported(id, form));
        recordCategoryChange(before, before.shopName(), form.getCategoryId());
    }

    /** 手入力の明細を論理削除し、削除する前の内容を返す。 */
    public Entry deleteManual(long id) {
        Entry entry = getManual(id);
        requireUpdated(entryMapper.deleteManual(id));
        return entry;
    }

    private void validateCategory(Long categoryId, EntryType entryType, Errors errors) {
        if (errors.hasFieldErrors("categoryId")) {
            return;
        }
        boolean valid =
                categoryService
                        .find(categoryId)
                        .map(Category::entryType)
                        .filter(entryType::equals)
                        .isPresent();
        if (!valid) {
            errors.rejectValue("categoryId", "entry.categoryId.required");
        }
    }

    private static void validateLongNumber(String field, String value, Errors errors) {
        if (!errors.hasFieldErrors(field) && InputText.hasLongNumber(value)) {
            errors.rejectValue(field, "common.longNumber");
        }
    }

    private void recordCategoryChange(Entry before, String shopName, long categoryId) {
        if (before.categoryId() != categoryId && shopName != null) {
            categoryService.recordShopCategory(shopName, categoryId);
        }
    }

    /** 確認した後に別のタブで削除された場合も、対象がないものとして扱う。 */
    private static void requireUpdated(int count) {
        if (count == 0) {
            throw notFound();
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
