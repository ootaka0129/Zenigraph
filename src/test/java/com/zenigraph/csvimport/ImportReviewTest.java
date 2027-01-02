package com.zenigraph.csvimport;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.category.Category;
import com.zenigraph.category.EntryType;
import com.zenigraph.source.ExpenseSign;
import com.zenigraph.source.ImportSource;
import com.zenigraph.source.PaymentSchedule;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ImportReviewTest {

    private static final Category FOOD = new Category(1, EntryType.EXPENSE, "食費");

    /** 20日締め、翌月5日払い。4月20日までの利用は5月、4月21日からの利用は6月の支払いになる */
    private static final ImportSource SOURCE =
            new ImportSource(
                    1,
                    "カードA",
                    "UTF-8",
                    0,
                    false,
                    0,
                    false,
                    1,
                    3,
                    2,
                    ExpenseSign.PLUS,
                    new PaymentSchedule(20, 1, 5));

    // T-I41。1つ目と2つ目は、詳細設計の4章「支払月の初期値」の表の順
    @ParameterizedTest
    @CsvSource({
        "2030-04-20, 8, 2030-04-21, 2, 2030-05",
        "2030-04-20, 3, 2030-04-21, 3, 2030-06",
        "2030-04-20, 2, 2030-04-21, 8, 2030-06",
        "2099-11-20, 1, 2099-11-20, 1, 2099-12",
        "2099-12-01, 1, 2099-12-01, 1, ",
        "2099-11-20, 1, 2099-11-21, 1, ",
    })
    void 支払月の初期値は_最も件数の多い月とし_同じなら新しい月とする(
            LocalDate usedOn,
            int count,
            LocalDate otherUsedOn,
            int otherCount,
            YearMonth expected) {
        List<ImportReview.Row> rows = new ArrayList<>();
        addRows(rows, usedOn, count);
        addRows(rows, otherUsedOn, otherCount);

        ImportReview review = new ImportReview("確認番号", SOURCE, rows, 0, null, null);

        assertThat(review.initialPaymentMonth()).isEqualTo(expected);
    }

    private static void addRows(List<ImportReview.Row> rows, LocalDate usedOn, int count) {
        for (int i = 0; i < count; i++) {
            rows.add(new ImportReview.Row(rows.size() + 1, usedOn, 1000, "見本書店", FOOD, false));
        }
    }
}
