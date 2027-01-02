import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;

/**
 * doc/ のMarkdownを、資料ごとに1つのExcelファイルにする。
 *
 * <p>プロジェクトの直下で、作る資料の名前を付けて実行する。
 *
 * <pre>java .claude/skills/export-excel/scripts/ExportExcel.java basic test</pre>
 *
 * <p>このプロジェクトに必ずあるJavaだけで動くように、ライブラリを使わず、xlsxの中身（XMLをまとめたZIP）を直接書く。
 */
public class ExportExcel {

    /** 作れる資料。keyは実行するときに指定する名前 */
    enum Document {
        REQUIREMENTS("requirements", "要件定義書", "doc/01_requirements"),
        BASIC("basic", "基本設計書", "doc/02_basic_design"),
        DETAIL("detail", "詳細設計書", "doc/03_detailed_design"),
        TEST("test", "テスト仕様書", "doc/04_test");

        final String key;
        final String title;
        final String folder;

        Document(String key, String title, String folder) {
            this.key = key;
            this.title = title;
            this.folder = folder;
        }

        static Optional<Document> find(String key) {
            return Arrays.stream(values()).filter(d -> d.key.equals(key)).findFirst();
        }
    }

    static final Path OUTPUT = Path.of("work/excel");
    /** 日本の日付。クラウドの時計は日本時間ではないため、時差を指定する */
    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Tokyo"));

    static final String GITHUB = "https://github.com/ootaka0129/Zenigraph/blob/develop/";

