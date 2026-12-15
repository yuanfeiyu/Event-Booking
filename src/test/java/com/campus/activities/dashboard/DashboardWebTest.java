package com.campus.activities.dashboard;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
@Transactional
class DashboardWebTest extends ActivityWebTestSupport {

    @Test
    void upcomingActivityLeavesTheListAtStartAndContributesToAttendanceOnlyAtEnd() throws Exception {
        // Keep the upcoming five and the ending cohort separate from other suites' December 2026 events.
        LocalDate day = LocalDate.of(2025, 9, 1);
        at(day + "T03:00:00Z");
        var prior = Pattern.compile("已结束活动 · (\\d+) / (\\d+)").matcher(dashboard());
        assertThat(prior.find()).isTrue();
        long checked = Long.parseLong(prior.group(1));
        long registered = Long.parseLong(prior.group(2));
        String title = "工作台讲座-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2, day);
        web.perform(submitRegistration(path, "同学甲", "13800003001", "1"));
        web.perform(submitRegistration(path, "同学乙", "13800003002", "1"));
        assertThat(dashboard()).contains(title, "近 7 天报名趋势", "活动类型分布");
        at(day + "T06:00:00Z");
        web.perform(submitAttendance(path.replace("/registration/", "/attendance/"), "13800003001"));
        assertThat(dashboard()).doesNotContain(title).contains(prior.group());
        at(day + "T08:00:00Z");
        assertThat(dashboard()).contains("总体到场率", String.format(Locale.ROOT, "%.2f%%", 100.0 * (checked + 1) / (registered + 2)));
    }

    private String dashboard() throws Exception {
        return web.perform(get("/admin/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
