package com.zenigraph.csvimport;

import jakarta.validation.constraints.NotNull;
import org.springframework.web.multipart.MultipartFile;

/** CSVを選ぶ画面の入力内容。 */
public class UploadForm {

    @NotNull(message = "{import.sourceId.required}")
    private Long sourceId;

    @NotNull(message = "{import.file.required}")
    private MultipartFile file;

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    /** 選ばれたCSVファイルを返す。選ばれていなければ null。 */
    public MultipartFile getFile() {
        return file;
    }

    /** CSVファイルを入れる。ファイルを選ばずに送ると0バイトのファイルとして届くため、選ばれていないものとして扱う。 */
    public void setFile(MultipartFile file) {
        this.file = file == null || file.isEmpty() ? null : file;
    }
}
