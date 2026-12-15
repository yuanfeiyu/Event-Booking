package com.campus.activities.dashboard;

import java.time.LocalDate;
import java.util.UUID;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
@Transactional
class StatisticsWebTest extends ActivityWebTestSupport {

    @Test
    void statisticsUseEachEventsOwnDayAndWeightAttendanceByRegistrations() throws Exception {
        web.perform(get("/admin/statistics")).andExpect(status().is3xxRedirection());
        at("2024-11-28T03:00:00Z");
        LocalDate day = LocalDate.of(2024, 12, 5);
        String title = "跨月报名-" + UUID.randomUUID();
        String first = publishAndOpenRegistration(title, 3, day);
        String second = publishAndOpenRegistration("第二场-" + UUID.randomUUID(), 2, day);
        web.perform(submitRegistration(first, "同学甲", "13800118888", "1"));
        web.perform(submitRegistration(first, "同学乙", "13800118889", "2"));
        web.perform(submitRegistration(second, "同学甲", "13800118888", "1"));
        at("2024-12-05T05:30:00Z");
        web.perform(submitAttendance(first.replace("/registration/", "/attendance/"), "13800118888"));
        web.perform(submitAttendance(second.replace("/registration/", "/attendance/"), "13800118888"));
        assertThat(report("2024-12-05")).contains("已结束活动 · 0 / 0", "—");
        at("2024-12-05T08:00:00Z");
        assertThat(report("2024-11-28")).contains("报名人次 · 3", "签到人次 · 0", "计算机学院")
                .doesNotContain(title);
        assertThat(report("2024-12-05")).contains(title, "报名人次 · 0", "签到人次 · 2", "66.67%",
                "已结束活动 · 2 / 3", "50.00%", "100.00%").doesNotContain("计算机学院");
        String details = linkTarget(activityRow(adminListPage(title), title), "href", "/admin/activities/");
        web.perform(post(details + "/delete")
                .with(user("admin").roles("ADMIN"))
                .with(csrf()));
        assertThat(report("2024-12-05")).doesNotContain(title).contains("已结束活动 · 1 / 1", "签到人次 · 1");
        assertThat(report("2024-11-28")).contains("报名人次 · 1").doesNotContain("软件学院");
    }

    private String report(String day) throws Exception {
        return web.perform(get("/admin/statistics").param("range", "CUSTOM")
                        .param("fromDate", day).param("toDate", day).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
