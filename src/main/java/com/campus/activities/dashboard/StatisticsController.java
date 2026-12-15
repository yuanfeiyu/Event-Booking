package com.campus.activities.dashboard;

import java.time.Clock;
import java.time.LocalDate;

import com.campus.activities.CampusTime;
import com.campus.activities.dashboard.StatisticsRange.Option;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

@Controller
class StatisticsController {
    private final StatisticsQuery query;
    private final ObjectMapper json;
    private final Clock clock;

    StatisticsController(StatisticsQuery query, ObjectMapper json, Clock clock) {
        this.query = query;
        this.json = json;
        this.clock = clock;
    }

    @GetMapping("/admin/statistics")
    String statistics(@ModelAttribute("filter") Filter filter, BindingResult errors, Model model)
            throws JsonProcessingException {
        var selected = filter.range() == null ? Option.THIRTY : filter.range();
        var range = StatisticsRange.select(selected, CampusTime.now(clock).toLocalDate(),
                filter.fromDate(), filter.toDate());
        model.addAttribute("activeSection", "statistics");
        model.addAttribute("options", Option.values());
        model.addAttribute("selected", selected);
        model.addAttribute("period", range);
        if (errors.hasErrors() || !range.valid()) {
            model.addAttribute("error", "请选择有效日期范围，开始日期不能晚于结束日期。");
        } else {
            var report = query.read(range);
            model.addAttribute("report", report);
            model.addAttribute("series", json.writeValueAsString(report));
        }
        return "admin/statistics";
    }

    record Filter(Option range,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {}
}
