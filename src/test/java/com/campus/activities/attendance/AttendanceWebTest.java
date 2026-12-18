package com.campus.activities.attendance;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class AttendanceWebTest extends ActivityWebTestSupport {

    @Test
    void adminDisplayedAttendanceCodeLetsARegisteredParticipantCheckIn() throws Exception {
        String title = "现场签到活动-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(registration, "签到参与人", "13800001235", "1"))
                .andExpect(content().string(containsString("报名成功")));

        String rosterPath = adminRosterPath(title);
        String roster = web.perform(get(rosterPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("未签到")))
                .andReturn().getResponse().getContentAsString();
        String qrPath = rosterPath + "/attendance-qr.png";
        assertThat(roster).contains("href=\"" + rosterPath + "/attendance/screen?view=code\"");
        web.perform(get(qrPath)).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        at("2026-12-10T05:30:00Z");
        byte[] qr = web.perform(get(qrPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        String scanned = decodeQr(qr);
        assertThat(scanned).isEqualTo("http://campus.test:8080" + attendancePath(registration) + "?token=" + signedToken(registration));

        at("2026-12-10T05:30:00Z");
        String path = URI.create(scanned).getPath();
        web.perform(get(path + "?" + URI.create(scanned).getQuery())).andExpect(status().isOk())
                .andExpect(content().string(containsString("提交签到")))
                .andExpect(content().string(not(containsString("签到参与人"))));
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到成功")))
                .andExpect(content().string(containsString("首次签到时间")))
                .andExpect(content().string(containsString("2026年12月10日 13:30:00")))
                .andExpect(content().string(containsString("返回活动海报")))
                .andExpect(content().string(not(containsString("13800001235"))));
        web.perform(get(rosterPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("签到参与人")))
                .andExpect(content().string(containsString("138****1235")))
                .andExpect(content().string(containsString("计算机学院")))
                .andExpect(content().string(containsString("已签到")))
                .andExpect(content().string(containsString("2026年12月10日 13:30:00")));
        web.perform(get(rosterPath)).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
    }

    @Test
    void theAttendanceWindowRejectsRequestsBeforeOpeningAndAtTheEnd() throws Exception {
        String title = "签到时间边界-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(registration, "窗口测试", "13800001235", "1"))
                .andExpect(content().string(containsString("报名成功")));
        String path = attendancePath(registration);

        at("2026-12-10T05:29:59.999999Z");
        web.perform(get(path)).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到未开始")))
                .andExpect(content().string(not(containsString("提交签到"))));
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到未开始")));

        at("2026-12-10T08:00:00Z");
        web.perform(get(path)).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到已结束")))
                .andExpect(content().string(not(containsString("提交签到"))));
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到已结束")))
                .andExpect(content().string(not(containsString("签到成功"))));
        web.perform(get(adminRosterPath(title)).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("未签到")));
    }

    @Test
    void onlyTheMobileNumberRegisteredForThisSpecificActivityMayCheckIn() throws Exception {
        String other = publishAndOpenRegistration("另一场签到测试-" + UUID.randomUUID(), 2);
        web.perform(submitRegistration(other, "另一场报名者", "13800001235", "1"))
                .andExpect(content().string(containsString("报名成功")));
        String title = "本场签到测试-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(registration, "本场报名者", "13800001236", "2"))
                .andExpect(content().string(containsString("报名成功")));
        String path = attendancePath(registration);
        at("2026-12-10T05:45:00Z");

        for (String mobile : List.of("13800001234", "13800001235")) {
            web.perform(submitAttendance(path, mobile)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("该手机号未在本场活动报名")))
                    .andExpect(content().string(not(containsString("签到成功"))));
        }
        web.perform(submitAttendance(path, "12345678901")).andExpect(status().isOk())
                .andExpect(content().string(containsString("请输入有效的中国大陆手机号")));
        web.perform(post(path).param("mobile", "13800001236")).andExpect(status().isForbidden());

        web.perform(get(adminRosterPath(title)).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("本场报名者")))
                .andExpect(content().string(containsString("未签到")))
                .andExpect(content().string(not(containsString("另一场报名者"))));
    }

    @Test
    void repeatAttendancePreservesTheFirstCheckInTimeAndOneRosterRow() throws Exception {
        String title = "重复签到测试-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(registration, "只签到一次", "13800001235", "1"))
                .andExpect(content().string(containsString("报名成功")));
        String path = attendancePath(registration);
        at("2026-12-10T05:31:12Z");
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到成功")));

        at("2026-12-10T05:42:15Z");
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("该手机号已签到")));
        at("2026-12-10T08:00:00Z");
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("该手机号已签到")))
                .andExpect(content().string(containsString("签到已结束")));

        String roster = web.perform(get(adminRosterPath(title)).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("2026年12月10日 13:31:12")))
                .andExpect(content().string(not(containsString("2026年12月10日 13:42:15"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(roster).containsOnlyOnce("只签到一次").containsOnlyOnce("2026年12月10日 13:31:12");
    }

    @Test
    void tokenExpiresExactlyOnTheBoundaryAndIsBoundToOneActivity() throws Exception {
        String registration = publishAndOpenRegistration("动态码-" + UUID.randomUUID(), 2);
        String path = attendancePath(registration);
        web.perform(submitRegistration(registration, "边界测试", "13800001235", "1"));
        at("2026-12-10T05:30:00Z");
        String first = signedToken(path);
        at("2026-12-10T05:30:29.999999Z");
        web.perform(get(path).param("token", first)).andExpect(content().string(containsString("提交签到")));
        at("2026-12-10T05:30:30Z");
        web.perform(get(path)).andExpect(content().string(not(containsString("提交签到"))));
        for (String invalid : List.of(first, "", signedToken("other"), first + "x")) {
            web.perform(post(path).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                    .param("mobile", "13800001235").param("token", invalid))
                    .andExpect(content().string(containsString("重新扫描")))
                    .andExpect(content().string(not(containsString("提交签到"))));
        }
        web.perform(submitAttendance(path, "13800001235")).andExpect(content().string(containsString("签到成功")));
    }

    private String adminRosterPath(String title) throws Exception {
        return linkTarget(activityRow(adminListPage(title), title), "href", "/admin/activities/");
    }

    private String attendancePath(String registration) {
        return registration.replace("/registration/", "/attendance/");
    }
}
