package com.zenigraph.source;

import static org.assertj.core.api.Assertions.assertThat;

import com.zenigraph.support.WebTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class SourceServiceTest extends WebTest {

    private static final long UNKNOWN_ID = 999999;

    @Autowired private SourceService sourceService;

    @Test
    void 取り込み元があれば_その内容を返す() {
        data.source("カードA");
        long id = data.source("カードB");

        assertThat(sourceService.find(id)).map(ImportSource::name).contains("カードB");
    }

    @Test
    void 取り込み元がなければ_404にせず空を返す() {
        data.source("カードA");

        assertThat(sourceService.find(UNKNOWN_ID)).isEmpty();
    }
}
