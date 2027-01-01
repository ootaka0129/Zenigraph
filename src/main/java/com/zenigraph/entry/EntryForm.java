package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import com.zenigraph.common.InputText;
import com.zenigraph.common.SupportedDate;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** 手入力の入力内容。区分に初期値を持たせると、送られなかったときに誤りにならないため、持たせない。 */
public class EntryForm {

    @NotNull(message = "{entry.entryType.required}")
    private EntryType entryType;

    @NotNull(message = "{entry.usedOn.invalid}")
    @SupportedDate(message = "{entry.usedOn.invalid}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate usedOn;

    @NotNull(message = "{entry.amount.invalid}")
    @Min(value = 1, message = "{entry.amount.invalid}")
    private Integer amount;

    @Size(max = 200, message = "{entry.shopName.tooLong}")
    private String shopName;

    private PaymentMethod paymentMethod;

    @NotNull(message = "{entry.categoryId.required}")
    private Long categoryId;

    @Size(max = 500, message = "{entry.note.tooLong}")
    private String note;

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

    public void setShopName(String shopName) {
        this.shopName = InputText.trimToNull(shopName);
    }

    /** 画面の切り替えで残った値を保存しないよう、収入では値を返さない。 */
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

    public void setNote(String note) {
        this.note = InputText.trimMultilineToNull(note);
    }
}
