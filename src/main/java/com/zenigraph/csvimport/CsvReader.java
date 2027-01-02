package com.zenigraph.csvimport;

import com.zenigraph.common.InputText;
import com.zenigraph.common.Months;
import com.zenigraph.csvimport.CsvResult.Detail;
import com.zenigraph.csvimport.CsvResult.Failure;
import com.zenigraph.csvimport.CsvResult.FailureReason;
import com.zenigraph.csvimport.CsvResult.Item;
import com.zenigraph.csvimport.CsvResult.ItemError;
import com.zenigraph.csvimport.CsvResult.ItemErrorReason;
import com.zenigraph.csvimport.CsvResult.UnreadableRow;
import com.zenigraph.entry.EntryForm;
import com.zenigraph.source.ExpenseSign;
import com.zenigraph.source.ImportSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/**
 * CSVを、取り込み元の設定に合わせて読み取る。
 *
 * <p>多くの例をデータベースなしで確かめられるよう、データベースもセッションも使わない。1つのCSVごとに作り、行を順に読み取りながら、結果をためる。
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class CsvReader {

    /** 取り込み元の設定で、Shift_JISを表す文字列 */
    private static final String SHIFT_JIS = "Shift_JIS";

    /** Shift_JISのCSVに使う文字コード。標準のShift_JISにない「㈱」「髙」なども読める */
    private static final Charset WINDOWS_31J = Charset.forName("windows-31j");

    /** UTF-8のファイルの先頭に付くことがある、文字コードを示す目印（BOM） */
    private static final String BYTE_ORDER_MARK = "\uFEFF";

    /** 読み取れる日付の形式。どれも、年、月、日の順のグループを持つ */
    private static final List<Pattern> DATE_FORMATS =
            List.of(
                    Pattern.compile("([0-9]{4})/([0-9]{1,2})/([0-9]{1,2})"),
                    Pattern.compile("([0-9]{4})-([0-9]{1,2})-([0-9]{1,2})"),
                    Pattern.compile("([0-9]{4})([0-9]{2})([0-9]{2})"),
                    Pattern.compile("([0-9]{4})年([0-9]{1,2})月([0-9]{1,2})日"));

    // 下の正規表現の「*+」と「++」は、一致した分を調べ直さない指定。とても長い値でも、時間がかからないようにする

    private static final String SPACES = "[" + InputText.SPACES + "]*+";

    /** 円の記号。Shift_JISの「¥」は、読み取ると「\」になるため、両方を受け付ける */
    private static final String YEN = "[¥\\\\]";

    /** 数字だけか、3桁ごとに「,」で区切った数字 */
    private static final String DIGITS = "(?<digits>[0-9]++|[0-9]{1,3}(?:,[0-9]{3})++)";

    /**
     * 読み取れる金額の形。符号は、円の記号の前か後に1つまで付けられる（例: {@code -¥1,000}、{@code ¥-1,000}）。
     *
     * <p>記号や空白を除いてから読み取ると、「1,000 500」が1,000,500円になるなど、間違った金額に気づけないため、形の合うものだけを受け付ける。
     */
    private static final Pattern AMOUNT =
            Pattern.compile(
                    "(?:"
                            + ("[-+]?" + SPACES + "(?:" + YEN + SPACES + ")?")
                            + "|"
                            + (YEN + SPACES + "[-+]" + SPACES)
                            + ")"
                            + (DIGITS + SPACES + "円?"));

    /** 「,」で分かれた金額の前半かもしれない値。1〜3桁の数字で終わり、「,」を含まない */
    private static final Pattern SPLIT_AMOUNT_HEAD = Pattern.compile("[^0-9,]*[0-9]{1,3}");

    /** 「,」で分かれた金額の後半かもしれない値 */
    private static final Pattern SPLIT_AMOUNT_TAIL = Pattern.compile("[0-9]{3}" + SPACES + "円?");

    /** 金額の列そのものが、「,」で分かれた金額の後半と分かる値。0で始まる3桁の数字は、金額の書き方としては使わない */
    private static final Pattern SHIFTED_AMOUNT_TAIL = Pattern.compile("0[0-9]{2}" + SPACES + "円?");

    /** 数字も符号もなく、金額の記号だけの値 */
    private static final Pattern AMOUNT_SYMBOLS_ONLY =
            Pattern.compile("[¥\\\\円" + InputText.SPACES + "]*+");

    /** 読み取る金額の桁数の上限。{@code long} に必ず入る桁数とする */
    private static final int AMOUNT_MAX_DIGITS = 18;

    /** 全角の英数字と記号の、最初と最後の文字 */
    private static final char FIRST_FULL_WIDTH = '！';

    private static final char LAST_FULL_WIDTH = '～';

    /** 全角の英数字と記号の番号から、半角の番号を引いた差 */
    private static final int FULL_WIDTH_OFFSET = FIRST_FULL_WIDTH - '!';

    private final ImportSource source;
    private final List<String> keywords;

    private final List<Detail> details = new ArrayList<>();
    private final List<UnreadableRow> unreadableRows = new ArrayList<>();

    /** 見出しの列の数。末尾の空の見出しは数えない。見出しのない取り込み元では使わない */
    private int headerColumnCount;

    private int excludedCount;
    private long excludedTotal;
    private long csvTotal;

    /**
     * CSVを読み取る。読み取れないときも例外にせず、理由を結果に入れて返す。
     *
     * @param csv ファイルの中身
     * @param keywords 除外条件。店名にどれかを含む行を、明細から除く
     */
    static CsvResult read(byte[] csv, ImportSource source, List<String> keywords) {
        String text = decode(csv, source.charset());
        if (text == null) {
            return CsvResult.failed(new Failure(FailureReason.UNDECODABLE, null));
        }
        List<List<String>> rows = new ArrayList<>();
        boolean isComplete = splitIntoRows(text, rows);
        if (!isComplete) {
            return CsvResult.failed(new Failure(FailureReason.BROKEN_QUOTE, rows.size() + 1));
        }
        removeTrailingBlankRows(rows);
        if (hasTooFewRows(rows, source)) {
            return CsvResult.failed(new Failure(FailureReason.TOO_FEW_ROWS, null));
        }
        return new CsvReader(source, keywords).readRows(rows);
    }

    // --- 文字、行、列に分ける ---

    /**
     * バイト列を文字に変換し、先頭のBOMを除く。
     *
     * @return 読めない文字があれば null。番号が0の文字も、別の文字コードのファイルに現れ、データベースにも保存できないため、読めないとみなす
     */
    private static String decode(byte[] csv, String charsetName) {
        Charset charset = charsetName.equals(SHIFT_JIS) ? WINDOWS_31J : StandardCharsets.UTF_8;
        String text;
        try {
            // new String(…) は、読めない文字を別の文字に置き換えてしまうため使わない
            text = charset.newDecoder().decode(ByteBuffer.wrap(csv)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
        if (text.indexOf('\0') >= 0) {
            return null;
        }
        return text.startsWith(BYTE_ORDER_MARK) ? text.substring(1) : text;
    }

    /**
     * 文字列を行と列に分け、{@code rows} に加える。
     *
     * @return すべて分けられたら true。引用符の対応が正しくなければ、その行の前までを加えて false
     */
    private static boolean splitIntoRows(String text, List<List<String>> rows) {
        // CSVFormat.DEFAULT は空行を数えず、行番号がずれるため使わない
        try (CSVParser parser = CSVParser.parse(text, CSVFormat.RFC4180)) {
            for (CSVRecord row : parser) {
                rows.add(row.toList());
            }
            return true;
        } catch (IOException | UncheckedIOException e) {
            // メモリの中の文字列を読むため、引用符の誤りのほかでは起こらない
            return false;
        }
    }

    /** 末尾の空行を除く。末尾の読み飛ばす行と合計の行を、見えない空行の分だけずらさないため。 */
    private static void removeTrailingBlankRows(List<List<String>> rows) {
        while (!rows.isEmpty() && isBlank(rows.getLast())) {
            rows.removeLast();
        }
    }

    /** すべての列が空の行かを調べる。「,,,」だけの行も、空行とみなす。 */
    private static boolean isBlank(List<String> row) {
        return row.stream().allMatch(cell -> InputText.trimToNull(cell) == null);
    }

    // --- 行の扱いを決める ---

    /** 読み飛ばす行、見出し、合計の行数の合計が、CSVの行数より多いかを調べる。 */
    private static boolean hasTooFewRows(List<List<String>> rows, ImportSource source) {
        // 行数の設定は整数の上限まで保存できるため、あふれないように long で足す
        long neededRows = (long) source.skipHeadRows() + source.skipTailRows();
        if (source.hasHeaderRow()) {
            neededRows++;
        }
        if (source.hasTotalRow()) {
            neededRows++;
        }
        return neededRows > rows.size();
    }

    /** すべての行を読み取り、結果を作る。誤りを1回で知らせるため、読み取れない行があっても止めない。 */
    private CsvResult readRows(List<List<String>> rows) {
        for (int index = 0; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            int rowNumber = index + 1;
            switch (kindOf(row, rowNumber, rows.size())) {
                case SKIPPED -> {}
                case HEADER -> headerColumnCount = countColumns(row);
                case TOTAL -> readTotal(row, rowNumber);
                case DETAIL -> readDetail(row, rowNumber);
            }
        }
        if (!unreadableRows.isEmpty()) {
            return CsvResult.unreadable(unreadableRows);
        }
        if (details.isEmpty()) {
            return CsvResult.failed(new Failure(FailureReason.NO_DETAILS, null));
        }
        return new CsvResult(
                hasUnsplitAmount()
                        ? details.stream().map(Detail::withUnsplitAmount).toList()
                        : details,
                excludedCount,
                source.hasTotalRow() ? excludedTotal : null,
                source.hasTotalRow() ? csvTotal : null,
                List.of(),
                null);
    }

    /** 行の扱い。 */
    private enum RowKind {
        /** 空行も含む */
        SKIPPED,
        HEADER,
        TOTAL,
        /** 除外条件に一致する行も含む */
        DETAIL
    }

    /**
     * 行の扱いを、上から順に当てはめて決める。
     *
     * <p>設定画面でCSVの中身を見せる {@code source-form.js} にも、同じ決まりがある。変えるときは、両方を合わせて変える。
     *
     * @param rowNumber 1から数えた行の番号
     * @param rowCount 末尾の空行を除いた行数
     */
    private RowKind kindOf(List<String> row, int rowNumber, int rowCount) {
        int lastRow = rowCount - source.skipTailRows();
        if (rowNumber <= source.skipHeadRows() || rowNumber > lastRow) {
            return RowKind.SKIPPED;
        }
        if (source.hasHeaderRow() && rowNumber == source.skipHeadRows() + 1) {
            return RowKind.HEADER;
        }
        if (source.hasTotalRow() && rowNumber == lastRow) {
            return RowKind.TOTAL;
        }
        return isBlank(row) ? RowKind.SKIPPED : RowKind.DETAIL;
    }

    /** 値のある最後の列までの、列の数を数える。末尾の空の列は数えない。 */
    private static int countColumns(List<String> row) {
        int count = row.size();
        while (count > 0 && InputText.trimToNull(row.get(count - 1)) == null) {
            count--;
        }
        return count;
    }

    // --- 1行を読み取る ---

    /** 合計の行から、CSVの合計を読み取る。合計は、明細の金額と同じ列にある決まりとする。 */
    private void readTotal(List<String> row, int rowNumber) {
        if (addIfTooManyColumns(row, rowNumber)) {
            return;
        }
        List<ItemError> errors = new ArrayList<>();
        Long amount = readAmount(row, errors);
        if (addIfUnreadable(rowNumber, errors)) {
            return;
        }
        csvTotal = amount;
    }

    /** 明細の行を読み取る。店名が除外条件に一致すれば、除外した行として数える。 */
    private void readDetail(List<String> row, int rowNumber) {
        List<ItemError> shopNameErrors = new ArrayList<>();
        String shopName = readShopName(row, shopNameErrors);
        if (isExcluded(shopName)) {
            readExcluded(row, rowNumber);
            return;
        }
        if (addIfTooManyColumns(row, rowNumber)) {
            return;
        }
        List<ItemError> errors = new ArrayList<>();
        LocalDate usedOn = readDate(row, errors);
        errors.addAll(shopNameErrors);
        Integer amount = readDetailAmount(row, errors);
        if (addIfUnreadable(rowNumber, errors)) {
            return;
        }
        details.add(new Detail(usedOn, amount, shopName, isAmountMaybeSplit(row)));
    }

    /** 除外する行を数える。金額は、合計の行がある場合だけ読み取る。検算に使わない金額が読めないだけで、取り込み全体が止まるのを避けるため。 */
    private void readExcluded(List<String> row, int rowNumber) {
        excludedCount++;
        if (!source.hasTotalRow() || addIfTooManyColumns(row, rowNumber)) {
            return;
        }
        List<ItemError> errors = new ArrayList<>();
        Long amount = readAmount(row, errors);
        if (addIfUnreadable(rowNumber, errors)) {
            return;
        }
        excludedTotal += amount;
    }

    /** 店名に、除外条件のどれかが含まれるかを調べる。大文字と小文字、全角と半角は区別する。 */
    private boolean isExcluded(String shopName) {
        return shopName != null && keywords.stream().anyMatch(shopName::contains);
    }

    /**
     * 見出しより列が多ければ、読み取れない行として加える。金額の「,」が引用符で囲まれていないCSVで、「1,000」を1円と読み取るのを防ぐため。
     *
     * <p>ほかの項目の値もずれているおそれがあるため、ほかの項目を読み取る前に調べ、この理由だけを示す。見出しがなければ、比べる相手がないため調べない。
     *
     * @return 列が多ければ true
     */
    private boolean addIfTooManyColumns(List<String> row, int rowNumber) {
        if (!source.hasHeaderRow() || countColumns(row) <= headerColumnCount) {
            return false;
        }
        ItemError error = new ItemError(Item.COLUMN, ItemErrorReason.TOO_MANY_COLUMNS);
        unreadableRows.add(new UnreadableRow(rowNumber, List.of(error)));
        return true;
    }

    /**
     * 誤りがあれば、読み取れない行として加える。
     *
     * @return 誤りがあれば true
     */
    private boolean addIfUnreadable(int rowNumber, List<ItemError> errors) {
        if (errors.isEmpty()) {
            return false;
        }
        unreadableRows.add(new UnreadableRow(rowNumber, errors));
        return true;
    }

    // --- 1つの項目を読み取る。読み取れなければ、理由を errors に加えて null を返す ---

    /**
     * 店名を読み取る。除外する行は店名の長さを問わないため、長すぎる場合も、理由を加えたうえで店名を返す。
     *
     * @return 列がないか、空なら null
     */
    private String readShopName(List<String> row, List<ItemError> errors) {
        String cell = cellOf(row, source.shopColumn(), Item.SHOP_NAME, errors);
        // 改行の種類だけが違う店名を、画面と同じように、同じ店名として扱うため、改行をそろえる
        String shopName = InputText.trimMultilineToNull(cell);
        if (shopName != null && shopName.length() > EntryForm.SHOP_NAME_MAX_LENGTH) {
            errors.add(new ItemError(Item.SHOP_NAME, ItemErrorReason.SHOP_NAME_TOO_LONG));
        }
        return shopName;
    }

    /** 利用日を読み取る。4つの形式を、自動で見分ける。 */
    private LocalDate readDate(List<String> row, List<ItemError> errors) {
        String cell = cellOf(row, source.dateColumn(), Item.USED_ON, errors);
        if (cell == null) {
            return null;
        }
        Matcher date = matchDate(InputText.trimToNull(toHalfWidth(cell)));
        if (date == null) {
            errors.add(new ItemError(Item.USED_ON, ItemErrorReason.DATE_UNREADABLE));
            return null;
        }
        LocalDate usedOn;
        try {
            usedOn =
                    LocalDate.of(
                            Integer.parseInt(date.group(1)),
                            Integer.parseInt(date.group(2)),
                            Integer.parseInt(date.group(3)));
        } catch (DateTimeException e) {
            errors.add(new ItemError(Item.USED_ON, ItemErrorReason.DATE_NOT_EXISTING));
            return null;
        }
        if (!Months.contains(YearMonth.from(usedOn))) {
            errors.add(new ItemError(Item.USED_ON, ItemErrorReason.DATE_OUT_OF_RANGE));
            return null;
        }
        return usedOn;
    }

    /**
     * 日付を、読み取れる形式に順に当てはめる。
     *
     * @param text null なら、どの形式にも当てはまらないとする
     * @return 年、月、日のグループを持つ結果。どの形式にも当てはまらなければ null
     */
    private static Matcher matchDate(String text) {
        if (text == null) {
            return null;
        }
        return DATE_FORMATS.stream()
                .map(format -> format.matcher(text))
                .filter(Matcher::matches)
                .findFirst()
                .orElse(null);
    }

    /** 明細の金額を読み取る。テーブルに保存するため、{@code int} の範囲に限る。 */
    private Integer readDetailAmount(List<String> row, List<ItemError> errors) {
        Long amount = readAmount(row, errors);
        if (amount == null) {
            return null;
        }
        if (amount < Integer.MIN_VALUE || amount > Integer.MAX_VALUE) {
            errors.add(new ItemError(Item.AMOUNT, ItemErrorReason.AMOUNT_TOO_LARGE));
            return null;
        }
        return amount.intValue();
    }

    /** 金額を読み取り、支出がプラスになるように符号をそろえる。 */
    private Long readAmount(List<String> row, List<ItemError> errors) {
        String cell = cellOf(row, source.amountColumn(), Item.AMOUNT, errors);
        if (cell == null) {
            return null;
        }
        String text = normalizeAmount(cell);
        if (text == null || AMOUNT_SYMBOLS_ONLY.matcher(text).matches()) {
            errors.add(new ItemError(Item.AMOUNT, ItemErrorReason.AMOUNT_MISSING));
            return null;
        }
        Matcher matcher = AMOUNT.matcher(text);
        if (!matcher.matches()) {
            errors.add(new ItemError(Item.AMOUNT, ItemErrorReason.AMOUNT_UNREADABLE));
            return null;
        }
        String digits = matcher.group("digits").replace(",", "");
        if (digits.length() > AMOUNT_MAX_DIGITS) {
            errors.add(new ItemError(Item.AMOUNT, ItemErrorReason.AMOUNT_TOO_LARGE));
            return null;
        }
        long amount = Long.parseLong(digits);
        boolean isNegative = text.contains("-");
        boolean isExpenseNegative = source.expenseSign() == ExpenseSign.MINUS;
        return isNegative == isExpenseNegative ? amount : -amount;
    }

    /**
     * 金額の全角を半角にそろえ、前後の空白を除く。
     *
     * @return 空になれば null
     */
    private static String normalizeAmount(String cell) {
        // マイナスの記号（U+2212）は、全角の英数字と記号に含まれないため、別に置き換える
        return InputText.trimToNull(toHalfWidth(cell).replace('\u2212', '-'));
    }

    /**
     * 金額が「,」で2つの列に分かれているおそれがあるかを、金額の列と次の列から調べる。「,」が引用符で囲まれていないCSVで、「1,000」を1円と読み取ったことに、利用者が気づけるようにするため。
     *
     * <p>「500,123」が500,123円なのか、500円と備考の「123」なのかは判断できないため、つなげずに知らせるだけとする。
     *
     * @param row 金額の列がある行
     */
    private boolean isAmountMaybeSplit(List<String> row) {
        // 列の番号は1から、行の中の位置は0から数えるため、金額の列の番号が、次の列の位置になる
        int nextIndex = source.amountColumn();
        String amount = normalizeAmount(row.get(nextIndex - 1));
        if (SHIFTED_AMOUNT_TAIL.matcher(amount).matches()) {
            return true;
        }
        if (nextIndex >= row.size()) {
            return false;
        }
        String next = normalizeAmount(row.get(nextIndex));
        return next != null
                && SPLIT_AMOUNT_HEAD.matcher(amount).matches()
                && SPLIT_AMOUNT_TAIL.matcher(next).matches();
    }

    /**
     * 金額が「,」で分かれていないCSVと分かるかを、1,000円以上の明細があるかで調べる。
     *
     * <p>金額が分かれるCSVでは、1,000円以上の金額は必ず分かれ、1,000円以上とは読み取れない。利用金額の次に支払金額が並ぶCSVなどで、正しい明細に毎回印が付くのを防ぐために使う。
     */
    private boolean hasUnsplitAmount() {
        return details.stream().anyMatch(detail -> Math.abs((long) detail.amount()) >= 1000);
    }

    /**
     * 行から、設定した番号の列の値を取り出す。
     *
     * @param columnNumber 1から数えた列の番号
     * @return 列がなければ null。空の列は空文字
     */
    private static String cellOf(
            List<String> row, int columnNumber, Item item, List<ItemError> errors) {
        if (columnNumber > row.size()) {
            errors.add(new ItemError(item, ItemErrorReason.COLUMN_MISSING));
            return null;
        }
        return row.get(columnNumber - 1);
    }

    /** 全角の英数字と記号を、半角にそろえる。 */
    private static String toHalfWidth(String text) {
        return text.chars()
                .mapToObj(character -> String.valueOf(toHalfWidth((char) character)))
                .collect(Collectors.joining());
    }

    /** 全角の英数字と記号なら、対応する半角の文字を返す。それ以外は、そのまま返す。 */
    private static char toHalfWidth(char character) {
        // 「￥」だけは、ほかの全角の記号と離れた番号にある
        if (character == '￥') {
            return '¥';
        }
        boolean isFullWidth = character >= FIRST_FULL_WIDTH && character <= LAST_FULL_WIDTH;
        return isFullWidth ? (char) (character - FULL_WIDTH_OFFSET) : character;
    }
}
