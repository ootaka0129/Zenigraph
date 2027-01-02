package com.zenigraph.csvimport;

import com.zenigraph.category.Category;
import com.zenigraph.category.CategoryService;
import com.zenigraph.category.EntryType;
import com.zenigraph.common.NotFound;
import com.zenigraph.entry.EntryContent;
import com.zenigraph.entry.EntryMapper;
import com.zenigraph.entry.ImportedExpense;
import com.zenigraph.entry.ManualExpense;
import com.zenigraph.source.ImportSource;
import com.zenigraph.source.SourceService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;
import org.springframework.web.server.ResponseStatusException;

/** CSVの取り込みの確認、登録、履歴、取り消し。読み取った明細にカテゴリを割り当て、登録済みの明細との重なりを調べ、利用者が確認した内容を登録する。 */
@Service
@RequiredArgsConstructor
public class ImportService {

    /** 1つのSQLで登録する明細の件数。1件ずつでは遅く、すべてをまとめると、1つのSQLに渡せる値の数を超えることがある */
    private static final int INSERT_BATCH_SIZE = 500;

    private final SourceService sourceService;
    private final CategoryService categoryService;
    private final EntryMapper entryMapper;
    private final ImportMapper importMapper;
    private final Clock clock;

    /**
     * すべての取り込みを、取り込んだ日時の新しい順に返す。取り消した取り込みも含む。
     *
     * @return なければ空の一覧
     */
    public List<ImportHistory> findHistories() {
        return importMapper.findAll().stream().map(this::toHistory).toList();
    }

    /** データベースの値を、画面に表示する形に変える。取り込んだ日時は、{@code clock} の時間帯（日本時間）に直す。 */
    private ImportHistory toHistory(ImportRecord record) {
        return new ImportHistory(
                record.id(),
                record.sourceName(),
                YearMonth.from(record.paymentMonth()),
                record.entryCount(),
                record.total(),
                record.importedAt().atZoneSameInstant(clock.getZone()).toLocalDateTime(),
                record.canceledAt() != null);
    }

    /**
     * 取り込み元の一覧を、登録した順に返す。締め日がなく、まだ取り込めないものも含む。
     *
     * @return なければ空の一覧
     */
    public List<ImportSource> findSources() {
        return sourceService.findAll();
    }

    /**
     * 選ばれた取り込み元を探す。存在しないか、締め日がなければ、誤りとして {@code errors} に加える。
     *
     * @return 取り込みに使えなければ空。選ばれていない誤りがすでにあれば、重ねて加えずに空を返す
     */
    public Optional<ImportSource> findImportableSource(UploadForm form, Errors errors) {
        if (errors.hasFieldErrors("sourceId")) {
            return Optional.empty();
        }
        Optional<ImportSource> source = sourceService.find(form.getSourceId());
        if (source.isEmpty()) {
            errors.rejectValue("sourceId", "import.sourceId.required");
            return Optional.empty();
        }
        if (source.get().paymentSchedule() == null) {
            errors.rejectValue("sourceId", "import.sourceId.unsupported");
            return Optional.empty();
        }
        return source;
    }

    /** CSVを、取り込み元の設定と除外条件で読み取る。 */
    public CsvResult read(byte[] csv, ImportSource source) {
        return CsvReader.read(csv, source, sourceService.findKeywords(source.id()));
    }

    /**
     * 読み取った明細にカテゴリを割り当て、新しい確認番号を付けて、確認中の内容を作る。
     *
     * <p>カテゴリは、店名が同じ記録のものとし、記録も店名もなければ「未分類」とする。
     *
     * @param csv 読み取れた結果（{@link CsvResult#isReadable}）
     */
    public ImportReview createReview(ImportSource source, CsvResult csv) {
        Map<String, Category> categoriesByShopName = categoryService.findAllByShopName();
        Category uncategorized = categoryService.getUncategorized();
        List<ImportReview.Row> rows = new ArrayList<>();
        for (CsvResult.Detail detail : csv.details()) {
            Category category = categoriesByShopName.getOrDefault(detail.shopName(), uncategorized);
            rows.add(
                    new ImportReview.Row(
                            rows.size() + 1,
                            detail.usedOn(),
                            detail.amount(),
                            detail.shopName(),
                            category,
                            detail.isAmountMaybeSplit()));
        }
        return new ImportReview(
                UUID.randomUUID().toString(),
                source,
                List.copyOf(rows),
                csv.excludedCount(),
                csv.excludedTotal(),
                csv.csvTotal());
    }

