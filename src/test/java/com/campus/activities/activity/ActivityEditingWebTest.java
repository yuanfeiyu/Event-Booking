package com.campus.activities.activity;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
class ActivityEditingWebTest {

    private static final Schedule ORIGINAL =
            new Schedule("2026-12-10T14:00", "2026-12-10T16:00", "2026-12-10T12:15");
    private static final Schedule NEXT_DAY =
            new Schedule("2026-12-11T14:00", "2026-12-11T16:00", "2026-12-11T12:15");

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

    @Test
    void updatedActivityDetailsAppearAtTheOriginalPosterAndRegistrationLinks() throws Exception {
        var links = createActivity("修改已发布场次", 2, ORIGINAL, true);
        String editPath = links.edit();
        web.perform(get(editPath)).andExpect(status().is3xxRedirection());
        web.perform(post(editPath).with(csrf())).andExpect(status().is3xxRedirection());
        String details = adminPage(links.details());
        assertThat(details).contains(editPath, "编辑活动");
        web.perform(get(editPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("图书馆报告厅")))
                .andExpect(content().string(containsString(links.title())))
                .andExpect(content().string(containsString("2026-12-10T14:00")))
                .andExpect(content().string(containsString("当前已报名 0 人")));
        var changedTimes = new Schedule(ORIGINAL.start(), ORIGINAL.end(), "2026-12-10T12:15:10.123456");
        web.perform(activityForm(editPath, links.title(), "新报告厅", changedTimes, 2))
                .andExpect(redirectedUrl(links.details()));

        web.perform(get(links.poster())).andExpect(status().isOk())
                .andExpect(content().string(containsString("新报告厅")))
                .andExpect(content().string(containsString("12:15:10.123456")));
        web.perform(get(links.registration())).andExpect(status().isOk())
                .andExpect(content().string(containsString("新报告厅")))
                .andExpect(content().string(containsString("12:15:10.123456")));
    }

    @ParameterizedTest
    @CsvSource({
        "false, 2026-12-10T03:00:00Z, 未发布",
        "true, 2026-12-10T03:00:00Z, 报名中",
        "true, 2026-12-10T04:15:00Z, 已截止",
        "true, 2026-12-10T08:00:00Z, 已结束"
    })
    void ordinaryActivityDetailsAreEditableInEveryActivityStatus(boolean published, String now, String label)
            throws Exception {
        var links = createActivity("活动状态编辑", 2, ORIGINAL, published);
        at(now);
        assertThat(activityRow(links.title())).contains(label, "图书馆报告厅");
        assertThat(adminPage(links.edit())).contains("图书馆报告厅", "保存修改");

        web.perform(activityForm(links.edit(), links.title(), "新活动地点", ORIGINAL, 2))
                .andExpect(redirectedUrl(links.details()));
        assertThat(activityRow(links.title())).contains(label, "新活动地点");
        if (published) {
            web.perform(get(links.poster())).andExpect(status().isOk())
                    .andExpect(content().string(containsString("新活动地点")));
            web.perform(get(links.registration())).andExpect(status().isOk())
                    .andExpect(content().string(containsString("新活动地点")));
        }
    }

    @Test
    void reschedulingReopensAnExistingRegistrationLinkAndKeepsTheBookerAndTheirPlace() throws Exception {
        var links = createActivity("改期保留报名", 2, ORIGINAL, true);
        web.perform(registrationForm(links, "原报名人", "13800004101"))
                .andExpect(content().string(containsString("报名成功")));
        at("2026-12-10T04:15:00Z");
        web.perform(get(links.registration())).andExpect(content().string(containsString("报名已截止")));

        web.perform(activityForm(links.edit(), links.title(), "改期后的场地", NEXT_DAY, 2))
                .andExpect(redirectedUrl(links.details()));
        assertThat(activityRow(links.title())).contains("报名中", "1 / 2");
        assertThat(adminPage(links.details())).contains("原报名人", "138****4101", "未签到");
        web.perform(get(links.poster())).andExpect(content().string(containsString("2026年12月11日 14:00")));
        web.perform(get(links.registration())).andExpect(content().string(containsString("提交报名")));
        web.perform(registrationForm(links, "原报名人", "13800004101"))
                .andExpect(content().string(containsString("该手机号已报名")));
        web.perform(registrationForm(links, "第二个名额", "13800004102"))
                .andExpect(content().string(containsString("报名成功")));
        assertThat(activityRow(links.title())).contains("2 / 2");
    }

