package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 店名の候補をJSONで返す。手入力の画面で使う。 */
@RestController
public class ShopController {

    private final EntryService entryService;

    public ShopController(EntryService entryService) {
        this.entryService = entryService;
    }

    /**
     * 登録済みの明細の店名を、最後に使った日の新しい順に返す。
     *
     * @param type 区分。収入では、収入元の候補になる
     * @return 明細がなければ空の一覧
     */
    @GetMapping("/api/shops")
    public List<String> shops(@RequestParam EntryType type) {
        return entryService.findShopNames(type);
    }
}