    /** 支出のカテゴリを、表示順に返す。CSVの明細は支出だけのため、収入は含まない。 */
    public List<Category> findCategories() {
        return categoryService.findAllByType().get(EntryType.EXPENSE);
    }

    /** 分類が決まっていないカテゴリを返す。 */
    public Category getUncategorized() {
        return categoryService.getUncategorized();
    }

    /**
     * 取り込み元の、取り込み済みの支払月を、古い順に返す。取り消した取り込みは含まない。
     *
     * @return なければ空の一覧
     */
    public List<YearMonth> findImportedMonths(ImportSource source) {
        return importMapper.findActiveMonths(source.id()).stream().map(YearMonth::from).toList();
    }

    /**
     * すべての取り込み元の、どの月まで取り込んだかを、取り込み元を登録した順に返す。
     *
     * @return 取り込み元がなければ空の一覧
     */
    public List<ImportStatus> findStatuses() {
        return importMapper.findStatuses();
    }

    /** 確認中の明細のうち、同じ取り込み元から、利用日、金額、店名がすべて同じ明細を取り込み済みのものを数える。 */
    public long countSameImported(ImportReview review) {
        Set<EntryContent> imported =
                new HashSet<>(
                        entryMapper.findImportedContents(
                                review.source().id(), review.firstUsedOn(), review.lastUsedOn()));
        return review.rows().stream()
                .map(row -> new EntryContent(row.usedOn(), row.amount(), row.shopName()))
                .filter(imported::contains)
                .count();
    }

    /** 確認画面を初めて開いたときの、登録する内容を作る。重なる明細も、すべて登録することにする。 */
    public ImportPlan createInitialPlan(ImportReview review) {
        Map<Integer, List<ManualExpense>> overlaps = findOverlaps(review);
        return ImportPlan.of(review, ImportSelection.initial(overlaps), overlaps);
    }

    /** 確認画面で選ばれた内容から、登録する内容を作る。手入力の明細との重なりは調べ直し、画面に表示したものとの違いも示す。 */
    public ImportPlan createPlan(ImportReview review, ImportSelection selection) {
        return ImportPlan.of(review, selection, findOverlaps(review));
    }

    /**
     * 確認画面から送られた、カテゴリの変更と、重なる明細の選択を読み取る。
     *
     * @throws IllegalArgumentException 画面の操作では送られない値があるとき
     */
    public ImportSelection parseSelection(ImportForm form, ImportReview review) {
        Map<Long, Category> expenseCategories =
                findCategories().stream()
                        .collect(Collectors.toMap(Category::id, Function.identity()));
        return ImportSelection.parse(form, review, expenseCategories);
    }

    /**
     * 登録できる内容かを確認し、誤りを {@code errors} に加える。
     *
     * <p>手入力の明細との重なりの変化は、確認した後にも変わることがあるため、ここではなく {@link #register} で調べる。
     */
    public void validate(
            ImportForm form, ImportReview review, ImportSelection selection, Errors errors) {
        validatePaymentMonth(form, review, errors);
        if (review.isTotalMismatched()) {
            errors.reject("import.confirm.mismatched");
        }
        if (createPlan(review, selection).includedRows().isEmpty()) {
            errors.reject("import.confirm.noIncluded");
        }
    }

    /**
     * 支払月が選ばれていて、まだ取り込んでいない月かを確認し、誤りを {@code errors} に加える。変換の誤りがすでにあれば、重ねて加えない。
     *
     * <p>初期値が空欄か取り込み済みの月になることもあるため、送られたときだけでなく、確認画面を初めて開くときにも使う。
     */
    public void validatePaymentMonth(ImportForm form, ImportReview review, Errors errors) {
        if (errors.hasFieldErrors("paymentMonth")) {
            return;
        }
        YearMonth paymentMonth = form.getPaymentMonth();
        if (paymentMonth == null) {
            errors.rejectValue("paymentMonth", "import.paymentMonth.required");
        } else if (findImportedMonths(review.source()).contains(paymentMonth)) {
            rejectImportedMonth(form, errors);
        }
    }

    /** 選ばれた支払月が取り込み済みであることを、誤りとして {@code errors} に加える。 */
    public void rejectImportedMonth(ImportForm form, Errors errors) {
        YearMonth month = form.getPaymentMonth();
        // 数のまま渡すと、年が「2,030」と表示される
        String[] yearAndMonth = {
            String.valueOf(month.getYear()), String.valueOf(month.getMonthValue())
        };
        errors.rejectValue("paymentMonth", "import.paymentMonth.imported", yearAndMonth, null);
    }

