package com.zenigraph.csvimport;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

/** CSVを選ぶ画面の入力内容。 */
@Getter
@Setter
public class UploadForm {

    @NotNull(message = "{import.sourceId.required}")
    private Long sourceId;

    /** 選ばれたCSVファイル。選ばれていなければ null */
    @NotNull(message = "{import.file.required}")
    private MultipartFile file;

    /** CSVファイルを入れる。ファイルを選ばずに送ると0バイトのファイルとして届くため、選ばれていないものとして扱う。 */
    public void setFile(MultipartFile file) {
        this.file = file == null || file.isEmpty() ? null : file;
    }
}
