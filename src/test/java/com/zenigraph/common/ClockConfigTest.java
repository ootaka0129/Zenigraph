package com.zenigraph.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ClockConfigTest {

    // T-C34。月初の0時30分の「今月」は EntryListTest で確かめる
    @Test
    void 実際に使う時計は日本時間に固定されている() {
        assertThat(new ClockConfig().clock().getZone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    }
}