    /**
     * 確認の済んだ内容を登録する。取り込み、明細、変更した店名とカテゴリの記録を、1つのトランザクションにまとめ、一部だけが残らないようにする。
     *
     * @return 登録した明細の件数。手入力の明細との重なりが、画面に表示したものから変わっていれば、登録せずに空を返す
     * @throws DuplicateKeyException 確認した後に、同じ取り込み元の同じ支払月が登録されたとき
     */
    @Transactional
    public OptionalInt register(
            ImportReview review, ImportSelection selection, YearMonth paymentMonth) {
        ImportPlan plan = createPlan(review, selection);
        if (!plan.countChanges().isEmpty()) {
            return OptionalInt.empty();
        }
        List<ImportPlan.Row> includedRows = plan.includedRows();
        long importId = importMapper.insert(review.source().id(), paymentMonth.atDay(1));
        LocalDate paidOn = review.source().paymentSchedule().paymentDateIn(paymentMonth);
        insertEntries(importId, paidOn, includedRows);
        recordShopCategories(selection, includedRows);
        return OptionalInt.of(includedRows.size());
    }

    /**
     * 取り込みを、含まれる明細と一緒に取り消す。片方だけが残らないよう、1つのトランザクションにまとめる。店名とカテゴリの記録は、次の取り込みで使うため残す。
     *
     * @throws ResponseStatusException 取り込みが存在しないか、取り消し済みのとき（404）
     */
    @Transactional
    public void cancel(long id) {
        NotFound.throwIfNoneUpdated(importMapper.cancel(id));
        entryMapper.deleteImported(id);
    }

    /** 明細を、{@link #INSERT_BATCH_SIZE} 件ずつまとめて登録する。 */
    private void insertEntries(long importId, LocalDate paidOn, List<ImportPlan.Row> rows) {
        List<ImportedExpense> expenses =
                rows.stream().map(ImportService::toImportedExpense).toList();
        for (int from = 0; from < expenses.size(); from += INSERT_BATCH_SIZE) {
            int to = Math.min(from + INSERT_BATCH_SIZE, expenses.size());
            entryMapper.insertImported(importId, paidOn, expenses.subList(from, to));
        }
    }

    /** 確認画面の明細1件を、登録する形に変える。 */
    private static ImportedExpense toImportedExpense(ImportPlan.Row row) {
        ImportReview.Row detail = row.detail();
        return new ImportedExpense(
                detail.usedOn(), detail.amount(), detail.shopName(), row.category().id());
    }

    /** 利用者がカテゴリを変更した店名のうち、明細を1件以上登録するものだけを、次の取り込みのために記録する。 */
    private void recordShopCategories(ImportSelection selection, List<ImportPlan.Row> rows) {
        Set<String> registeredShopNames =
                rows.stream().map(row -> row.detail().shopName()).collect(Collectors.toSet());
        selection
                .categoriesByShopName()
                .forEach((shopName, category) -> {
                    if (registeredShopNames.contains(shopName)) {
                        categoryService.recordShopCategory(shopName, category.id());
                    }
                });
    }

    /**
     * 利用日と金額が同じ手入力の支出を、明細ごとに探す。店名は、書き方が違うことが多いため比べない。
     *
     * @return 明細の番号（{@link ImportReview.Row#row}）と、重なる手入力の明細。重ならない明細の番号は含めない
     */
    private Map<Integer, List<ManualExpense>> findOverlaps(ImportReview review) {
        Map<DateAndAmount, List<ManualExpense>> manualExpenses =
                entryMapper.findManualExpenses(review.firstUsedOn(), review.lastUsedOn()).stream()
                        .collect(
                                Collectors.groupingBy(manual ->
                                        new DateAndAmount(manual.usedOn(), manual.amount())));
        return review.rows().stream()
                .filter(row -> manualExpenses.containsKey(dateAndAmountOf(row)))
                .collect(
                        Collectors.toMap(
                                ImportReview.Row::row,
                                row -> manualExpenses.get(dateAndAmountOf(row))));
    }

    /** 確認中の明細から、手入力との重なりを調べる値を取り出す。 */
    private static DateAndAmount dateAndAmountOf(ImportReview.Row row) {
        return new DateAndAmount(row.usedOn(), row.amount());
    }

    /** 利用日と金額の組。手入力との重なりを調べるときに比べる値。 */
    private record DateAndAmount(LocalDate usedOn, int amount) {}
}
