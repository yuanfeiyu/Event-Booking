package com.campus.activities.activity;

import java.util.UUID;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class RosterWebTest extends ActivityWebTestSupport {

    @Test
    void registrationFiltersKeepTheirTotalsAndRequireAnAdminToRevealMobile() throws Exception {
        String title = "跨场核对-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 25);
        for (int i = 0; i < 21; i++) {
            web.perform(submitRegistration(path, "参与人" + i, "1380000%04d".formatted(i), "1"));
        }
        web.perform(submitRegistration(path, "参与人甲", "13800005555", "2"));
        web.perform(get("/admin/registrations")).andExpect(status().is3xxRedirection());
        String page = web.perform(get("/admin/registrations").with(user("admin").roles("ADMIN"))
                        .param("title", title).param("name", "参与人").param("mobile", "138")
                        .param("collegeId", "1").param("attended", "false")
                        .param("fromDate", "2026-12-10").param("toDate", "2026-12-10").param("page", "2"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("共 21 条", "138****0000", "2026年12月10日 11:00:00", "上一页")
                .doesNotContain("13800000000", "参与人甲", "138****0001");
        String reveal = linkTarget(page, "data-mobile-url", "/admin/registrations/");
        web.perform(get(reveal)).andExpect(status().is3xxRedirection());
        String number = web.perform(get(reveal).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(number).isEqualTo("13800000000");
    }

    @Test
    void attendanceTabsCountTheWholeActivityAcrossPages() throws Exception {
        String title = "签到核对-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 25);
        for (int i = 0; i < 22; i++) {
            web.perform(submitRegistration(registration, "同学" + i, "1381000%04d".formatted(i), "2"));
        }
        at("2026-12-10T05:31:12Z");
        web.perform(submitAttendance(registration.replace("/registration/", "/attendance/"), "13810000021"));
        String details = linkTarget(activityRow(adminListPage(title), title), "href", "/admin/activities/");
        String path = details + "/attendance";
        web.perform(get(path)).andExpect(status().is3xxRedirection());
        String missing = web.perform(get(path).param("attended", "false").param("page", "2")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(missing).contains("已报名 22 人", "已签到 1 人", "未签到 21 人", "138****0000", "上一页",
                details + "/attendance/screen?view=code").doesNotContain("138****0021", "138****0020");
        String present = web.perform(get(path).param("attended", "true").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(present).contains("已报名 22 人", "未签到 21 人", "138****0021", "2026年12月10日 13:31:12")
                .doesNotContain("138****0000", "下一页");
    }
}
