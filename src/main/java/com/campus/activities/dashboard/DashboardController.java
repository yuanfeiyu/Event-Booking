package com.campus.activities.dashboard;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    @GetMapping("/admin/dashboard")
    String dashboard(Model model) throws JsonProcessingException {
        model.addAttribute("activeSection", "dashboard");
        model.addAttribute("heading", "工作台");
        var overview = query.read();
        model.addAttribute("overview", overview);
        model.addAttribute("trend", json.writeValueAsString(overview.trend()));
        model.addAttribute("types", json.writeValueAsString(overview.types()));
        return "admin/dashboard";
    }
}
