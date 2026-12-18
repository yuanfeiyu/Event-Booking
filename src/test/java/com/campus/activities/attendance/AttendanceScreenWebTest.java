package com.campus.activities.attendance;

import java.util.Base64;
import java.util.UUID;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
@Transactional
class AttendanceScreenWebTest extends ActivityWebTestSupport {

    @Test
    void projectorOnlyReceivesTheCurrentCodeDuringTheWindowAndNeverReceivesTheRoster() throws Exception {
        String title = "投影签到-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 4);
        String details = linkTarget(activityRow(adminListPage(title), title), "href", "/admin/activities/");
        String screen = details + "/attendance/screen";
        String state = screen + "/state";
        var admin = user("admin").roles("ADMIN");
        web.perform(get(state)).andExpect(status().is3xxRedirection());
        web.perform(get(screen).with(admin)).andExpect(status().isOk());
        web.perform(get(state).with(admin)).andExpect(jsonPath("$.window").value("NOT_STARTED"))
                .andExpect(jsonPath("$.rate").value("—")).andExpect(jsonPath("$.qr").doesNotExist());
        web.perform(submitRegistration(registration, "不应投影", "13800117788", "1"));
        at("2026-12-10T05:30:00Z");
        String open = web.perform(get(state).with(admin)).andExpect(jsonPath("$.window").value("OPEN"))
                .andExpect(jsonPath("$.absent").value(1)).andReturn().getResponse().getContentAsString();
        assertThat(open).doesNotContain("不应投影", "13800117788");
        String path = registration.replace("/registration/", "/attendance/");
        assertThat(destination(open)).isEqualTo("http://campus.test:8080" + path + "?token=" + signedToken(path));
        web.perform(post(details + "/edit").with(admin).with(csrf())
                        .param("title", title).param("venue", "报告厅").param("typeId", "1")
                        .param("description", "改期测试").param("capacity", "4")
                        .param("registrationDeadline", "2026-12-10T12:15")
                        .param("startsAt", "2026-12-10T15:00").param("endsAt", "2026-12-10T16:00"))
                .andExpect(status().is3xxRedirection());
        web.perform(get(state).with(admin)).andExpect(jsonPath("$.window").value("NOT_STARTED"))
                .andExpect(jsonPath("$.remainingMs").value(3600000)).andExpect(jsonPath("$.qr").doesNotExist());
        at("2026-12-10T06:30:00Z");
        web.perform(post("/admin/settings").with(admin).with(csrf()).param("address", "http://192.168.1.98:18080"));
        web.perform(submitAttendance(path, "13800117788"));
        String updated = web.perform(get(state).with(admin)).andExpect(jsonPath("$.rate").value("100.00%"))
                .andExpect(jsonPath("$.attended").value(1)).andReturn().getResponse().getContentAsString();
        assertThat(destination(updated)).isEqualTo("http://192.168.1.98:18080" + path + "?token=" + signedToken(path));
        at("2026-12-10T08:00:00Z");
        web.perform(get(state).with(admin)).andExpect(jsonPath("$.window").value("ENDED"))
                .andExpect(jsonPath("$.qr").doesNotExist());
        web.perform(post(details + "/delete").with(admin).with(csrf()));
        web.perform(get(state).with(admin)).andExpect(status().isNotFound());
    }

    private String destination(String json) throws Exception {
        String qr = JsonPath.read(json, "$.qr");
        return decodeQr(Base64.getDecoder().decode(qr));
    }
}
