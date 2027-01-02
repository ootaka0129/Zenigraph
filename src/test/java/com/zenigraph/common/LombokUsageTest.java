package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LombokUsageTest {

    private static final Path ROOT = Path.of("src");

    /** Lombokの機能の名前。まとめて読み込む {@code lombok.*} や、import せずに書いたものも見つける */
    private static final Pattern LOMBOK = Pattern.compile("\\blombok\\.([\\w.]+|\\*)");

    /** 共通の決まり「Javaの書き方」で、使ってよいとしたもの */
    private static final Set<String> ALLOWED =
            Set.of("RequiredArgsConstructor", "AccessLevel", "Getter", "Setter");

    // T-C37
    @Test
    void 決めたLombokの機能だけを使っている() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(ROOT)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                // このテストには、調べる名前そのものが書かれているため除く
                if (file.endsWith("LombokUsageTest.java")) {
                    continue;
                }
                Matcher matcher = LOMBOK.matcher(Files.readString(file));
                while (matcher.find()) {
                    if (!ALLOWED.contains(matcher.group(1))) {
                        violations.add(ROOT.relativize(file) + " -> " + matcher.group());
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
