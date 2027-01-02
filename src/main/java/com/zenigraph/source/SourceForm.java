package com.zenigraph.source;

import com.zenigraph.common.InputText;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import lombok.Setter;

/**
 * 取り込み元の設定の入力内容。
 *
 * <p>項目に初期値を持たせず、有無の項目も {@code boolean} ではなく {@code Boolean} とする。値が送られなかったときに、誤りにならず {@code false}
 * などで保存されるのを防ぐため。新しい登録の画面の初期値は、{@link #forNewSource} で入れる。
 */
@Getter
@Setter
public class SourceForm {

    /** 名前の文字数の上限。画面の {@code maxlength} とメッセージの文字数も、同じ値にする */
    static final int NAME_MAX_LENGTH = 50;

    /** 除外条件1件の文字数の上限。画面の {@code maxlength} とメッセージの文字数も、同じ値にする */
    static final int KEYWORD_MAX_LENGTH = 100;

    private static final String UTF_8 = "UTF-8";
    private static final String SHIFT_JIS = "Shift_JIS";

    /** 選べる文字コード。画面に表示する順 */
    static final List<String> CHARSETS = List.of(UTF_8, SHIFT_JIS);

    /** 締め日と支払日の最大。31は月末を表す。画面の選択肢も、同じ値までにする */
    private static final int LAST_DAY = 31;

    /** 支払月を、締め日の月から何か月後まで選べるか。画面の選択肢も、同じ値までにする */
    private static final int MAX_MONTH_OFFSET = 12;

    @NotNull(message = "{source.name.required}")
    @Size(max = NAME_MAX_LENGTH, message = "{source.name.tooLong}")
    private String name;

    @NotNull(message = "{source.charset.required}")
    @Pattern(regexp = UTF_8 + "|" + SHIFT_JIS, message = "{source.charset.required}")
    private String charset;

    @NotNull(message = "{source.rows.invalid}")
    @Min(value = 0, message = "{source.rows.invalid}")
    private Integer skipHeadRows;

    @NotNull(message = "{source.hasHeaderRow.required}")
    private Boolean hasHeaderRow;

    @NotNull(message = "{source.rows.invalid}")
    @Min(value = 0, message = "{source.rows.invalid}")
    private Integer skipTailRows;

    @NotNull(message = "{source.hasTotalRow.required}")
    private Boolean hasTotalRow;

    @NotNull(message = "{source.column.invalid}")
    @Min(value = 1, message = "{source.column.invalid}")
    private Integer dateColumn;

    @NotNull(message = "{source.column.invalid}")
    @Min(value = 1, message = "{source.column.invalid}")
    private Integer amountColumn;

    @NotNull(message = "{source.column.invalid}")
    @Min(value = 1, message = "{source.column.invalid}")
    private Integer shopColumn;

    @NotNull(message = "{source.expenseSign.required}")
    private ExpenseSign expenseSign;

    @NotNull(message = "{source.hasClosingDay.required}")
    private Boolean hasClosingDay;

    // 締め日がないときは空でよいため、下の3つの必須の確認は SourceService で行う
    @Min(value = 1, message = "{source.closing.required}")
    @Max(value = LAST_DAY, message = "{source.closing.required}")
    private Integer closingDay;

    @Min(value = 0, message = "{source.closing.required}")
    @Max(value = MAX_MONTH_OFFSET, message = "{source.closing.required}")
    private Integer paymentMonthOffset;

    @Min(value = 1, message = "{source.closing.required}")
    @Max(value = LAST_DAY, message = "{source.closing.required}")
    private Integer paymentDay;

    /** 除外条件。入力した順に並べ、なければ空の一覧とする */
    private List<String> keywords = List.of();

    /** 新しい登録の画面の、初めの状態を作る。締め日と支払日は、打ち間違いに気づけるよう、初期値を入れずに選んでもらう。 */
    public static SourceForm forNewSource() {
        SourceForm form = new SourceForm();
        form.setCharset(UTF_8);
        form.setSkipHeadRows(0);
        form.setHasHeaderRow(true);
        form.setSkipTailRows(0);
        form.setHasTotalRow(false);
        form.setExpenseSign(ExpenseSign.PLUS);
        form.setHasClosingDay(true);
        return form;
    }

    /** 登録済みの設定を入れた、編集画面の初めの状態を作る。 */
    public static SourceForm from(ImportSource source, List<String> keywords) {
        SourceForm form = new SourceForm();
        form.setName(source.name());
        form.setCharset(source.charset());
        form.setSkipHeadRows(source.skipHeadRows());
        form.setHasHeaderRow(source.hasHeaderRow());
        form.setSkipTailRows(source.skipTailRows());
        form.setHasTotalRow(source.hasTotalRow());
        form.setDateColumn(source.dateColumn());
        form.setAmountColumn(source.amountColumn());
        form.setShopColumn(source.shopColumn());
        form.setExpenseSign(source.expenseSign());
        form.setPaymentSchedule(source.paymentSchedule());
        form.setKeywords(keywords);
        return form;
    }

    /** 締め日の有無と、締め日、支払月、支払日をまとめて入れる。null なら、締め日なしとする。 */
    private void setPaymentSchedule(PaymentSchedule schedule) {
        hasClosingDay = schedule != null;
        if (schedule != null) {
            closingDay = schedule.closingDay();
            paymentMonthOffset = schedule.paymentMonthOffset();
            paymentDay = schedule.paymentDay();
        }
    }

    /** 前後の空白を除いて保持する。空なら null とする。文字数と重複の確認を、保存する形で行うため、受け取った時点で除く。 */
    public void setName(String name) {
        this.name = InputText.trimToNull(name);
    }

    /** 締め日を返す。画面の切り替えで残った値を保存しないよう、「締め日がない」なら必ず null を返す。 */
    public Integer getClosingDay() {
        return nullIfNoClosingDay(closingDay);
    }

    /** 支払月の差を返す。「締め日がない」なら、締め日と同じ理由で必ず null を返す。 */
    public Integer getPaymentMonthOffset() {
        return nullIfNoClosingDay(paymentMonthOffset);
    }

    /** 支払日を返す。「締め日がない」なら、締め日と同じ理由で必ず null を返す。 */
    public Integer getPaymentDay() {
        return nullIfNoClosingDay(paymentDay);
    }

    /** 「締め日がない」を選んでいれば null を、それ以外は値をそのまま返す。 */
    private Integer nullIfNoClosingDay(Integer value) {
        return Boolean.FALSE.equals(hasClosingDay) ? null : value;
    }

    /**
     * 前後の空白を除き、空欄を捨て、同じものを1件にまとめて保持する。順番は変えない。
     *
     * @param keywords 送られた除外条件。1件も送られなければ null
     */
    public void setKeywords(List<String> keywords) {
        if (keywords == null) {
            this.keywords = List.of();
            return;
        }
        this.keywords =
                keywords.stream()
                        .map(InputText::trimToNull)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
    }
}
