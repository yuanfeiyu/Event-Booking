package com.campus.activities.activity;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import com.campus.activities.testing.MySqlWebTest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class ActivityDeletionWebTest {

    @Autowired
    private MockMvc web;
    @MockitoBean
    private Clock clock;

    @Autowired
    protected com.campus.activities.attendance.AttendanceTokens tokens;

    @BeforeEach
    void setTime() {
        at("2026-12-10T03:00:00Z");
    }

    @ParameterizedTest
    @CsvSource({
        "false, 2026-12-10T03:00:00Z, 未发布",
        "true, 2026-12-10T03:00:00Z, 报名中",
        "true, 2026-12-10T04:15:00Z, 已截止",
        "true, 2026-12-10T08:00:00Z, 已结束"
    })
    void onlyAnAdministratorCanDeleteAnActivityInEveryStatus(boolean published, String now, String label)
            throws Exception {
        var activity = createActivity(published);
        at(now);
        assertThat(adminList(activity.title())).contains(activity.title(), label);

        web.perform(post(activity.delete()).with(csrf())).andExpect(status().is3xxRedirection());
        web.perform(post(activity.delete()).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        assertThat(adminList(activity.title())).contains(activity.title());

        web.perform(get(activity.details()).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("href=\"" + activity.delete() + "\"")));
        web.perform(get(activity.delete()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("确认删除")))
                .andExpect(content().string(containsString(activity.title())));
        assertThat(adminList(activity.title())).contains(activity.title());

        delete(activity);
        assertThat(adminList(activity.title())).doesNotContain(activity.title());
        web.perform(get(activity.details()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("活动已删除")))
                .andExpect(content().string(not(containsString("href=\"" + activity.delete() + "\""))));
        web.perform(get(activity.details() + "/edit").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
        web.perform(post(activity.details() + "/publish").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void oldPublicLinksAndSubmissionsStopWorkingButTheAdministratorCanStillSeeHistory() throws Exception {
        var activity = createActivity(true);
        web.perform(registration(activity, "已签到参与人", "13800005001"))
                .andExpect(content().string(containsString("报名成功")));
        web.perform(registration(activity, "待签到参与人", "13800005002"))
                .andExpect(content().string(containsString("报名成功")));
        at("2026-12-10T05:31:12Z");
        web.perform(attendance(activity, "13800005001"))
                .andExpect(content().string(containsString("签到成功")));

        delete(activity);
        for (String path : List.of(activity.poster(), activity.registration(), activity.attendance(),
                activity.poster() + "/registration-qr.png")) {
            web.perform(get(path)).andExpect(status().isNotFound());
        }
        web.perform(get(activity.details() + "/attendance-qr.png").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
        web.perform(registration(activity, "删除后报名人", "13800005003")).andExpect(status().isNotFound());
        web.perform(attendance(activity, "13800005002")).andExpect(status().isNotFound());

        web.perform(get("/admin/registrations").param("title", activity.title()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("共 0 条")));
        String history = adminDetails(activity);
        assertThat(history).contains("活动已删除", "已报名 2 人")
                .doesNotContain("本场统计", "138****5003", "13800005001", "打开签到二维码", "查看海报");
        assertThat(tableRow(history, "138****5001")).contains("已签到", "2026年12月10日 13:31:12");
        assertThat(tableRow(history, "138****5002")).contains("未签到");
    }

    @Test
    void concurrentDeletionKeepsTheRegistrationCommittedFirstAndRejectsLaterRequests() throws Exception {
        var activity = createActivity(true);
        var registrationThread = new AtomicReference<Thread>();
        var firstClockRead = new AtomicBoolean(true);
        var registrationHasLock = new CountDownLatch(1);
        var allowRegistration = new CountDownLatch(1);
        var deletionStarted = new CountDownLatch(1);
        var deletionFinished = new CountDownLatch(1);
        Instant now = Instant.parse("2026-12-10T03:00:00Z");

        when(clock.instant()).thenAnswer(invocation -> {
            if (Thread.currentThread() == registrationThread.get() && firstClockRead.getAndSet(false)) {
                // Hold the MySQL row while the delete starts, then wait for deletion before rendering the receipt.
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        await(deletionFinished);
                    }
                });
                registrationHasLock.countDown();
                await(allowRegistration);
            }
            return now;
        });

        try (var requests = Executors.newFixedThreadPool(2)) {
            var signup = requests.submit(() -> {
                registrationThread.set(Thread.currentThread());
                return web.perform(registration(activity, "删除前报名人", "13800005004")).andReturn();
            });
            try {
                await(registrationHasLock);
                var deletion = requests.submit(() -> {
                    deletionStarted.countDown();
                    try {
                        delete(activity);
                        return null;
                    } finally {
                        deletionFinished.countDown();
                    }
                });
                await(deletionStarted);
                assertThrows(TimeoutException.class, () -> deletion.get(500, TimeUnit.MILLISECONDS),
                        "the delete must wait while registration holds the row");
                allowRegistration.countDown();
                deletion.get(10, TimeUnit.SECONDS);

                var receipt = signup.get(10, TimeUnit.SECONDS).getResponse();
                assertThat(receipt.getStatus()).isEqualTo(200);
                assertThat(receipt.getContentAsString()).contains("报名成功");
            } finally {
                allowRegistration.countDown();
            }
        }
        web.perform(registration(activity, "删除后报名人", "13800005005")).andExpect(status().isNotFound());
        assertThat(adminDetails(activity)).contains("已报名 1 人", "138****5004").doesNotContain("138****5005");
    }

    private void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while coordinating concurrent requests", interrupted);
        }
    }

    private MockHttpServletRequestBuilder registration(ActivityLinks activity, String name, String mobile) {
        return post(activity.registration()).with(csrf()).param("name", name).param("mobile", mobile)
                .param("collegeId", "1");
    }

    private MockHttpServletRequestBuilder attendance(ActivityLinks activity, String mobile) {
        return post(activity.attendance()).with(csrf())
                .param("token", tokens.sign(activity.attendance().substring("/attendance/".length()), clock.instant())).param("mobile", mobile);
    }

    private ActivityLinks createActivity(boolean published) throws Exception {
        String title = "删除活动-" + UUID.randomUUID();
        web.perform(post("/admin/activities").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", title).param("typeId", "1").param("description", "删除验收")
                        .param("venue", "图书馆报告厅").param("capacity", "3")
                        .param("startsAt", "2026-12-10T14:00").param("endsAt", "2026-12-10T16:00")
                        .param("registrationDeadline", "2026-12-10T12:15"))
                .andExpect(redirectedUrl("/admin/activities"));
        String details = linkIn(activityRow(title), "/admin/activities/");
        if (!published) {
            return new ActivityLinks(title, details, null);
        }
        web.perform(post(details + "/publish").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/activities"));
        return new ActivityLinks(title, details, linkIn(activityRow(title), "/activities/"));
    }

    private void delete(ActivityLinks activity) throws Exception {
        web.perform(post(activity.delete()).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(activity.details()));
    }

    private String activityRow(String title) throws Exception {
        return tableRow(adminList(title), title);
    }

    private String tableRow(String html, String value) {
        return Pattern.compile("<tr>.*?</tr>", Pattern.DOTALL).matcher(html).results()
                .map(match -> match.group())
                .filter(row -> row.contains(value))
                .findFirst().orElseThrow();
    }

    private String adminDetails(ActivityLinks activity) throws Exception {
        return web.perform(get(activity.details()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String adminList(String title) throws Exception {
        String page = web.perform(get("/admin/activities").param("title", title).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return page.substring(page.indexOf("</form>", page.indexOf("activity-filters")));
    }

    private String linkIn(String markup, String prefix) {
        var link = Pattern.compile("href=\"(" + Pattern.quote(prefix) + "[^\"]+)\"").matcher(markup);
        assertThat(link.find()).isTrue();
        return link.group(1);
    }

    private void at(String time) {
        when(clock.instant()).thenReturn(Instant.parse(time));
    }

    private record ActivityLinks(String title, String details, String poster) {
        String delete() {
            return details + "/delete";
        }

        String registration() {
            return poster.replace("/activities/", "/registration/");
        }

        String attendance() {
            return poster.replace("/activities/", "/attendance/");
        }
    }
}
