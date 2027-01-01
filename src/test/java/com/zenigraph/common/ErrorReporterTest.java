package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

@ExtendWith(OutputCaptureExtension.class)
class ErrorReporterTest {

    private final ErrorReporter errorReporter = new ErrorReporter();

    // T-C24
    @Test
    void 予期しない例外は_クラス名と発生した場所を残し_メッセージを残さない(CapturedOutput output) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/entries/5");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/entries/{id}");
        Exception exception =
                new IllegalStateException("SAMPLE-SHOP", new IllegalArgumentException("98765"));

        assertThat(errorReporter.report(request, exception)).isEqualTo(500);

        assertThat(output)
                .contains("ERROR", "500 POST /entries/{id}")
                .contains("IllegalStateException", "IllegalArgumentException")
                .contains("ErrorReporterTest.java:")
                .doesNotContain("SAMPLE-SHOP", "98765", "/entries/5");
    }

    @ParameterizedTest
    @CsvSource({"08001, 503", "57P03, 503", "23514, 500"})
    void データベースにつながらない例外だけを503にする(String sqlState, int expected, CapturedOutput output) {
        Exception exception = new RuntimeException(new SQLException("SECRET", sqlState));

        assertThat(errorReporter.report(new MockHttpServletRequest(), exception))
                .isEqualTo(expected);

        assertThat(output).doesNotContain("SECRET");
        if (expected == 503) {
            assertThat(output).contains("WARN", "SQLState=" + sqlState);
        }
    }
}
