package com.zenigraph.common;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 「今日」と「今月」を求める時計。PCやDockerの時刻の設定に影響されないよう、日本時間に固定する。 */
@Configuration
public class ClockConfig {

    /** 日本時間の時計を作る。テストでは、日付を固定した時計に入れ替える。 */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Tokyo"));
    }
}
