package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PackageDependencyTest {

    private static final Path ROOT = Path.of("src/main/java/com/zenigraph");
    private static final Pattern IMPORT =
            Pattern.compile("^import (?:static )?com\\.zenigraph\\.(\\w+)\\.", Pattern.MULTILINE);

    /** 詳細設計「使ってよい向き」。common は、すべてのパッケージから使える */
    private static final Map<String, Set<String>> ALLOWED =
            Map.of(
                    "common", Set.of(),
                    "category", Set.of("common"),
                    "entry", Set.of("common", "category"),
                    "source", Set.of("common"),
                    "csvimport", Set.of("common", "source", "entry", "category"),
                    "home", Set.of("common", "csvimport", "entry", "category"));

    // T-C36
    @Test
    void パッケージを決めた向きだけに使っている() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(ROOT)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Path relative = ROOT.relativize(file);
                if (relative.getNameCount() == 1) {
                    continue;
                }
                String from = relative.getName(0).toString();
                assertThat(ALLOWED).containsKey(from);
                Matcher matcher = IMPORT.matcher(Files.readString(file));
                while (matcher.find()) {
                    String to = matcher.group(1);
                    if (!to.equals(from) && !ALLOWED.get(from).contains(to)) {
                        violations.add(relative + " -> " + to);
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
