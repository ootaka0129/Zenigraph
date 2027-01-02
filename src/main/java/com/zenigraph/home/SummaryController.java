package com.zenigraph.home;

import com.zenigraph.entry.Basis;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** ホームの3つの表の集計をJSONで返す。1つの基準だけを切り替えたときに、その表だけを取り直せるよう、表ごとにURLを分ける。 */
@RestController
@RequestMapping("/api/summary")
@RequiredArgsConstructor
public class SummaryController {

    private final SummaryService summaryService;

    /** 月の収支を返す。 */
    @GetMapping("/balance")
    public Balance balance(@RequestParam YearMonth month, @RequestParam Basis basis) {
        return summaryService.getBalance(month, basis);
    }

    /** カテゴリ別の支出を返す。 */
    @GetMapping("/categories")
    public CategoryTotals categories(@RequestParam YearMonth month, @RequestParam Basis basis) {
        return summaryService.getCategoryTotals(month, basis);
    }

    /**
     * 直近12か月の推移を返す。
     *
     * @param month 最後の月
     * @param categoryId 絞り込む支出のカテゴリ。null なら絞り込まない。存在しないか、収入のカテゴリなら404にする
     */
    @GetMapping("/trend")
    public Trend trend(
            @RequestParam YearMonth month,
            @RequestParam Basis basis,
            @RequestParam(required = false) Long categoryId) {
        return summaryService.getTrend(month, basis, categoryId);
    }
}
