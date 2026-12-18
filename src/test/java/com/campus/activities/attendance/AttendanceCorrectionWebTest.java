package com.campus.activities.attendance;

import java.util.UUID;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlWebTest
class AttendanceCorrectionWebTest extends ActivityWebTestSupport {
    @Autowired JdbcClient db;
    private String details;
    private String url;
    private String path;
    private long id;

    private void prepare() throws Exception {
        String title = "补签-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(registration, "补签同学", "13800001235", "1"));
        details = linkTarget(activityRow(adminListPage(title), title), "href", "/admin/activities/");
        path = registration.replace("/registration/", "/attendance/");
        id = db.sql("SELECT r.id FROM activity_registrations r JOIN activities a ON r.activity_id=a.id WHERE a.title=?")
                .param(title).query(Long.class).single();
        url = details + "/attendance/registrations/" + id;
    }

    private long revision() {
        return db.sql("SELECT MAX(id) FROM attendance_history WHERE registration_id=?").param(id).query(Long.class).single();
    }

    private MockHttpServletRequestBuilder change(String action, long version) {
        return post(url).with(user("admin").roles("ADMIN")).with(csrf())
                .param("action", action).param("revision", String.valueOf(version)).param("reason", "现场核实");
    }

    @Test
    void twoAdminsCompeteForOneAttendance() throws Exception {
        prepare();
        at("2026-12-10T06:00:00Z");
        var start = new java.util.concurrent.CyclicBarrier(2);
        java.util.concurrent.Callable<Integer> correction = () -> {
            start.await(5, java.util.concurrent.TimeUnit.SECONDS);
            return web.perform(change("MANUAL", 0).param("arrival", "2026-12-10T13:45"))
                    .andReturn().getResponse().getStatus();
        };
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = pool.submit(correction);
            var second = pool.submit(correction);
            assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder(204, 409);
        }
        web.perform(get(url).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void validOnReceiptEvenIfThePeriodChangesBeforeTakingTheLock() throws Exception {
        prepare();
        var received = java.time.Instant.parse("2026-12-10T05:30:29.999Z");
        var token = tokens.sign(path.substring(path.lastIndexOf('/') + 1), received);
        org.mockito.Mockito.when(clock.instant()).thenReturn(received, received.plusSeconds(1));
        web.perform(post(path).with(csrf()).param("token", token).param("mobile", "13800001235"))
                .andExpect(content().string(containsString("签到成功")))
                .andExpect(content().string(containsString("13:30:30")));
    }

    @Test
    void correctionsRetainHistoryAndOldDialogCannotUndoANewAttendance() throws Exception {
        prepare();
        var admin = user("admin").roles("ADMIN");
        web.perform(get(url)).andExpect(status().is3xxRedirection());
        web.perform(post(url).with(admin)).andExpect(status().isForbidden());
        web.perform(change("MANUAL", 0).param("arrival","2026-12-10T13:45")).andExpect(status().is(422));
        at("2026-12-10T06:00:00Z");
        web.perform(submitAttendance(path, "13800001235")).andExpect(content().string(containsString("签到成功")));
        long first = revision();
        web.perform(change("REVOKE", first)).andExpect(status().isNoContent());
        web.perform(get(details + "/edit").with(admin)).andExpect(content().string(containsString("举办时间和报名截止时间已固定")));
        web.perform(submitAttendance(path, "13800001235")).andExpect(content().string(containsString("签到成功")));
        web.perform(change("REVOKE", first)).andExpect(status().isConflict());
        web.perform(change("REVOKE", revision())).andExpect(status().isNoContent());
        at("2026-12-11T06:00:00Z");
        long last = revision();
        for (String time : new String[]{"2026-12-10T13:29", "2026-12-10T16:00"}) {
            web.perform(change("MANUAL", last).param("arrival", time)).andExpect(status().is(422));
        }
        web.perform(change("MANUAL", last).param("arrival","2026-12-10T13:45")).andExpect(status().isNoContent());
        web.perform(change("MANUAL", last).param("arrival","2026-12-10T13:45")).andExpect(status().isConflict());
        web.perform(get(url).with(admin)).andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].operatorName").value("admin"))
                .andExpect(jsonPath("$[0].reason").value("现场核实"))
                .andExpect(jsonPath("$[0].actionType").value("MANUAL"))
                .andExpect(jsonPath("$[4].actionType").value("SCAN"));
        web.perform(get(details + "/attendance").with(admin))
                .andExpect(content().string(containsString("管理员补签")))
                .andExpect(content().string(containsString("已签到 1 人")))
                .andExpect(content().string(containsString("13:45:00")));
        web.perform(change("REVOKE", revision())).andExpect(status().isNoContent());
        assertThat(db.sql("SELECT COUNT(*) FROM activity_attendances WHERE registration_id=?")
                .param(id).query(Integer.class).single()).isZero();
        web.perform(post(details + "/delete").with(admin).with(csrf())).andExpect(status().is3xxRedirection());
        web.perform(change("MANUAL", revision()).param("arrival","2026-12-10T13:45")).andExpect(status().isNotFound());
        web.perform(get(url).with(admin)).andExpect(jsonPath("$.length()").value(6));
    }
}
