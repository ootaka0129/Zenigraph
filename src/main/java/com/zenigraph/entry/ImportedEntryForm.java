package com.zenigraph.entry;

import com.zenigraph.common.InputText;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * CSVの明細の入力内容。
 *
 * <p>変更できるカテゴリと備考だけを持つ。{@link EntryForm} と分けているのは、金額などが送られても受け取らず、変更されないようにするため。
 */
public class ImportedEntryForm {

    @NotNull(message = "{entry.categoryId.required}")
    private Long categoryId;

    @Size(max = EntryForm.NOTE_MAX_LENGTH, message = "{entry.note.tooLong}")
    private String note;

    /** 登録済みの明細のカテゴリと備考を入れた、編集画面の初めの状態を作る。 */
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

    /** 改行をそろえ、前後の空白を除いて保持する。空なら、備考なし（null）とする。 */
    public void setNote(String note) {
        this.note = InputText.trimMultilineToNull(note);
    }
}
