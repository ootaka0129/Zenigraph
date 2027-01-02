package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import com.zenigraph.common.InputText;
import com.zenigraph.common.SupportedDate;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * 手入力の入力内容。
 *
 * <p>区分に初期値を持たせない。持たせると、区分が送られなかったときに、誤りにならず支出として登録されるため。
 */
public class EntryForm {

    /** 店名の文字数の上限。画面の {@code maxlength} とメッセージの文字数も、同じ値にする */
    public static final int SHOP_NAME_MAX_LENGTH = 200;

    /** 備考の文字数の上限。CSVの明細でも使う。画面の {@code maxlength} とメッセージの文字数も、同じ値にする */
    static final int NOTE_MAX_LENGTH = 500;

    @NotNull(message = "{entry.entryType.required}")
    private EntryType entryType;

    @NotNull(message = "{entry.usedOn.invalid}")
    @SupportedDate(message = "{entry.usedOn.invalid}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate usedOn;

    @NotNull(message = "{entry.amount.invalid}")
    @Min(value = 1, message = "{entry.amount.invalid}")
    private Integer amount;

    @Size(max = SHOP_NAME_MAX_LENGTH, message = "{entry.shopName.tooLong}")
    private String shopName;

    private PaymentMethod paymentMethod;

    @NotNull(message = "{entry.categoryId.required}")
    private Long categoryId;

    @Size(max = NOTE_MAX_LENGTH, message = "{entry.note.tooLong}")
    private String note;

    /** 登録済みの明細の内容を入れた、編集画面の初めの状態を作る。 */
    public static EntryForm from(Entry entry) {
        EntryForm form = new EntryForm();
        form.setEntryType(entry.entryType());
        form.setUsedOn(entry.usedOn());
        form.setAmount(entry.amount());
        form.setShopName(entry.shopName());
        form.setPaymentMethod(entry.paymentMethod());
        form.setCategoryId(entry.categoryId());
        form.setNote(entry.note());
        return form;
    }

    public EntryType getEntryType() {
        return entryType;
    }

    public void setEntryType(EntryType entryType) {
        this.entryType = entryType;
    }

    public LocalDate getUsedOn() {
        return usedOn;
    }

    public void setUsedOn(LocalDate usedOn) {
        this.usedOn = usedOn;
    }

    public Integer getAmount() {
        return amount;
    }

    public void setAmount(Integer amount) {
        this.amount = amount;
    }

    public String getShopName() {
        return shopName;
    }

    /** 前後の空白を除いて保持する。空なら、店名なし（null）とする。文字数の確認と重複の確認を、保存する形で行うため、受け取った時点で除く。 */
    public void setShopName(String shopName) {
        this.shopName = InputText.trimToNull(shopName);
    }

    /** 支払方法を返す。画面の切り替えで残った値を保存しないよう、収入では必ず null を返す。 */
    public PaymentMethod getPaymentMethod() {
        return entryType == EntryType.INCOME ? null : paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getNote() {
        return note;
    }

    /** 改行をそろえ、前後の空白を除いて保持する。空なら、備考なし（null）とする。 */
    public void setNote(String note) {
        this.note = InputText.trimMultilineToNull(note);
    }
}
