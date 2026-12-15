package com.campus.activities.dashboard;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class DashboardController {
    private final DashboardQuery query;

    private final ObjectMapper json;

    DashboardController(DashboardQuery query, ObjectMapper json) {
        this.json = json;
        this.query = query;
    }

    @GetMapping({"/admin/dashboard", "/admin/statistics"})
    String dashboard(HttpServletRequest request, Model model) throws JsonProcessingException {
        boolean statistics = request.getRequestURI().endsWith("/statistics");
        model.addAttribute("activeSection", statistics ? "statistics" : "dashboard");
        model.addAttribute("heading", statistics ? "数据统计" : "工作台");
        var overview = query.read();
        model.addAttribute("overview", overview);
        model.addAttribute("trend", json.writeValueAsString(overview.trend()));
        model.addAttribute("types", json.writeValueAsString(overview.types()));
        return "admin/dashboard";
    }
}
