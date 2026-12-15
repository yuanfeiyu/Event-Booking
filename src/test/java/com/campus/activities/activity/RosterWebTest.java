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
}
