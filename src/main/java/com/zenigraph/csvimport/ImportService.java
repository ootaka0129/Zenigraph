package com.zenigraph.csvimport;

import com.zenigraph.category.Category;
import com.zenigraph.category.CategoryService;
import com.zenigraph.entry.EntryContent;
import com.zenigraph.entry.EntryMapper;
import com.zenigraph.entry.ManualExpense;
import com.zenigraph.source.ImportSource;
import com.zenigraph.source.SourceService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.validation.Errors;

/** CSVの取り込みの確認。読み取った明細へのカテゴリの割り当てと、登録済みの明細との重なりを調べる。 */
@Service
public class ImportService {

    private final SourceService sourceService;
    private final CategoryService categoryService;
    private final EntryMapper entryMapper;

    public ImportService(
            SourceService sourceService, CategoryService categoryService, EntryMapper entryMapper) {
        this.sourceService = sourceService;
        this.categoryService = categoryService;
        this.entryMapper = entryMapper;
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
                            category));
        }
        return new ImportReview(
                UUID.randomUUID().toString(),
                source,
                List.copyOf(rows),
                csv.excludedCount(),
                csv.excludedTotal(),
                csv.csvTotal());
    }

    /**
     * 利用日と金額が同じ手入力の支出を、明細ごとに探す。店名は、書き方が違うことが多いため比べない。
     *
     * @return 明細の番号（{@link ImportReview.Row#row}）と、重なる手入力の明細。重ならない明細の番号は含めない
     */
    public Map<Integer, List<ManualExpense>> findOverlaps(ImportReview review) {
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

    /** 確認中の明細から、手入力との重なりを調べる値を取り出す。 */
    private static DateAndAmount dateAndAmountOf(ImportReview.Row row) {
        return new DateAndAmount(row.usedOn(), row.amount());
    }

    /** 利用日と金額の組。手入力との重なりを調べるときに比べる値。 */
    private record DateAndAmount(LocalDate usedOn, int amount) {}
}
