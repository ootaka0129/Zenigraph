package com.zenigraph.entry;

import com.zenigraph.common.InputText;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** CSVの明細の入力内容。変更できる項目だけを持ち、ほかの項目が送られても受け取らない。 */
public class ImportedEntryForm {

    @NotNull(message = "{entry.categoryId.required}")
    private Long categoryId;

    @Size(max = 500, message = "{entry.note.tooLong}")
    private String note;

    public static ImportedEntryForm from(Entry entry) {
        ImportedEntryForm form = new ImportedEntryForm();
        form.setCategoryId(entry.categoryId());
        form.setNote(entry.note());
        return form;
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
