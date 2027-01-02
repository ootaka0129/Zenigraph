package com.zenigraph.home;

import com.zenigraph.common.Months;
import com.zenigraph.csvimport.ImportService;
import com.zenigraph.entry.Basis;
import java.time.Clock;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** ホームの画面。3つの表は枠だけを返し、中身は、画面を開いた後に {@code home.js} が {@link SummaryController} から取得する。 */
@Controller
@RequiredArgsConstructor
public class HomeController {

    private final SummaryService summaryService;
    private final ImportService importService;
    private final Clock clock;

    /**
     * ホームを表示する。明細も取り込み元もなければ、手入力と取り込み元の設定への案内だけを表示する。
     *
     * <p>基準の初期値を変えるときは、{@code home.js} の {@code DEFAULT_BASES} も変える。
     *
     * @param month null なら今月とする
     * @param balance 月の収支の基準
     * @param category カテゴリ別の支出の基準
     * @param trend 推移の基準
     * @param trendCategoryId 推移を絞り込む支出のカテゴリ。null なら絞り込まない。存在しないか、収入のカテゴリなら404にする
     * @param trendBefore 絞り込む前の推移の基準。{@code home.js} だけが使う。ここでは、正しくない値を400にするために受け取る
     */
    @GetMapping("/")
    public String home(
            @RequestParam(required = false) YearMonth month,
            @RequestParam(defaultValue = "PAID") Basis balance,
            @RequestParam(defaultValue = "USED") Basis category,
            @RequestParam(defaultValue = "PAID") Basis trend,
            @RequestParam(required = false) Long trendCategoryId,
            @RequestParam(defaultValue = "PAID") Basis trendBefore,
            Model model) {
        if (trendCategoryId != null) {
            summaryService.getExpenseCategory(trendCategoryId);
        }
        boolean hasData = summaryService.hasData();
        model.addAttribute("hasData", hasData);
        if (!hasData) {
            return "home";
        }
        model.addAttribute("month", month == null ? YearMonth.now(clock) : month);
        model.addAttribute("minMonth", Months.MIN);
        model.addAttribute("maxMonth", Months.MAX);
        model.addAttribute("bases", Basis.values());
        model.addAttribute("balanceBasis", balance);
        model.addAttribute("categoryBasis", category);
        model.addAttribute("trendBasis", trend);
        model.addAttribute("importStatuses", importService.findStatuses());
        return "home";
    }
}