    @Test
    void checkedInActivityLocksEachScheduleFieldAndKeepsItsHistoryAfterAnOrdinaryEdit() throws Exception {
        var precise = new Schedule(
                "2026-12-10T14:00:00.123456", "2026-12-10T16:00:00.123456", "2026-12-10T12:15:00.654321");
        var links = createActivity("签到后资料编辑", 2, precise, true);
        web.perform(registrationForm(links, "已到场参与人", "13800004201"))
                .andExpect(content().string(containsString("报名成功")));
        at("2026-12-10T05:31:12Z");
        web.perform(post(links.registration().replace("/registration/", "/attendance/"))
                        .with(csrf()).param("token", tokens.sign(links.registration().substring("/registration/".length()), clock.instant()))
                        .param("mobile", "13800004201"))
                .andExpect(content().string(containsString("签到成功")));
        assertThat(adminPage(links.edit())).contains("举办时间和报名截止时间已固定",
                precise.start(), precise.end(), precise.deadline());

        for (var attempted : List.of(
                new Schedule("2026-12-10T14:30", precise.end(), precise.deadline()),
                new Schedule(precise.start(), "2026-12-10T16:30", precise.deadline()),
                new Schedule(precise.start(), precise.end(), "2026-12-10T12:25"))) {
            web.perform(activityForm(links.edit(), links.title(), "未保存的场地", attempted, 2))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("活动已有签到记录，不能调整举办时间或报名截止时间")))
                    .andExpect(content().string(containsString(precise.start())))
                    .andExpect(content().string(containsString(precise.deadline())));
        }
        web.perform(get(links.poster())).andExpect(content().string(containsString("图书馆报告厅")))
                .andExpect(content().string(containsString("14:00:00.123456")))
                .andExpect(content().string(containsString("16:00:00.123456")))
                .andExpect(content().string(containsString("12:15:00.654321")));

        web.perform(activityForm(links.edit(), links.title(), "到场后修改地点", precise, 2))
                .andExpect(redirectedUrl(links.details()));
        web.perform(get(links.registration())).andExpect(content().string(containsString("到场后修改地点")));
        assertThat(adminPage(links.details())).contains("已到场参与人", "已签到", "2026年12月10日 13:31:12");

        var next = createActivity("另办场次", 2, NEXT_DAY, true);
        assertThat(next.poster()).isNotEqualTo(links.poster());
        assertThat(adminPage(next.details())).contains("还没有报名记录").doesNotContain("已到场参与人");
        assertThat(adminPage(links.details())).contains("已到场参与人", "2026年12月10日 13:31:12");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void previewRejectsCapacityBelowRegistrationCountAndKeepsTheFormDirty() throws Exception {
        var links = createActivity("预览人数", 3, ORIGINAL, true);
        web.perform(registrationForm(links, "同学甲", "13800007801"));
        web.perform(registrationForm(links, "同学乙", "13800007802"));
        String id = links.details().substring(links.details().lastIndexOf('/') + 1);
        web.perform(activityForm("/admin/activities/preview", links.title(), "新场地", ORIGINAL, 1)
                        .param("editingId", id))
                .andExpect(content().string(containsString("人数上限不能低于 2")))
                .andExpect(content().string(containsString("data-unsaved=\"true\"")));
        assertThat(activityRow(links.title())).contains("2 / 3", "图书馆报告厅");
    }

    @Test
    void capacityCannotFallBelowThirtyRegistrationsAndThirtyShowsFull() throws Exception {
        var links = createActivity("已有三十个报名", 40, ORIGINAL, true);
        for (int number = 1; number <= 30; number++) {
            web.perform(registrationForm(links, "报名人" + number, String.format(Locale.ROOT, "138%08d", number)))
                    .andExpect(content().string(containsString("报名成功")));
        }

        web.perform(activityForm(links.edit(), links.title(), "图书馆报告厅", ORIGINAL, 25))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("已成功报名 30 人，人数上限不能低于 30")));
        assertThat(activityRow(links.title())).contains("30 / 40");

        web.perform(activityForm(links.edit(), links.title(), "图书馆报告厅", ORIGINAL, 30))
                .andExpect(redirectedUrl(links.details()));
        assertThat(activityRow(links.title())).contains("30 / 30");
        assertThat(adminPage(links.details())).contains("已报名 30 人", "138****0030", "下一页");
        assertThat(adminPage(links.details() + "?page=2")).contains("已报名 30 人", "138****0001");
        web.perform(get(links.registration())).andExpect(content().string(containsString("本场活动已满员")))
                .andExpect(content().string(not(containsString("提交报名"))));
        web.perform(registrationForm(links, "无剩余名额", "13800000031"))
                .andExpect(content().string(containsString("本场活动已满员")));
        assertThat(activityRow(links.title())).contains("30 / 30");
    }

    @Test
    void concurrentCapacityReductionWaitsForRegistrationAndCannotOversellTheActivity() throws Exception {
        var links = createActivity("并发调整名额", 2, ORIGINAL, true);
        web.perform(registrationForm(links, "已报名第一人", "13800004301"))
                .andExpect(content().string(containsString("报名成功")));

        var race = registerWhileEditing(links, "13800004302", ORIGINAL, 1);
        assertThat(race.registration().getResponse().getContentAsString()).contains("报名成功");
        assertThat(race.edit().getResponse().getStatus()).isEqualTo(200);
        assertThat(race.edit().getResponse().getContentAsString()).contains("人数上限不能低于 2");
        assertThat(activityRow(links.title())).contains("2 / 2");
        assertThat(adminPage(links.details())).contains("138****4301", "138****4302");
    }

    @Test
    void concurrentDeadlineEditKeepsTheRegistrationAdmittedBeforeTheChangeAndRejectsLaterRequests()
            throws Exception {
        var links = createActivity("并发调整时间", 2, ORIGINAL, true);
        var closed = new Schedule(ORIGINAL.start(), ORIGINAL.end(), "2026-12-10T10:59");
        var race = registerWhileEditing(links, "13800004401", closed, 2);

        assertThat(race.registration().getResponse().getContentAsString()).contains("报名成功");
        assertThat(race.edit().getResponse().getRedirectedUrl()).isEqualTo(links.details());
        assertThat(activityRow(links.title())).contains("已截止", "1 / 2");
        web.perform(registrationForm(links, "截止后到达", "13800004402"))
                .andExpect(content().string(containsString("报名已截止")));
        assertThat(adminPage(links.details())).contains("138****4401").doesNotContain("138****4402");
    }

    private EditRace registerWhileEditing(ActivityLinks links, String mobile, Schedule schedule, int capacity)
            throws Exception {
        var registrationThread = new AtomicReference<Thread>();
        var firstClockRead = new AtomicBoolean(true);
        var registrationHoldsActivity = new CountDownLatch(1);
        var releaseRegistration = new CountDownLatch(1);
        var editStarted = new CountDownLatch(1);
        Instant now = Instant.parse("2026-12-10T03:00:00Z");
        when(clock.instant()).thenAnswer(invocation -> {
            if (Thread.currentThread() == registrationThread.get() && firstClockRead.getAndSet(false)) {
                // The first clock read in registration happens while the real MySQL activity row is locked.
                registrationHoldsActivity.countDown();
                if (!releaseRegistration.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out awaiting the concurrent edit request.");
                }
            }
            return now;
        });

        try (var requests = Executors.newFixedThreadPool(2)) {
            var registration = requests.submit(() -> {
                registrationThread.set(Thread.currentThread());
                return web.perform(registrationForm(links, "并发报名人", mobile)).andReturn();
            });
            try {
                assertThat(registrationHoldsActivity.await(10, TimeUnit.SECONDS)).isTrue();
                var edit = requests.submit(() -> {
                    editStarted.countDown();
                    return web.perform(activityForm(links.edit(), links.title(), "图书馆报告厅", schedule, capacity))
                            .andReturn();
                });
                assertThat(editStarted.await(10, TimeUnit.SECONDS)).isTrue();
                assertThrows(TimeoutException.class, () -> edit.get(500, TimeUnit.MILLISECONDS),
                        "the edit cannot finish while registration holds the activity row");
                releaseRegistration.countDown();
                return new EditRace(registration.get(10, TimeUnit.SECONDS), edit.get(10, TimeUnit.SECONDS));
            } finally {
                releaseRegistration.countDown();
            }
        }
    }

    private ActivityLinks createActivity(String purpose, int capacity, Schedule schedule, boolean published) throws Exception {
        String title = purpose + "-" + UUID.randomUUID();
        web.perform(activityForm("/admin/activities", title, "图书馆报告厅", schedule, capacity))
                .andExpect(redirectedUrl("/admin/activities"));
        String details = linkIn(activityRow(title), "/admin/activities/");
        if (!published) {
            return new ActivityLinks(title, details, null, null);
        }
        web.perform(post(details + "/publish").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/activities"));
        String poster = linkIn(activityRow(title), "/activities/");
        String registration = linkIn(web.perform(get(poster)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "/registration/");
        return new ActivityLinks(title, details, poster, registration);
    }

    private MockHttpServletRequestBuilder activityForm(
            String path, String title, String venue, Schedule schedule, int capacity) {
        return post(path).with(user("admin").roles("ADMIN")).with(csrf())
                .param("title", title).param("venue", venue).param("description", "活动编辑回归测试").param("typeId", "1")
                .param("startsAt", schedule.start()).param("endsAt", schedule.end())
                .param("registrationDeadline", schedule.deadline()).param("capacity", Integer.toString(capacity));
    }

    private MockHttpServletRequestBuilder registrationForm(ActivityLinks links, String name, String mobile) {
        return post(links.registration()).with(csrf())
                .param("name", name).param("mobile", mobile).param("collegeId", "1");
    }

    private String adminPage(String path) throws Exception {
        return web.perform(get(path).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String activityRow(String title) throws Exception {
        String page = web.perform(get("/admin/activities").param("title", title).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int position = page.indexOf(title, page.indexOf("<tbody>"));
        assertThat(position).as("activity row for %s", title).isNotNegative();
        return page.substring(page.lastIndexOf("<tr", position), page.indexOf("</tr>", position));
    }

    private String linkIn(String markup, String prefix) {
        var link = Pattern.compile("href=\"(" + Pattern.quote(prefix) + "[^\"]+)\"").matcher(markup);
        assertThat(link.find()).as("link starting with %s", prefix).isTrue();
        return link.group(1);
    }

    private void at(String instant) {
        when(clock.instant()).thenReturn(Instant.parse(instant));
    }

    private record ActivityLinks(String title, String details, String poster, String registration) {
        String edit() {
            return details + "/edit";
        }
    }

    private record EditRace(MvcResult registration, MvcResult edit) {}

    private record Schedule(String start, String end, String deadline) {}
}
