package com.usedcar.platform.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 仅回退页面路由，不覆盖 API 和静态资源。 */
@Controller
public class SpaController {
    @GetMapping({"/login", "/dashboard", "/vehicles", "/inspections",
            "/inspections/{id}/fill", "/approvals", "/reports/{reportNo}",
            "/statistics", "/audit", "/report-center", "/intentions", "/disputes", "/verify"})
    public String index() {
        return "forward:/index.html";
    }
}