    public static void main(String[] args) throws IOException {
        // 環境の文字コードに合わせると、Claudeが読むときに文字化けすることがあるため、UTF-8に決める
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));
        List<Optional<Document>> found =
                new LinkedHashSet<>(List.of(args)).stream().map(Document::find).toList();
        // 指定がないときに全部は作らない。使わない資料まで作らないため
        if (found.isEmpty() || found.stream().anyMatch(Optional::isEmpty)) {
            System.err.println("作る資料を指定してください: requirements basic detail test（複数可）");
            System.exit(2);
        }
        if (!Files.isDirectory(Path.of("doc"))) {
            System.err.println("プロジェクトの直下で実行してください（doc/ が見つかりません）");
            System.exit(2);
        }
        try {
            Path.of(Document.BASIC.title);
        } catch (InvalidPathException e) {
            System.err.println("日本語のファイル名を使えません。先頭に LC_ALL=C.UTF-8 を付けて実行してください");
            System.exit(2);
        }
        Files.createDirectories(OUTPUT);
        for (Optional<Document> document : found) {
            export(document.get());
        }
    }

    /** 1つの資料を書き出す。表紙の後に、Markdownのファイルごとに1シートを作る */
    static void export(Document document) throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(Path.of(document.folder))) {
            files = list.filter(p -> p.getFileName().toString().matches("\\d{2}_.*\\.md")).sorted().toList();
        }
        List<Sheet> sheets = new ArrayList<>();
        for (Path file : files) {
            List<Block> blocks = Markdown.parse(Files.readAllLines(file));
            sheets.add(contentSheet(document, file, blocks));
        }
        if (document == Document.BASIC) {
            mockSheet(files.size() + 1).ifPresent(sheets::add);
        }
        sheets.add(0, coverSheet(document, sheets));
        Path output = unusedPath(document.title + "_" + TODAY);
        // CREATE_NEW: 既にあるファイルを、何があっても上書きしない
        try (ZipOutputStream zip =
                new ZipOutputStream(Files.newOutputStream(output, StandardOpenOption.CREATE_NEW))) {
            Xlsx.write(zip, sheets);
        }
        System.out.println(output + "（" + sheets.size() + "シート）");
    }

    /** まだ使われていないファイル名を返す。結果を書き込んだファイルを消さないため */
    static Path unusedPath(String name) {
        Path path = OUTPUT.resolve(name + ".xlsx");
        for (int i = 2; Files.exists(path); i++) {
            path = OUTPUT.resolve(name + "_" + i + ".xlsx");
        }
        return path;
    }

    // ---- Markdownの読み取り ----

    /** Markdownの1つのまとまり */
    sealed interface Block {}

    record Heading(int level, String text) implements Block {}

    /** 段落か、箇条書きの1項目。indentは字下げの段数、markerは「・」や「1.」 */
    record Text(int indent, String marker, String text) implements Block {}

    record Code(String language, List<String> lines) implements Block {}

    /** 表。先頭の行が見出し */
    record Table(List<List<String>> rows) implements Block {}

    /** 書体の付いた文字の並び */
    record Run(String text, boolean bold, boolean code) {}

    static class Markdown {
        private static final Pattern HEADING = Pattern.compile("(#{1,6}) +(.*)");
        private static final Pattern ITEM = Pattern.compile("( *)([-*]|\\d+\\.) +(.*)");
        private static final Pattern FENCE = Pattern.compile(" *(`{3,})(\\w*).*");
        private static final Pattern INLINE =
                Pattern.compile(
                        "(?<tick>`+)(?<code>.+?)\\k<tick>"
                                + "|\\[(?<label>(?:`[^`]*`|[^\\]])*)\\]\\((?<url>[^)]*)\\)"
                                + "|\\*\\*(?<bold>.+?)\\*\\*"
                                + "|(?<br><br */?>)"
                                + "|\\\\(?<escaped>\\p{Punct})");

        static List<Block> parse(List<String> lines) {
            List<Block> blocks = new ArrayList<>();
            // 直前の行が文章なら、続きの行として同じまとまりにつなげる
            boolean canContinue = false;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                String trimmed = line.strip();
                Matcher fence = FENCE.matcher(line);
                Matcher heading = HEADING.matcher(line);
                Matcher item = ITEM.matcher(line);
                boolean wasText = canContinue;
                canContinue = false;
                if (trimmed.isEmpty() || trimmed.equals("---") || trimmed.startsWith("[← ")) {
                    continue;
                }
                if (fence.matches()) {
                    int end = i + 1;
                    while (end < lines.size() && !lines.get(end).strip().startsWith(fence.group(1))) {
                        end++;
                    }
                    String body = String.join("\n", lines.subList(i + 1, Math.min(end, lines.size())));
                    blocks.add(new Code(fence.group(2), body.stripIndent().lines().toList()));
                    i = end;
                } else if (heading.matches()) {
                    blocks.add(new Heading(heading.group(1).length(), heading.group(2)));
                } else if (trimmed.startsWith("|")) {
                    List<List<String>> rows = new ArrayList<>();
                    for (; i < lines.size() && lines.get(i).strip().startsWith("|"); i++) {
                        rows.add(cells(lines.get(i).strip()));
                    }
                    i--;
                    rows.removeIf(row -> row.stream().allMatch(c -> c.matches(":?-+:?")));
                    blocks.add(new Table(rows));
                } else if (item.matches()) {
                    String marker = item.group(2).matches("[-*]") ? "・" : item.group(2);
                    blocks.add(new Text(indent(item.group(1)), marker, item.group(3)));
                    canContinue = true;
                } else if (wasText && !trimmed.startsWith(">")) {
                    Text last = (Text) blocks.removeLast();
                    blocks.add(new Text(last.indent, last.marker, last.text + trimmed));
                    canContinue = true;
                } else {
                    String text = trimmed.replaceFirst("^> ?", "");
                    int spaces = line.length() - line.stripLeading().length();
                    blocks.add(new Text(indent(" ".repeat(spaces)), "", text));
                    canContinue = true;
                }
            }
            return blocks;
        }

        private static int indent(String spaces) {
            return (spaces.length() + 1) / 2;
        }

        /** 表の1行を分ける。「\|」は区切りではなく、文字の「|」 */
        private static List<String> cells(String row) {
            String inner = row.replaceFirst("^\\|", "").replaceFirst("(?<!\\\\)\\|$", "");
            return Arrays.stream(inner.split("(?<!\\\\)\\|", -1))
                    .map(c -> c.strip().replace("\\|", "|"))
                    .toList();
        }

        /** 太字、コード、リンクなどの記号を、書体に変える */
        static List<Run> inline(String text) {
            return inline(text, false);
        }

        private static List<Run> inline(String text, boolean bold) {
            List<Run> runs = new ArrayList<>();
            Matcher m = INLINE.matcher(text);
            int from = 0;
            while (m.find()) {
                runs.add(new Run(text.substring(from, m.start()), bold, false));
                from = m.end();
                if (m.group("code") != null) {
                    runs.add(new Run(m.group("code"), bold, true));
                } else if (m.group("label") != null) {
                    runs.addAll(inline(m.group("label"), bold));
                    // 外のサイトへのリンクは、行き先が分かるようにURLも残す。資料どうしとIssueは名前で分かる
                    String url = m.group("url");
                    if (url.startsWith("http") && !url.contains("/Zenigraph/") && !url.equals(m.group("label"))) {
                        runs.add(new Run("（" + url + "）", bold, false));
                    }
                } else if (m.group("bold") != null) {
                    runs.addAll(inline(m.group("bold"), true));
                } else if (m.group("br") != null) {
                    runs.add(new Run("\n", bold, false));
                } else {
                    runs.add(new Run(m.group("escaped"), bold, false));
                }
            }
            runs.add(new Run(text.substring(from), bold, false));
            return runs.stream().filter(r -> !r.text.isEmpty()).toList();
        }

        static String plain(String text) {
            return inline(text).stream().map(Run::text).collect(Collectors.joining());
        }
    }

    // ---- シートの組み立て ----

    /** セルの見た目。並び順が、styles.xmlの番号になる */
    enum Style {
        NORMAL, TITLE, HEADING2, HEADING3, HEADING4, TEXT, TABLE_HEAD, TABLE_CELL, CODE, LINK
    }

    /** 1つのセル。lastColumnがcolumnより大きければ、そこまで結合する。indentは字下げの段数 */
    record Cell(int column, int lastColumn, Style style, int indent, List<Run> runs) {}

    /** リンク。targetは、外のURLか「#シート名」 */
    record Link(String ref, String target) {}

    /** 貼り付ける画像。rowは上端の行、widthとheightは表示する大きさ（ピクセル） */
    record Picture(String name, byte[] png, int row, int width, int height) {}

    /** 高さを決めていない行（15ポイント）の、画面での高さ */
    static final int DEFAULT_ROW_PIXELS = 20;

    /** 1枚のシート。A列は余白で、中身はB列（番号は1）から始まる */
    static class Sheet {
        final String name;
        final int[] widths;
        final List<String> rows = new ArrayList<>();
        final List<String> merges = new ArrayList<>();
        final List<Link> links = new ArrayList<>();
        final List<String> resultRanges = new ArrayList<>();
        final List<Picture> pictures = new ArrayList<>();
        /** この番号の行の後で、印刷のページを変える */
        final List<Integer> pageBreaks = new ArrayList<>();
        boolean isPortrait;

        Sheet(String name, int[] widths) {
            this.name = name;
            this.widths = widths;
        }

        int lastColumn() {
            return widths.length - 1;
        }

        int nextRow() {
            return rows.size() + 1;
        }

        /** 画像を貼り、その高さの分だけ行を空ける */
        void addPicture(String name, byte[] png, int width, int height) {
            pictures.add(new Picture(name, png, nextRow(), width, height));
            for (int y = 0; y < height; y += DEFAULT_ROW_PIXELS) {
                blank();
            }
        }

        void blank() {
            rows.add("<row r=\"" + nextRow() + "\"/>");
        }

        /** 1行を足す。結合したセルはExcelが高さを自動で決めないため、文字の量から計算して入れる */
        void add(Cell... cells) {
            int row = nextRow();
            StringBuilder xml = new StringBuilder();
            int lines = 1;
            double lineHeight = 15;
            for (Cell cell : cells) {
                int width = IntStream.rangeClosed(cell.column, cell.lastColumn).map(c -> widths[c]).sum();
                boolean wraps = cell.style.compareTo(Style.TEXT) >= 0 && cell.style != Style.LINK;
                if (wraps) {
                    String text = cell.runs.stream().map(Run::text).collect(Collectors.joining());
                    lines = Math.max(lines, lineCount(text, width - 2 - cell.indent * 2));
                }
                lineHeight = Math.max(lineHeight, switch (cell.style) {
                    case TITLE -> 30;
                    case HEADING2 -> 24;
                    case HEADING3, HEADING4 -> 20;
                    default -> 15;
                });
                xml.append(Xlsx.cell(row, cell));
                if (cell.lastColumn > cell.column) {
                    merges.add(Xlsx.ref(row, cell.column) + ":" + Xlsx.ref(row, cell.lastColumn));
                }
            }
            // 409はExcelの行の高さの上限
            double height = Math.min(409, lines * lineHeight + (lines > 1 ? 3 : 0));
            rows.add("<row r=\"%d\" ht=\"%s\" customHeight=\"1\">%s</row>".formatted(row, height, xml));
        }

        /** 左端から右端まで使う1行を足す */
        void addWide(Style style, int indent, List<Run> runs) {
            add(new Cell(1, lastColumn(), style, indent, runs));
        }

        /** 左端の1セルだけの行を足す。結合せず、右の空いたセルにはみ出して表示する */
        void addLine(Style style, String text) {
            add(new Cell(1, 1, style, 0, List.of(new Run(text, false, false))));
        }

        void addLink(String text, String target) {
            links.add(new Link(Xlsx.ref(nextRow(), 1), target));
            addLine(Style.LINK, text);
        }
    }

    static final String COVER = "表紙";

    static Sheet coverSheet(Document document, List<Sheet> sheets) {
        Sheet cover = new Sheet(COVER, new int[] {2, 20, 80});
        cover.addLine(Style.TITLE, "Zenigraph " + document.title);
        cover.blank();
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("出力した日", TODAY.toString()));
        rows.add(List.of("元の資料", document.folder + "/ のMarkdown"));
        rows.add(List.of("元の版", sourceVersion(document)));
        rows.add(List.of("注意", "このファイルを直しても、元の資料には反映されない。内容を変えるときは、Markdownを直して出力し直す。"));
        for (List<String> row : rows) {
            cover.add(
                    new Cell(1, 1, Style.TABLE_HEAD, 0, Markdown.inline(row.get(0))),
                    new Cell(2, 2, Style.TABLE_CELL, 0, Markdown.inline(row.get(1))));
        }
        cover.blank();
        cover.addWide(Style.HEADING2, 0, List.of(new Run("目次", false, false)));
        sheets.forEach(sheet -> cover.addLink(sheet.name, "#" + sheet.name));
        return cover;
    }

    /** 元の資料の、Gitのコミットの番号。Gitを使えなくても出力は続ける */
    static String sourceVersion(Document document) {
        try {
            String commit = git("log", "-1", "--format=%h %cs", "--", document.folder);
            String changes = git("status", "--porcelain", "--", document.folder);
            return commit + (changes.isEmpty() ? "" : "＋コミットしていない変更");
        } catch (IOException e) {
            return "不明（Gitを使えないため）";
        }
    }

    static String git(String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process =
                new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
    }

    static final List<String> RESULT_COLUMNS = List.of("結果", "実施日", "備考");

    static Sheet contentSheet(Document document, Path file, List<Block> source) {
        List<Block> blocks =
                document == Document.TEST ? source.stream().map(ExportExcel::withResults).toList() : source;
        String title = ((Heading) blocks.getFirst()).text;
        String fileName = file.getFileName().toString();
        Sheet sheet = new Sheet(sheetName(fileName.substring(0, 3) + title), columnWidths(blocks));
        String url = GITHUB + document.folder + "/" + fileName;

        sheet.addLine(Style.TITLE, Markdown.plain(title));
        sheet.addLink("← 表紙に戻る", "#" + COVER);
        Block previous = null;
        for (Block block : blocks.subList(1, blocks.size())) {
            boolean isListContinued = previous instanceof Text && block instanceof Text t && !t.marker.isEmpty();
            if (!isListContinued && !(previous instanceof Heading)) {
                sheet.blank();
            }
            switch (block) {
                case Heading h ->
                    sheet.addWide(headingStyle(h.level), 0, List.of(new Run(Markdown.plain(h.text), false, false)));
                case Text t -> {
                    String marker = t.marker.isEmpty() || t.marker.equals("・") ? t.marker : t.marker + " ";
                    sheet.addWide(Style.TEXT, t.indent, Markdown.inline(marker + t.text));
                }
                case Code c -> addCode(sheet, c, url);
                case Table t -> addTable(sheet, t);
            }
            previous = block;
        }
        return sheet;
    }

    static Style headingStyle(int level) {
        return switch (level) {
            case 1, 2 -> Style.HEADING2;
            case 3 -> Style.HEADING3;
            default -> Style.HEADING4;
        };
    }

    /** シート名に使えない文字を除き、31文字までにする（Excelの決まり） */
    static String sheetName(String title) {
        String name = Markdown.plain(title).replace("確認項目: ", "").replaceAll("[\\[\\]:*?/\\\\']", "");
        return name.substring(0, Math.min(31, name.length()));
    }

    /** 確認項目の表に、結果を書き込む欄を足す。ほかの表はそのまま返す */
    static Block withResults(Block block) {
        if (!(block instanceof Table table) || !table.rows.getFirst().contains("期待する結果")) {
            return block;
        }
        List<List<String>> rows = new ArrayList<>();
        for (List<String> row : table.rows) {
            List<String> added = rows.isEmpty() ? RESULT_COLUMNS : List.of("", "", "");
            rows.add(Stream.concat(row.stream(), added.stream()).toList());
        }
        return new Table(rows);
    }

    static void addCode(Sheet sheet, Code code, String url) {
        if (code.language.equals("mermaid")) {
            sheet.addLink("図（Mermaid）: GitHubで図として見る", url);
        }
        for (String line : code.lines) {
            sheet.addWide(Style.CODE, 0, List.of(new Run(asciiFrame(line), false, false)));
        }
    }

    /** けい線の文字を半角の記号に変える。日本語の等幅の書体では全角の幅になり、図がずれるため */
    static String asciiFrame(String line) {
        return line.replaceAll("[┌┐└┘├┤┬┴┼]", "+").replace('─', '-').replace('│', '|');
    }

    static void addTable(Sheet sheet, Table table) {
        int firstRow = sheet.nextRow();
        int columns = table.rows.getFirst().size();
        for (int r = 0; r < table.rows.size(); r++) {
            List<String> row = table.rows.get(r);
            Cell[] cells = new Cell[columns];
            for (int c = 0; c < columns; c++) {
                // 列の少ない表は、最後の列を右端まで広げる
                int last = c == columns - 1 ? sheet.lastColumn() : c + 1;
                Style style = r == 0 ? Style.TABLE_HEAD : Style.TABLE_CELL;
                cells[c] = new Cell(c + 1, last, style, 0, Markdown.inline(c < row.size() ? row.get(c) : ""));
            }
            sheet.add(cells);
        }
        int result = table.rows.getFirst().indexOf(RESULT_COLUMNS.getFirst());
        if (result >= 0 && table.rows.getFirst().containsAll(RESULT_COLUMNS) && table.rows.size() > 1) {
            sheet.resultRanges.add(
                    Xlsx.ref(firstRow + 1, result + 1) + ":" + Xlsx.ref(sheet.nextRow() - 1, result + 1));
        }
    }

    static final int MAX_COLUMN_WIDTH = 42;
    static final int MIN_SHEET_WIDTH = 110;

    /** シートの中のすべての表に合う列の幅を決める。先頭はA列（余白） */
    static int[] columnWidths(List<Block> blocks) {
        List<Table> tables =
                blocks.stream().filter(Table.class::isInstance).map(Table.class::cast).toList();
        int columns = tables.stream().mapToInt(t -> t.rows.getFirst().size()).max().orElse(1);
        int[] widths = new int[columns + 1];
        Arrays.fill(widths, 8);
        widths[0] = 2;
        for (Table table : tables) {
            int size = table.rows.getFirst().size();
            for (List<String> row : table.rows) {
                for (int c = 0; c < Math.min(size, row.size()); c++) {
                    // 右端まで広げる列は、幅を決めるときに数えない
                    boolean isStretched = c == size - 1 && size < columns;
                    int width = switch (row.get(c)) {
                        case "実施日" -> 12;
                        case "備考" -> 24;
                        default -> textWidth(Markdown.plain(row.get(c))) + 3;
                    };
                    if (!isStretched) {
                        widths[c + 1] = Math.max(widths[c + 1], Math.min(MAX_COLUMN_WIDTH, width));
                    }
                }
            }
        }
        int shortage = MIN_SHEET_WIDTH - Arrays.stream(widths).sum();
        widths[columns] += Math.max(0, shortage);
        return widths;
    }

    /** 半角を1、全角を2とした文字の幅 */
    static int textWidth(String text) {
        return text.codePoints().map(c -> c < 0x2000 || (c >= 0xFF61 && c <= 0xFF9F) ? 1 : 2).sum();
    }

    /** 折り返した後の行数。単語の途中で折り返さない分の余裕を、1割みておく */
    static int lineCount(String text, int width) {
        return Arrays.stream(text.split("\n", -1))
                .mapToInt(line -> Math.max(1, (int) Math.ceil(textWidth(line) * 1.1 / Math.max(1, width))))
                .sum();
    }

    // ---- 画面のモック ----

    static final Path MOCK = Path.of("doc/02_basic_design/mock");

    /** A4の縦の1ページに、見出しと一緒に収まる大きさ（ピクセル） */
    static final int PICTURE_WIDTH = 880;
    static final int PICTURE_HEIGHT = 1140;

    /**
     * 画面のモックを撮影して、1枚のシートにまとめる。画面の一覧は、モックのREADMEの表から取る。
     *
     * <p>撮影できないときは、理由を表示してシートを作らない。ほかの設計書は出力できるようにするため。
     */
    static Optional<Sheet> mockSheet(int number) throws IOException {
        Optional<Path> browser = Browser.find();
        if (browser.isEmpty()) {
            System.err.println("画面のモックは入れていません（EdgeもChromeも見つからないため）");
            return Optional.empty();
        }
        Sheet sheet = new Sheet("%02d_画面のモック".formatted(number), new int[] {2, 126});
        sheet.isPortrait = true;
        sheet.addLine(Style.TITLE, "画面のモック");
        sheet.addLink("← 表紙に戻る", "#" + COVER);
        sheet.addWide(Style.TEXT, 0, Markdown.inline("実装の前に作った見本。店名、金額、取り込み元は、すべて架空のもの。"));
        Pattern screen = Pattern.compile("\\| *(.+?) *\\| *(.+?) *\\| *\\[(.+?\\.html)].*");
        try (Browser camera = new Browser(browser.get())) {
            for (String line : Files.readAllLines(MOCK.resolve("README.md"))) {
                Matcher m = screen.matcher(line);
                if (!m.matches()) {
                    continue;
                }
                String title = (m.group(1).equals("-") ? "" : m.group(1) + " ") + m.group(2);
                BufferedImage image = camera.capture(m.group(3));
                double scale =
                        Math.min((double) PICTURE_WIDTH / image.getWidth(), (double) PICTURE_HEIGHT / image.getHeight());
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(image, "png", png);
                sheet.blank();
                if (!sheet.pictures.isEmpty()) {
                    sheet.pageBreaks.add(sheet.nextRow() - 1);
                }
                sheet.addWide(Style.HEADING2, 0, List.of(new Run(title, false, false)));
                sheet.addPicture(
                        title, png.toByteArray(), (int) (image.getWidth() * scale), (int) (image.getHeight() * scale));
            }
        } catch (IOException e) {
            System.err.println("画面のモックは入れていません（撮影に失敗: " + e.getMessage() + "）");
            return Optional.empty();
        }
        return Optional.of(sheet);
    }

    /** PCにあるブラウザを画面に出さずに動かし、モックを撮影する */
    static class Browser implements AutoCloseable {
        private static final int WIDTH = 1200;
        /** 1より大きくして、拡大しても文字が読めるようにする */
        private static final double SCALE = 1.5;
        private static final Pattern SIZE = Pattern.compile("data-size=\"(\\d+),(\\d+)\"");

        private final Path program;
        private final Path work = Files.createTempDirectory("zenigraph-mock");

        /** モックを一時的なフォルダに写し、ページの高さを書き出す処理を足す。元のモックは変えない */
        Browser(Path program) throws IOException {
            this.program = program;
            try (Stream<Path> files = Files.list(MOCK)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    Path copy = Files.copy(file, work.resolve(file.getFileName().toString()));
                    if (copy.toString().endsWith(".html")) {
                        Files.writeString(copy, """
                                <script>addEventListener("load", () => {
                                  const root = document.documentElement;
                                  root.dataset.size = root.scrollHeight + "," + innerHeight;
                                });</script>""", StandardOpenOption.APPEND);
                    }
                }
            }
        }

        /** 使えるブラウザを探す。WindowsにはEdgeが初めから入っている */
        static Optional<Path> find() {
            List<String> places = new ArrayList<>();
            for (String folder : List.of("ProgramFiles(x86)", "ProgramFiles", "LocalAppData")) {
                String root = System.getenv(folder);
                if (root != null) {
                    places.add(root + "/Microsoft/Edge/Application/msedge.exe");
                    places.add(root + "/Google/Chrome/Application/chrome.exe");
                }
            }
            places.add("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome");
            places.add("/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge");
            places.add("/usr/bin/google-chrome");
            places.add("/usr/bin/chromium");
            places.add("/opt/pw-browsers/chromium");
            return places.stream().map(Path::of).filter(Files::isRegularFile).findFirst();
        }

        /** 1つの画面の、上から下までを撮影する */
        BufferedImage capture(String file) throws IOException {
            int trial = 800;
            Matcher size = SIZE.matcher(run(file, trial, "--dump-dom"));
            if (!size.find()) {
                throw new IOException(file + " の高さが分からない");
            }
            int height = Integer.parseInt(size.group(1));
            // 指定した高さから、ブラウザの枠の分が引かれることがあるため、足しておく
            int frame = trial - Integer.parseInt(size.group(2));
            Path png = work.resolve(file + ".png");
            run(file, height + frame, "--screenshot=" + png);
            BufferedImage image = Files.exists(png) ? ImageIO.read(png.toFile()) : null;
            if (image == null) {
                throw new IOException(file + " の画像ができない");
            }
            return image.getSubimage(0, 0, image.getWidth(), Math.min(image.getHeight(), (int) (height * SCALE)));
        }

        private String run(String file, int height, String action) throws IOException {
            List<String> command = new ArrayList<>(List.of(
                    program.toString(),
                    "--headless",
                    "--disable-gpu",
                    "--hide-scrollbars",
                    "--no-first-run",
                    "--lang=ja",
                    // モックは手元のファイルだけで表示できる。ブラウザ自身の更新の確認なども含め、外と通信させない
                    "--disable-background-networking",
                    "--disable-component-update",
                    "--host-resolver-rules=MAP * ~NOTFOUND",
                    "--no-proxy-server",
                    // 普段使っているブラウザの設定や、開いている画面に影響しないようにする
                    "--user-data-dir=" + work.resolve("profile"),
                    "--force-device-scale-factor=" + SCALE,
                    "--window-size=" + WIDTH + "," + height,
                    "--virtual-time-budget=2000",
                    action));
            if (System.getProperty("user.name").equals("root")) {
                // クラウドの環境では管理者で動くため、付けないとブラウザが起動しない。開くのは手元のモックだけ
                command.add("--no-sandbox");
            }
            command.add(work.resolve(file).toUri().toString());
            Path output = work.resolve("output.txt");
            ProcessBuilder builder = new ProcessBuilder(command)
                    .redirectOutput(output.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            // Linuxでは、日付やファイルの欄を日本語にするために必要
            builder.environment().put("LANGUAGE", "ja");
            Process process = builder.start();
            try {
                if (!process.waitFor(30, TimeUnit.SECONDS)) {
                    throw new IOException(file + " の撮影が30秒で終わらない");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("撮影が中断された", e);
            } finally {
                // 時間切れのときに、ブラウザが起動した別の処理も残さない
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            return Files.readString(output);
        }

        /**
         * 一時的なフォルダを消す。撮影が終わっても、ブラウザの残りの処理がファイルを使っていることがあるため、少し待って繰り返す。
         *
         * <p>消せなくても例外にしない。撮影した画像を捨てたり、ほかの資料の出力を止めたりしないため。
         */
        @Override
        public void close() {
            for (int i = 0; i < 10; i++) {
                if (delete(work)) {
                    return;
                }
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            System.err.println("一時フォルダが残りました。手で消してかまいません: " + work);
        }

        /** 中身ごと消す。途中でほかの処理がファイルを消しても、止まらずに続ける */
        private static boolean delete(Path path) {
            // リンクの先は、このフォルダの外のことがあるため、たどらない
            File[] children = Files.isSymbolicLink(path) ? null : path.toFile().listFiles();
            if (children != null) {
                for (File child : children) {
                    delete(child.toPath());
                }
            }
            try {
                Files.deleteIfExists(path);
                return true;
            } catch (IOException e) {
                return false;
            }
        }
    }

    // ---- xlsxの書き出し ----

    static class Xlsx {
        private static final String HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
        private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
        private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        private static final String PACKAGE = "http://schemas.openxmlformats.org/package/2006/";
        private static final String DRAWING_TYPE = "<Override PartName=\"/xl/drawings/drawing%d.xml\" "
                + "ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/>";

        /** シートから画像の置き場所を指す番号。リンクの番号と重ならない大きな数にする */
        private static final int DRAWING_ID = 9999;

        private static final String FONT = "游ゴシック";
        private static final String CODE_FONT = "ＭＳ ゴシック";

        static void write(ZipOutputStream zip, List<Sheet> sheets) throws IOException {
            Map<String, String> parts = new LinkedHashMap<>();
            Map<String, byte[]> pictures = new LinkedHashMap<>();
            StringBuilder types = new StringBuilder();
            StringBuilder names = new StringBuilder();
            StringBuilder relations = new StringBuilder();
            for (int i = 1; i <= sheets.size(); i++) {
                Sheet sheet = sheets.get(i - 1);
                types.append(type("/xl/worksheets/sheet" + i + ".xml", "worksheet"));
                names.append("<sheet name=\"%s\" sheetId=\"%d\" r:id=\"rId%d\"/>".formatted(escape(sheet.name), i, i));
                relations.append(relation(i, "worksheet", "worksheets/sheet" + i + ".xml", ""));
                parts.put("xl/worksheets/sheet" + i + ".xml", sheet(sheet, i == 1));
                String related = externalLinks(sheet);
                if (!sheet.pictures.isEmpty()) {
                    related += relation(DRAWING_ID, "drawing", "../drawings/drawing" + i + ".xml", "");
                    types.append(DRAWING_TYPE.formatted(i));
                    parts.put("xl/drawings/drawing" + i + ".xml", drawing(sheet.pictures));
                    StringBuilder images = new StringBuilder();
                    for (int p = 1; p <= sheet.pictures.size(); p++) {
                        String image = "media/image" + i + "_" + p + ".png";
                        images.append(relation(p, "image", "../" + image, ""));
                        pictures.put("xl/" + image, sheet.pictures.get(p - 1).png);
                    }
                    parts.put("xl/drawings/_rels/drawing" + i + ".xml.rels", relations(images.toString()));
                }
                if (!related.isEmpty()) {
                    parts.put("xl/worksheets/_rels/sheet" + i + ".xml.rels", relations(related));
                }
            }
            relations.append(relation(sheets.size() + 1, "styles", "styles.xml", ""));
            parts.put("xl/workbook.xml", "<workbook xmlns=\"%s\" xmlns:r=\"%s\"><sheets>%s</sheets></workbook>"
                    .formatted(MAIN, REL, names));
            parts.put("xl/_rels/workbook.xml.rels", relations(relations.toString()));
            parts.put("xl/styles.xml", styles());
            parts.put("_rels/.rels", relations(relation(1, "officeDocument", "xl/workbook.xml", "")));

            put(zip, "[Content_Types].xml", """
                    <Types xmlns="%scontent-types"><Default Extension="rels" \
                    ContentType="application/vnd.openxmlformats-package.relationships+xml"/>\
                    <Default Extension="xml" ContentType="application/xml"/>\
                    <Default Extension="png" ContentType="image/png"/>%s%s%s</Types>"""
                    .formatted(PACKAGE, type("/xl/workbook.xml", "sheet.main"), type("/xl/styles.xml", "styles"), types));
            for (Map.Entry<String, String> part : parts.entrySet()) {
                put(zip, part.getKey(), part.getValue());
            }
            for (Map.Entry<String, byte[]> picture : pictures.entrySet()) {
                put(zip, picture.getKey(), picture.getValue());
            }
        }

        /** 画像の置き場所。大きさの単位は、1ピクセルを9525とする決まり */
        private static String drawing(List<Picture> pictures) {
            StringBuilder xml = new StringBuilder("""
                    <xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" \
                    xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="%s">""".formatted(REL));
            for (int i = 1; i <= pictures.size(); i++) {
                Picture picture = pictures.get(i - 1);
                String size = "cx=\"%d\" cy=\"%d\"".formatted(picture.width * 9525L, picture.height * 9525L);
                xml.append("""
                        <xdr:oneCellAnchor><xdr:from><xdr:col>1</xdr:col><xdr:colOff>0</xdr:colOff>\
                        <xdr:row>%d</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from><xdr:ext %s/><xdr:pic>\
                        <xdr:nvPicPr><xdr:cNvPr id="%d" name="%s" descr="%4$s"/><xdr:cNvPicPr/></xdr:nvPicPr>\
                        <xdr:blipFill><a:blip r:embed="rId%5$d"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>\
                        <xdr:spPr><a:xfrm><a:off x="0" y="0"/><a:ext %2$s/></a:xfrm>\
                        <a:prstGeom prst="rect"><a:avLst/></a:prstGeom></xdr:spPr></xdr:pic><xdr:clientData/>\
                        </xdr:oneCellAnchor>""".formatted(picture.row - 1, size, i + 1, escape(picture.name), i));
            }
            return xml.append("</xdr:wsDr>").toString();
        }

        private static void put(ZipOutputStream zip, String name, String xml) throws IOException {
            put(zip, name, (HEADER + xml).getBytes(StandardCharsets.UTF_8));
        }

        private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
            zip.closeEntry();
        }

        private static String type(String part, String kind) {
            return ("<Override PartName=\"%s\" ContentType="
                            + "\"application/vnd.openxmlformats-officedocument.spreadsheetml.%s+xml\"/>")
                    .formatted(part, kind);
        }

        private static String relations(String items) {
            return "<Relationships xmlns=\"%srelationships\">%s</Relationships>".formatted(PACKAGE, items);
        }

        private static String relation(int id, String kind, String target, String extra) {
            return "<Relationship Id=\"rId%d\" Type=\"%s/%s\" Target=\"%s\"%s/>"
                    .formatted(id, REL, kind, escape(target), extra);
        }

        /** 外のURLへのリンク。番号は、シートの中のリンクの順番に合わせる */
        private static String externalLinks(Sheet sheet) {
            StringBuilder xml = new StringBuilder();
            for (int i = 0; i < sheet.links.size(); i++) {
                String target = sheet.links.get(i).target;
                if (!target.startsWith("#")) {
                    xml.append(relation(i + 1, "hyperlink", target, " TargetMode=\"External\""));
                }
            }
            return xml.toString();
        }

        /** シートのXML。中の要素は、決められた順番に並べないと、Excelで開けない */
        private static String sheet(Sheet sheet, boolean isSelected) {
            StringBuilder xml = new StringBuilder();
            xml.append("<worksheet xmlns=\"%s\" xmlns:r=\"%s\">".formatted(MAIN, REL));
            xml.append("<sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>");
            xml.append("<sheetViews><sheetView showGridLines=\"0\"%s workbookViewId=\"0\"/></sheetViews>"
                    .formatted(isSelected ? " tabSelected=\"1\"" : ""));
            xml.append("<sheetFormatPr defaultRowHeight=\"15\"/><cols>");
            for (int i = 0; i < sheet.widths.length; i++) {
                xml.append("<col min=\"%d\" max=\"%d\" width=\"%d\" customWidth=\"1\"/>"
                        .formatted(i + 1, i + 1, sheet.widths[i]));
            }
            xml.append("</cols><sheetData>").append(String.join("", sheet.rows)).append("</sheetData>");
            if (!sheet.merges.isEmpty()) {
                xml.append("<mergeCells count=\"%d\">".formatted(sheet.merges.size()));
                sheet.merges.forEach(m -> xml.append("<mergeCell ref=\"" + m + "\"/>"));
                xml.append("</mergeCells>");
            }
            if (!sheet.resultRanges.isEmpty()) {
                xml.append(("<dataValidations count=\"1\"><dataValidation type=\"list\" allowBlank=\"1\" "
                                + "showErrorMessage=\"1\" sqref=\"%s\"><formula1>\"OK,NG,未実施,対象外\"</formula1>"
                                + "</dataValidation></dataValidations>")
                        .formatted(String.join(" ", sheet.resultRanges)));
            }
            xml.append("<hyperlinks>");
            for (int i = 0; i < sheet.links.size(); i++) {
                Link link = sheet.links.get(i);
                String target = link.target.startsWith("#")
                        ? "location=\"'" + escape(link.target.substring(1)) + "'!A1\""
                        : "r:id=\"rId" + (i + 1) + "\"";
                xml.append("<hyperlink ref=\"%s\" %s/>".formatted(link.ref, target));
            }
            xml.append("</hyperlinks>");
            xml.append("<pageMargins left=\"0.4\" right=\"0.4\" top=\"0.5\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/>");
            // A4。幅は1ページに収め、縦は必要なだけ使う
            xml.append("<pageSetup paperSize=\"9\" orientation=\"%s\" fitToWidth=\"1\" fitToHeight=\"0\"/>"
                    .formatted(sheet.isPortrait ? "portrait" : "landscape"));
            xml.append("<headerFooter><oddFooter>&amp;L&amp;A&amp;R&amp;P / &amp;N</oddFooter></headerFooter>");
            if (!sheet.pageBreaks.isEmpty()) {
                int count = sheet.pageBreaks.size();
                xml.append("<rowBreaks count=\"%d\" manualBreakCount=\"%1$d\">".formatted(count));
                sheet.pageBreaks.forEach(r -> xml.append("<brk id=\"%d\" max=\"16383\" man=\"1\"/>".formatted(r)));
                xml.append("</rowBreaks>");
            }
            if (!sheet.pictures.isEmpty()) {
                xml.append("<drawing r:id=\"rId" + DRAWING_ID + "\"/>");
            }
            return xml.append("</worksheet>").toString();
        }

        /** 1つのセルのXML。結合するときは、けい線が途切れないよう、残りのセルにも同じ見た目を付ける */
        static String cell(int row, Cell cell) {
            StringBuilder xml = new StringBuilder();
            int style = styleNumber(cell.style, cell.indent);
            xml.append("<c r=\"%s\" s=\"%d\"".formatted(ref(row, cell.column), style));
            if (cell.runs.isEmpty()) {
                xml.append("/>");
            } else {
                xml.append(" t=\"inlineStr\"><is>");
                cell.runs.forEach(run -> xml.append(run(run)));
                xml.append("</is></c>");
            }
            for (int c = cell.column + 1; c <= cell.lastColumn; c++) {
                xml.append("<c r=\"%s\" s=\"%d\"/>".formatted(ref(row, c), style));
            }
            return xml.toString();
        }

        private static String run(Run run) {
            String font = "";
            if (run.bold || run.code) {
                font = "<rPr>%s<sz val=\"10\"/><color rgb=\"%s\"/><rFont val=\"%s\"/></rPr>"
                        .formatted(run.bold ? "<b/>" : "", run.code ? "FF1F4E79" : "FF000000", run.code ? CODE_FONT : FONT);
            }
            return "<r>%s<t xml:space=\"preserve\">%s</t></r>".formatted(font, escape(run.text));
        }

        /** 列の番号（0がA列）と行の番号を、「B3」の形にする。表の列は26より少ない */
        static String ref(int row, int column) {
            return (char) ('A' + column) + String.valueOf(row);
        }

        private static final int MAX_INDENT = 5;

        /** TEXTの字下げは、段数ごとの見た目を、ほかの見た目の後ろに並べている */
        private static int styleNumber(Style style, int indent) {
            return style == Style.TEXT && indent > 0
                    ? Style.values().length + Math.min(indent, MAX_INDENT) - 1
                    : style.ordinal();
        }

        private static String styles() {
            StringBuilder formats = new StringBuilder();
            for (Style style : Style.values()) {
                formats.append(switch (style) {
                    case NORMAL -> format(0, 0, 0, "");
                    case TITLE -> format(1, 0, 0, "vertical=\"center\"");
                    case HEADING2 -> format(2, 0, 2, "vertical=\"center\"");
                    case HEADING3, HEADING4 -> format(3, 0, 0, "vertical=\"center\"");
                    case TEXT -> format(0, 0, 0, "vertical=\"top\" wrapText=\"1\"");
                    case TABLE_HEAD -> format(4, 2, 1, "vertical=\"center\" wrapText=\"1\"");
                    case TABLE_CELL -> format(0, 0, 1, "vertical=\"top\" wrapText=\"1\"");
                    case CODE -> format(5, 3, 0, "vertical=\"top\" wrapText=\"1\"");
                    case LINK -> format(6, 0, 0, "vertical=\"center\"");
                });
            }
            for (int indent = 1; indent <= MAX_INDENT; indent++) {
                formats.append(format(0, 0, 0, "horizontal=\"left\" vertical=\"top\" wrapText=\"1\" indent=\"" + indent + "\""));
            }
            String side = "<%s style=\"thin\"><color rgb=\"FFBFBFBF\"/></%s>";
            String box = Stream.of("left", "right", "top", "bottom").map(s -> side.formatted(s, s)).collect(Collectors.joining());
            return ("<styleSheet xmlns=\"%s\"><fonts count=\"7\">%s</fonts><fills count=\"4\">"
                            + "<fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>"
                            + "%s%s</fills><borders count=\"3\"><border><left/><right/><top/><bottom/></border>"
                            + "<border>%s</border><border><left/><right/><top/><bottom style=\"medium\"><color rgb=\"FF2E7D5B\"/></bottom></border></borders>"
                            + "<cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"%d\">%s</cellXfs>"
                            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
                    .formatted(
                            MAIN,
                            font("", 10, "FF000000", FONT)
                                    + font("<b/>", 18, "FF1B4D38", FONT)
                                    + font("<b/>", 14, "FF1B4D38", FONT)
                                    + font("<b/>", 11, "FF1B4D38", FONT)
                                    + font("<b/>", 10, "FF000000", FONT)
                                    + font("", 10, "FF333333", CODE_FONT)
                                    + font("<u/>", 10, "FF0563C1", FONT),
                            fill("FFDDEFE6"),
                            fill("FFF3F3F3"),
                            box,
                            Style.values().length + MAX_INDENT,
                            formats);
        }

        private static String font(String decoration, int size, String color, String name) {
            return "<font>%s<sz val=\"%d\"/><color rgb=\"%s\"/><name val=\"%s\"/></font>"
                    .formatted(decoration, size, color, name);
        }

        private static String fill(String color) {
            return "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"%s\"/></patternFill></fill>".formatted(color);
        }

        private static String format(int font, int fill, int border, String alignment) {
            return ("<xf fontId=\"%d\" fillId=\"%d\" borderId=\"%d\" applyFont=\"1\" applyFill=\"1\" "
                            + "applyBorder=\"1\" applyAlignment=\"1\"><alignment %s/></xf>")
                    .formatted(font, fill, border, alignment);
        }

        /** XMLの記号を置き換える。XMLに書けない制御文字は除く */
        static String escape(String text) {
            return text.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "")
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;");
        }
    }
}
