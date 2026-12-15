package com.campus.activities.dashboard;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class DashboardController {

    @GetMapping({"/admin/dashboard", "/admin/statistics"})
    String dashboard(HttpServletRequest request, Model model) {
        boolean statistics = request.getRequestURI().endsWith("/statistics");
        model.addAttribute("activeSection", statistics ? "statistics" : "dashboard");
        model.addAttribute("heading", statistics ? "数据统计" : "工作台");
        return "admin/dashboard";
    }
}
