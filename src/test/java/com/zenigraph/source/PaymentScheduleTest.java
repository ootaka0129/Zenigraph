package com.zenigraph.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaymentScheduleTest {

    // T-S51。詳細設計の5章の表の順
    @ParameterizedTest
    @CsvSource({
        "20, 1, 5, 2030-04-20, 2030-05-05",
        "20, 1, 5, 2030-04-21, 2030-06-05",
        "20, 1, 5, 2030-12-21, 2031-02-05",
        "31, 1, 20, 2030-04-30, 2030-05-20",
        "31, 1, 20, 2030-05-01, 2030-06-20",
        "31, 1, 20, 2030-12-31, 2031-01-20",
        "31, 1, 20, 2030-02-28, 2030-03-20",
        "30, 0, 31, 2030-02-28, 2030-02-28",
        "30, 0, 31, 2032-02-29, 2032-02-29",
        "30, 0, 31, 2030-01-31, 2030-02-28",
        "30, 0, 31, 2030-03-31, 2030-04-30",
        "20, 1, 31, 2030-01-20, 2030-02-28",
        "20, 2, 31, 2031-12-10, 2032-02-29",
    })
    void 利用日から支払月と支払日を計算する(
            int closingDay,
            int paymentMonthOffset,
            int paymentDay,
            LocalDate usedOn,
            LocalDate paidOn) {
        PaymentSchedule schedule = new PaymentSchedule(closingDay, paymentMonthOffset, paymentDay);

        YearMonth paymentMonth = schedule.paymentMonthOf(usedOn);

        assertThat(paymentMonth).isEqualTo(YearMonth.from(paidOn));
        assertThat(schedule.paymentDateIn(paymentMonth)).isEqualTo(paidOn);
    }
}
