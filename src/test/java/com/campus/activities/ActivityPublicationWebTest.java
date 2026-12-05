package com.campus.activities;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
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
    "spring.datasource.password=${ACTIVITY_TEST_DB_PASSWORD}",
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
    void draftIsSavedInMysqlAndRemainsPrivateUntilPublished() throws Exception {
        var activity = createActivity();
        web.perform(get("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TITLE)))
                .andExpect(content().string(containsString("未发布")));
        web.perform(get("/activities/{id}", activity.publicId())).andExpect(status().isNotFound());
        web.perform(get("/registration/{id}", activity.publicId())).andExpect(status().isNotFound());
        web.perform(get("/activities/{id}/registration-qr.png", activity.publicId()))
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
        var bitmap = new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(ImageIO.read(new ByteArrayInputStream(qr)))));
        assertThat(new MultiFormatReader().decode(bitmap).getText())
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
        return post("/admin/activities").with(user("admin").roles("ADMIN")).with(csrf())
                .param("title", title)
                .param("description", "课程收获与实践经验分享")
                .param("typeId", "1")
                .param("venue", "图书馆报告厅")
                .param("startsAt", startsAt)
                .param("endsAt", endsAt)
                .param("registrationDeadline", deadline)
                .param("capacity", "30");
    }

    private StoredActivity createActivity() throws Exception {
        web.perform(post("/admin/activities").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", TITLE)
                        .param("description", "课程收获与实践经验分享")
                        .param("typeId", "1")
                        .param("venue", "图书馆报告厅")
                        .param("startsAt", "2026-12-10T14:00")
                        .param("endsAt", "2026-12-10T16:00")
                        .param("registrationDeadline", "2026-12-10T12:15")
                        .param("capacity", "30"))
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
