package com.zenigraph.source;

import com.zenigraph.common.InputText;
import com.zenigraph.common.NotFound;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;
import org.springframework.web.server.ResponseStatusException;

/** 取り込み元の検索、入力の確認、登録、変更。除外条件は、いつも取り込み元と一緒に保存する。 */
@Service
public class SourceService {

    private final SourceMapper sourceMapper;

    public SourceService(SourceMapper sourceMapper) {
        this.sourceMapper = sourceMapper;
    }

    /**
     * すべての取り込み元を、登録した順に返す。
     *
     * @return なければ空の一覧
     */
    public List<ImportSource> findAll() {
        return sourceMapper.findAll();
    }

    /**
     * 取り込み元を1件探す。見つからないことを、404ではなく入力の誤りとして扱う場合に使う。
     *
     * @return 存在しなければ空
     */
    public Optional<ImportSource> find(long id) {
        return sourceMapper.findById(id);
    }

    /**
     * 取り込み元を1件返す。
     *
     * @throws ResponseStatusException 存在しないとき（404）
     */
    public ImportSource get(long id) {
        return find(id).orElseThrow(NotFound::exception);
    }

    /**
     * 取り込み元の除外条件を、入力した順に返す。
     *
     * @return なければ空の一覧
     */
    public List<String> findKeywords(long sourceId) {
        return sourceMapper.findKeywords(sourceId);
    }

    /**
     * 入力内容のうち、複数の項目やデータベースを使う確認をし、誤りを {@code errors} に加える。
     *
     * <p>設定する項目が多いため、途中で止めずにすべて確認し、誤りを1回で知らせる。ただし、1項目に出す理由を1つにするため、すでに誤りのある項目は確認しない。
     *
     * @param editingId 編集中の取り込み元。自身の名前を重複とみなさないために使う。新しい登録では null
     */
    public void validate(SourceForm form, Long editingId, Errors errors) {
        InputText.rejectLongNumber("name", form.getName(), errors);
        validateUniqueName(form.getName(), editingId, errors);
        validateColumns(form, errors);
        validateClosing(form, errors);
        validateKeywords(form.getKeywords(), errors);
    }

    /** 名前の重複を、誤りとして {@code errors} に加える。確認と保存の間に、別のタブで同じ名前が登録されたときにも使う。 */
    public void rejectDuplicatedName(Errors errors) {
        errors.rejectValue("name", "source.name.duplicated");
    }

    /**
     * 確認の済んだ取り込み元と除外条件を登録する。片方だけが残らないよう、1つのトランザクションにする。
     *
     * @throws org.springframework.dao.DuplicateKeyException 確認の後に、同じ名前が登録されていたとき
     */
    @Transactional
    public void create(SourceForm form) {
        long id = sourceMapper.insert(form);
        insertKeywords(id, form.getKeywords());
    }

    /**
     * 取り込み元を変更し、除外条件をすべて入れ替える。取り込み済みの明細は変えない。
     *
     * <p>除外条件を1件ずつ比べて更新しないのは、件数が少なく、ほかのテーブルから参照されないため。1つのトランザクションにする理由は、{@link #create} と同じ。
     *
     * @throws ResponseStatusException 取り込み元が存在しないとき（404）
     * @throws org.springframework.dao.DuplicateKeyException 確認の後に、同じ名前が登録されていたとき
     */
    @Transactional
    public void update(long id, SourceForm form) {
        NotFound.throwIfNoneUpdated(sourceMapper.update(id, form));
        sourceMapper.deleteKeywords(id);
        insertKeywords(id, form.getKeywords());
    }

    /** 同じ名前の取り込み元がないことを確認する。 */
    private void validateUniqueName(String name, Long editingId, Errors errors) {
        if (!errors.hasFieldErrors("name") && sourceMapper.existsByName(name, editingId)) {
            rejectDuplicatedName(errors);
        }
    }

    /**
     * 日付、店名、金額の列の番号が、どれも違うことを確認する。画面に並ぶ順に見て、先に出た番号と重なる項目を誤りとする。
     *
     * <p>3つとも正しい番号のときだけ確認する。番号が正しくない間は、どれと重なるかが決まらないため。
     */
    private static void validateColumns(SourceForm form, Errors errors) {
        if (hasAnyError(errors, "dateColumn", "shopColumn", "amountColumn")) {
            return;
        }
        Set<Integer> usedColumns = new HashSet<>();
        rejectUsedColumn("dateColumn", form.getDateColumn(), usedColumns, errors);
        rejectUsedColumn("shopColumn", form.getShopColumn(), usedColumns, errors);
        rejectUsedColumn("amountColumn", form.getAmountColumn(), usedColumns, errors);
    }

    /** 列の番号が {@code usedColumns} にあれば誤りとし、なければ使った番号として加える。 */
    private static void rejectUsedColumn(
            String field, Integer column, Set<Integer> usedColumns, Errors errors) {
        boolean isNew = usedColumns.add(column);
        if (!isNew) {
            errors.rejectValue(field, "source.column.duplicated");
        }
    }

    /** 締め日があるときに、締め日、支払月、支払日がそろい、支払日が締め日より前にならないことを確認する。 */
    private static void validateClosing(SourceForm form, Errors errors) {
        boolean hasClosingDay = Boolean.TRUE.equals(form.getHasClosingDay());
        if (!hasClosingDay
                || hasAnyError(errors, "closingDay", "paymentMonthOffset", "paymentDay")) {
            return;
        }
        String emptyField = firstEmptyClosingField(form);
        if (emptyField != null) {
            errors.rejectValue(emptyField, "source.closing.required");
            return;
        }
        boolean paysInClosingMonth = form.getPaymentMonthOffset() == 0;
        if (paysInClosingMonth && form.getPaymentDay() < form.getClosingDay()) {
            errors.rejectValue("paymentDay", "source.closing.paymentTooEarly");
        }
    }

    /**
     * 締め日、支払月、支払日のうち、空の最初の項目を返す。画面で、その項目へ移動させるために使う。
     *
     * @return すべて選ばれていれば null
     */
    private static String firstEmptyClosingField(SourceForm form) {
        if (form.getClosingDay() == null) {
            return "closingDay";
        }
        if (form.getPaymentMonthOffset() == null) {
            return "paymentMonthOffset";
        }
        return form.getPaymentDay() == null ? "paymentDay" : null;
    }

    /** 除外条件の文字数を確認する。長すぎるものが何件あっても、理由は1つだけ加える。 */
    private static void validateKeywords(List<String> keywords, Errors errors) {
        boolean hasTooLong =
                keywords.stream()
                        .anyMatch(keyword -> keyword.length() > SourceForm.KEYWORD_MAX_LENGTH);
        if (hasTooLong) {
            errors.rejectValue("keywords", "source.keyword.tooLong");
        }
    }

    /** どれかの項目に、すでに誤りがあるかを調べる。 */
    private static boolean hasAnyError(Errors errors, String... fields) {
        return Stream.of(fields).anyMatch(errors::hasFieldErrors);
    }

    /** 除外条件を登録する。0件なら何もしない。 */
    private void insertKeywords(long sourceId, List<String> keywords) {
        if (!keywords.isEmpty()) {
            sourceMapper.insertKeywords(sourceId, keywords);
        }
    }
}
