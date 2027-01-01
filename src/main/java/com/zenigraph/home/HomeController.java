package com.zenigraph.home;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** ホームの画面。今は雛形で、データベースにつながっていることだけを表示する。 */
@Controller
public class HomeController {

    private final DatabaseMapper databaseMapper;

    public HomeController(DatabaseMapper databaseMapper) {
        this.databaseMapper = databaseMapper;
    }

    /** ホームを表示する。つながっていることが分かるよう、データベースのバージョンを調べて画面へ渡す。 */
    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("databaseVersion", databaseMapper.findVersion());
        return "home";
    }
}
