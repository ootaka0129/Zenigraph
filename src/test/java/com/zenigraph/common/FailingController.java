package com.zenigraph.common;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/** エラーを起こすための、テスト専用のController。ログの文字コードによらず探せるよう、値は英数字にする。 */
@TestComponent
@Controller
public class FailingController {

    private final JdbcClient jdbc;

    public FailingController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/test/exception")
    public String exception() {
        throw new IllegalStateException("SAMPLE-SHOP 98765");
    }

    @GetMapping("/test/broken-page")
    public String brokenPage(Model model) {
        model.addAttribute("failing", new Failing());
        return "test/broken";
    }

    public static class Failing {
        public String value() {
            throw new IllegalStateException("SAMPLE-SHOP 98765");
        }
    }

    /** 手入力の金額の制約に違反させる。 */
    @GetMapping({"/test/violation", "/api/test/violation"})
    @ResponseBody
    public String violation() {
        jdbc.sql(
                        """
                        INSERT INTO entries (entry_type, used_on, paid_on, amount, shop_name,
                            payment_method, category_id, note)
                        VALUES ('EXPENSE', '2030-04-13', '2030-04-13', -98765, :shopName, 'CASH',
                            (SELECT min(id) FROM categories), :note)
                        """)
                .param("shopName", "SAMPLE-SHOP")
                .param("note", "SAMPLE-NOTE")
                .update();
        return "";
    }

    @GetMapping("/test/query")
    @ResponseBody
    public String query() {
        return jdbc.sql("SELECT 'つながりました'").query(String.class).single();
    }

    @Transactional
    @GetMapping("/test/query-in-transaction")
    @ResponseBody
    public String queryInTransaction() {
        return query();
    }
}
