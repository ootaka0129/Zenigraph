package com.zenigraph.home;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final DatabaseMapper databaseMapper;

    public HomeController(DatabaseMapper databaseMapper) {
        this.databaseMapper = databaseMapper;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("databaseVersion", databaseMapper.findVersion());
        return "home";
    }
}
