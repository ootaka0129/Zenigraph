package com.zenigraph.support;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** 日本時間の2030-04-01 0:30に固定した時計。UTCでは前月のため、日本時間で求めているかも確かめられる。 */
@TestConfiguration
public class FixedClock {

    @Bean
    @Primary
    Clock fixedClock() {
        return Clock.fixed(Instant.parse("2030-03-31T15:30:00Z"), ZoneId.of("Asia/Tokyo"));
    }
}
