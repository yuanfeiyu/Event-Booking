package com.campus.activities;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.url=${ACTIVITY_TEST_DB_URL}",
    "spring.datasource.username=${ACTIVITY_TEST_DB_USER}",
    "spring.datasource.password=${ACTIVITY_TEST_DB_PASSWORD:${activity.test-db.password:}}",
    "app.admin.username=admin",
    "app.admin.password=LocalTest01!-Admin",
    "app.public-base-url=http://campus.test:8080"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ACTIVITY_TEST_DB_URL", matches = ".+")
class ActivityPublicationWebTest {

    private static final String TITLE = "校园实践分享会";

    @Autowired
    private MockMvc web;

    @Autowired
    private JdbcClient database;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setTime() {
        at("2026-12-10T03:00:00Z");
    }

    @Test
    void administratorCanSignInAndSeeTheActivityList() throws Exception {
        var login = web.perform(formLogin("/login").user("admin").password("LocalTest01!-Admin"))
                .andExpect(authenticated().withUsername("admin"))
                .andExpect(redirectedUrl("/admin/activities"))
                .andReturn();
        web.perform(get("/admin/activities").session((MockHttpSession) login.getRequest().getSession(false)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("活动管理")));
    }

    @Test
    void unauthenticatedOrForgedRequestsCannotCreateAnActivity() throws Exception {
        web.perform(get("/admin/activities"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        web.perform(post("/admin/activities").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        web.perform(post("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void formValidatesRequiredFieldsCapacityDatesAndType() throws Exception {
        web.perform(get("/admin/activities/new").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("宣讲会")));
        web.perform(post("/admin/activities").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", "")
                        .param("description", "课程收获与实践经验分享")
                        .param("typeId", "999")
                        .param("venue", "")
                        .param("startsAt", "2026-12-10T14:00")
                        .param("endsAt", "2026-12-10T13:00")
                        .param("registrationDeadline", "2026-12-10T15:00")
                        .param("capacity", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("请填写活动名称")))
                .andExpect(content().string(containsString("请填写活动地点")))
                .andExpect(content().string(containsString("请选择有效的活动类型")))
                .andExpect(content().string(containsString("人数上限必须大于 0")))
                .andExpect(content().string(containsString("结束时间必须晚于开始时间")))
                .andExpect(content().string(containsString("报名截止时间不得晚于活动开始时间")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0999", "+10000"})
    void datesOutsideTheSupportedDatabaseRangeAreRejected(String year) throws Exception {
        web.perform(post("/admin/activities").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", "越界时间示例")
                        .param("description", "验证提交结果")
                        .param("typeId", "1")
                        .param("venue", "图书馆报告厅")
                        .param("startsAt", year + "-12-10T14:00")
                        .param("endsAt", year + "-12-10T16:00")
                        .param("registrationDeadline", year + "-12-10T12:15")
                        .param("capacity", "30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("请选择 1000 至 9999 年之间的时间")));
    }

    @Test
    void unpublishedActivityRemainsPrivateAndRejectsRegistration() throws Exception {
        var activity = createActivity();
        web.perform(get("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TITLE)))
                .andExpect(content().string(containsString("未发布")));
        web.perform(get("/activities/{id}", activity.publicId())).andExpect(status().isNotFound());
        web.perform(get("/registration/{id}", activity.publicId())).andExpect(status().isNotFound());
        web.perform(submitRegistration("/registration/" + activity.publicId(), "示例参与人", "13800001234", "1"))
                .andExpect(status().isNotFound());
        web.perform(get("/activities/{id}/registration-qr.png", activity.publicId()))
                .andExpect(status().isNotFound());
        web.perform(get("/admin/activities/{id}/attendance-qr.png", activity.id()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
        web.perform(get("/attendance/{id}", activity.publicId())).andExpect(status().isNotFound());
        web.perform(submitAttendance("/attendance/" + activity.publicId(), "13800001235"))
                .andExpect(status().isNotFound());
    }

    @Test
    void publishingProducesAPublicPosterAndAnActualScannableQrCode() throws Exception {
        var activity = createActivity();
        web.perform(publish(activity)).andExpect(redirectedUrl("/admin/activities"));
        web.perform(get("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("报名中")))
                .andExpect(content().string(containsString("12月10日")));
        web.perform(get("/activities/{id}", activity.publicId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TITLE)))
                .andExpect(content().string(containsString("课程收获与实践经验分享")))
                .andExpect(content().string(containsString("图书馆报告厅")))
                .andExpect(content().string(containsString("14:00")))
                .andExpect(content().string(containsString("registration-qr.png")))
                .andExpect(content().string(not(containsString("/admin/activities"))));

        var qr = web.perform(get("/activities/{id}/registration-qr.png", activity.publicId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(decodeQr(qr))
                .isEqualTo("http://campus.test:8080/registration/" + activity.publicId());

        web.perform(get("/registration/{id}", activity.publicId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TITLE)))
                .andExpect(content().string(containsString("报名中")));
    }

    @Test
    void savingUnpublishedActivityAfterDeadlineDoesNotPromisePublication() throws Exception {
        String title = "报名已截止的未发布活动-" + UUID.randomUUID();
        var saved = web.perform(submitActivity(title, "2026-12-10T14:00", "2026-12-10T16:00", "2026-12-10T10:00"))
                .andExpect(redirectedUrl("/admin/activities"))
                .andReturn();

        String adminPage = web.perform(get("/admin/activities").with(user("admin").roles("ADMIN"))
                        .flashAttrs(saved.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("活动草稿已保存。")))
                .andExpect(content().string(not(containsString("活动已保存，可以发布。"))))
                .andReturn().getResponse().getContentAsString();

        assertThat(activityRow(adminPage, title)).contains("未发布", "报名截止已过").doesNotContain("发布海报");
    }

    @Test
    void crossYearActivityShowsUnambiguousBeijingDatesOnEachPage() throws Exception {
        String title = "跨年活动-" + UUID.randomUUID();
        web.perform(submitActivity(title, "2028-01-01T09:00", "2029-01-01T10:00", "2027-12-31T23:00"))
                .andExpect(redirectedUrl("/admin/activities"));

        String savedRow = activityRow(adminListPage(), title);
        String publishPath = linkTarget(savedRow, "action", "/admin/activities/");
        web.perform(post(publishPath).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/activities"));

        String adminPage = adminListPage();
        String publishedRow = activityRow(adminPage, title);
        assertThat(publishedRow).contains("2028年01月01日", "2029年01月01日 10:00", "2026年12月10日 11:00");
        assertThat(adminPage).contains("北京时间");

        String posterPath = linkTarget(publishedRow, "href", "/activities/");
        String poster = web.perform(get(posterPath)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(poster).contains("2028年01月01日 09:00", "2029年01月01日 10:00", "2027年12月31日 23:00", "北京时间");

        String registrationPath = linkTarget(poster, "href", "/registration/");
        String registration = web.perform(get(registrationPath)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(registration).contains("2028年01月01日 09:00", "2029年01月01日 10:00",
                "2027年12月31日 23:00", "北京时间");
    }

    @Test
    void registrationDeadlineAndEndTimeAreInclusiveStateBoundaries() throws Exception {
        var activity = createActivity();
        web.perform(publish(activity)).andExpect(status().is3xxRedirection());
        at("2026-12-10T04:15:00Z");
        web.perform(get("/registration/{id}", activity.publicId()))
                .andExpect(content().string(containsString("已截止")));
        web.perform(get("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("已截止")));
        at("2026-12-10T08:00:00Z");
        web.perform(get("/activities/{id}", activity.publicId()))
                .andExpect(content().string(containsString("已结束")));
    }

    @Test
    void onlyOnePublishCanSucceedAndDeadlineCannotBeBypassed() throws Exception {
        var live = createActivity();
        web.perform(publish(live)).andExpect(flash().attribute("notice", "活动已发布。"));
        at("2026-12-10T03:12:00Z");
        web.perform(publish(live)).andExpect(flash().attribute("notice", "活动已经发布。"));
        assertThat(database.sql("SELECT HOUR(published_at) * 60 + MINUTE(published_at) FROM activities WHERE id = :id")
                .param("id", live.id()).query(Integer.class).single()).isEqualTo(11 * 60);

        var late = createActivity();
        at("2026-12-10T04:15:00Z");
        web.perform(publish(late)).andExpect(flash().attribute("error", "报名截止时间已到，无法发布。"));
        web.perform(get("/activities/{id}", late.publicId())).andExpect(status().isNotFound());
    }

    @Test
    void publicRegistrationIsSavedAndVisibleOnlyInTheAdministratorList() throws Exception {
        String title = "扫码报名活动-" + UUID.randomUUID();
        String registrationPath = publishAndOpenRegistration(title, 2);
        web.perform(get(registrationPath))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("姓名")))
                .andExpect(content().string(containsString("手机号")))
                .andExpect(content().string(containsString("计算机学院")));

        web.perform(submitRegistration(registrationPath, "示例参与人", "13800001234", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名成功")))
                .andExpect(content().string(not(containsString("13800001234"))));

        web.perform(get(registrationPath))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("示例参与人"))));
        String row = activityRow(adminListPage(), title);
        assertThat(row).contains("1 / 2");
        String detailsPath = linkTarget(row, "href", "/admin/activities/");
        web.perform(get(detailsPath))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        web.perform(get(detailsPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("示例参与人")))
                .andExpect(content().string(containsString("13800001234")))
                .andExpect(content().string(containsString("计算机学院")));
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            '', 13800001234, 1, 请填写姓名
            示例参与人, '', 1, 请填写手机号
            示例参与人, 12345678901, 1, 请输入有效的中国大陆手机号
            示例参与人, 13800001234, '', 请选择学院
            示例参与人, 13800001234, 9999, 请选择有效的学院
            示例参与人, 13800001234, other, 请选择有效的学院
            """)
    void invalidRegistrationShowsAFieldMessageAndDoesNotTakeAPlace(
            String name, String mobile, String college, String message) throws Exception {
        String title = "校验报名字段-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);

        web.perform(submitRegistration(path, name, mobile, college))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(message)));
        assertThat(activityRow(adminListPage(), title)).contains("0 / 2");
    }

    @Test
    void sameMobileCanRegisterOncePerActivityIncludingWhenTheFirstActivityIsFull() throws Exception {
        String firstTitle = "第一场活动-" + UUID.randomUUID();
        String first = publishAndOpenRegistration(firstTitle, 1);

        web.perform(submitRegistration(first, "报名测试", " 13800001234 ", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名成功")));
        web.perform(submitRegistration(first, "再次提交", "13800001234", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("已报名")));
        assertThat(activityRow(adminListPage(), firstTitle)).contains("1 / 1");

        String secondTitle = "第二场活动-" + UUID.randomUUID();
        String second = publishAndOpenRegistration(secondTitle, 2);
        web.perform(submitRegistration(second, "报名测试", "13800001234", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名成功")));
        assertThat(activityRow(adminListPage(), secondTitle)).contains("1 / 2");
    }

    @Test
    void savedRegistrationLinkCannotAcceptSubmissionAtTheDeadline() throws Exception {
        String title = "截止边界活动-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);
        at("2026-12-10T04:15:00Z");

        web.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名已截止")))
                .andExpect(content().string(not(containsString("提交报名"))));
        web.perform(submitRegistration(path, "截止后报名", "13800001234", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名已截止")))
                .andExpect(content().string(not(containsString("报名成功"))));
        assertThat(activityRow(adminListPage(), title)).contains("0 / 2");
    }

    @Test
    void repeatSubmissionAtTheDeadlineAcknowledgesTheExistingRegistration() throws Exception {
        String title = "已报名的截止边界活动-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(path, "已报名参与人", "13800001234", "1"))
                .andExpect(content().string(containsString("报名成功")));

        at("2026-12-10T04:15:00Z");
        web.perform(submitRegistration(path, "已报名参与人", "13800001234", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("该手机号已报名")))
                .andExpect(content().string(containsString("报名已截止")))
                .andExpect(content().string(not(containsString("提交报名"))));
        assertThat(activityRow(adminListPage(), title)).contains("1 / 2");
    }

    @Test
    void concurrentSubmissionsContendForExactlyOneRemainingPlace() throws Exception {
        String title = "名额竞争活动-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(path, "已有报名", "13800001234", "1"))
                .andExpect(content().string(containsString("报名成功")));

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var submissions = Executors.newFixedThreadPool(2)) {
            var first = submissions.submit(() -> concurrentSubmission(path, "13800001235", ready, start));
            var second = submissions.submit(() -> concurrentSubmission(path, "13800001236", ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(results.stream().filter(result -> result.contains("报名成功"))).hasSize(1);
            assertThat(results.stream().filter(result -> result.contains("已满员"))).hasSize(1);
        }
        assertThat(activityRow(adminListPage(), title)).contains("2 / 2");
        web.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("已满员")))
                .andExpect(content().string(not(containsString("提交报名"))));
    }

    private String concurrentSubmission(String path, String mobile, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
        return web.perform(submitRegistration(path, "争抢名额", mobile, "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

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
        assertThat(roster).contains("href=\"" + qrPath + "\"");
        web.perform(get(qrPath)).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        byte[] qr = web.perform(get(qrPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        String scanned = decodeQr(qr);
        assertThat(scanned).isEqualTo("http://campus.test:8080" + attendancePath(registration));

        at("2026-12-10T05:30:00Z");
        String path = URI.create(scanned).getPath();
        web.perform(get(path)).andExpect(status().isOk())
                .andExpect(content().string(containsString("提交签到")))
                .andExpect(content().string(not(containsString("签到参与人"))));
        web.perform(submitAttendance(path, "13800001235")).andExpect(status().isOk())
                .andExpect(content().string(containsString("签到成功")))
                .andExpect(content().string(not(containsString("13800001235"))));
        web.perform(get(rosterPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("签到参与人")))
                .andExpect(content().string(containsString("13800001235")))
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

    private String decodeQr(byte[] qr) throws Exception {
        var bitmap = new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(ImageIO.read(new ByteArrayInputStream(qr)))));
        return new MultiFormatReader().decode(bitmap).getText();
    }

    private String adminRosterPath(String title) throws Exception {
        return linkTarget(activityRow(adminListPage(), title), "href", "/admin/activities/");
    }

    private String attendancePath(String registration) {
        return registration.replace("/registration/", "/attendance/");
    }

    private MockHttpServletRequestBuilder submitAttendance(String path, String mobile) {
        return post(path).with(csrf()).param("mobile", mobile);
    }

    private String publishAndOpenRegistration(String title, int capacity) throws Exception {
        web.perform(submitActivity(title, "2026-12-10T14:00", "2026-12-10T16:00", "2026-12-10T12:15", capacity))
                .andExpect(redirectedUrl("/admin/activities"));

        String publishPath = linkTarget(activityRow(adminListPage(), title), "action", "/admin/activities/");
        web.perform(post(publishPath).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/activities"));

        String posterPath = linkTarget(activityRow(adminListPage(), title), "href", "/activities/");
        String poster = web.perform(get(posterPath)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return linkTarget(poster, "href", "/registration/");
    }

    private MockHttpServletRequestBuilder submitRegistration(String path, String name, String mobile, String college) {
        return post(path).with(csrf()).param("name", name).param("mobile", mobile).param("collegeId", college);
    }

    private String adminListPage() throws Exception {
        return web.perform(get("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String activityRow(String page, String title) {
        int titlePosition = page.indexOf(title);
        assertThat(titlePosition).as("row for %s", title).isNotNegative();
        return page.substring(page.lastIndexOf("<tr", titlePosition), page.indexOf("</tr>", titlePosition));
    }

    private String linkTarget(String markup, String attribute, String pathPrefix) {
        var match = Pattern.compile(attribute + "=\"(" + Pattern.quote(pathPrefix) + "[^\"]+)\"").matcher(markup);
        assertThat(match.find()).as("%s starting with %s", attribute, pathPrefix).isTrue();
        return match.group(1);
    }

    private MockHttpServletRequestBuilder submitActivity(String title, String startsAt, String endsAt, String deadline) {
        return submitActivity(title, startsAt, endsAt, deadline, 30);
    }

    private MockHttpServletRequestBuilder submitActivity(
            String title, String startsAt, String endsAt, String deadline, int capacity) {
        return post("/admin/activities").with(user("admin").roles("ADMIN")).with(csrf())
                .param("title", title)
                .param("description", "课程收获与实践经验分享")
                .param("typeId", "1")
                .param("venue", "图书馆报告厅")
                .param("startsAt", startsAt)
                .param("endsAt", endsAt)
                .param("registrationDeadline", deadline)
                .param("capacity", Integer.toString(capacity));
    }

    private StoredActivity createActivity() throws Exception {
        web.perform(submitActivity(TITLE, "2026-12-10T14:00", "2026-12-10T16:00", "2026-12-10T12:15"))
                .andExpect(redirectedUrl("/admin/activities"));
        return database.sql("SELECT id, public_id FROM activities WHERE title = :title ORDER BY id DESC LIMIT 1")
                .param("title", TITLE)
                .query((row, number) -> new StoredActivity(row.getLong("id"), row.getString("public_id")))
                .single();
    }

    private MockHttpServletRequestBuilder publish(StoredActivity activity) {
        return post("/admin/activities/{id}/publish", activity.id())
                .with(user("admin").roles("ADMIN")).with(csrf());
    }

    private void at(String instant) {
        when(clock.instant()).thenReturn(Instant.parse(instant));
    }

    private record StoredActivity(long id, String publicId) {}
}
