package com.zenigraph.entry;

import com.zenigraph.category.EntryType;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ShopController {

    private final EntryService entryService;

    public ShopController(EntryService entryService) {
        this.entryService = entryService;
    }

    @GetMapping("/api/shops")
    public List<String> shops(@RequestParam EntryType type) {
        return entryService.findShopNames(type);
    }
}
