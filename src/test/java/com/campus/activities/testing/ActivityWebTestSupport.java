package com.campus.activities.testing;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public abstract class ActivityWebTestSupport {

    @Autowired
    protected MockMvc web;

    @MockitoBean
    protected Clock clock;

    @Autowired
    protected com.campus.activities.attendance.AttendanceTokens tokens;

    @BeforeEach
    protected void setTime() {
        at("2026-12-10T03:00:00Z");
    }

    protected String decodeQr(byte[] qr) throws Exception {
        var bitmap = new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(ImageIO.read(new ByteArrayInputStream(qr)))));
        return new MultiFormatReader().decode(bitmap).getText();
    }

    protected MockHttpServletRequestBuilder submitAttendance(String path, String mobile) {
        return post(path).with(csrf()).param("token", signedToken(path)).param("mobile", mobile);
    }

    protected String signedToken(String path) {
        return tokens.sign(path.substring(path.lastIndexOf('/') + 1), clock.instant());
    }

    protected String publishAndOpenRegistration(String title, int capacity) throws Exception {
        return publishAndOpenRegistration(title, capacity, LocalDate.of(2026, 12, 10));
    }

    protected String publishAndOpenRegistration(String title, int capacity, LocalDate day) throws Exception {
        web.perform(submitActivity(title, day + "T14:00", day + "T16:00", day + "T12:15", capacity))
                .andExpect(redirectedUrl("/admin/activities"));

        String publishPath = linkTarget(activityRow(adminListPage(title), title), "action", "/admin/activities/");
        web.perform(post(publishPath).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/activities"));

        String posterPath = linkTarget(activityRow(adminListPage(title), title), "href", "/activities/");
        String poster = web.perform(get(posterPath)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return linkTarget(poster, "href", "/registration/");
    }

    protected MockHttpServletRequestBuilder submitRegistration(String path, String name, String mobile, String college) {
        return post(path).with(csrf()).param("name", name).param("mobile", mobile).param("collegeId", college);
    }

    protected String adminListPage(String title) throws Exception {
        return web.perform(get("/admin/activities").param("title", title).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    protected String activityRow(String page, String title) {
        int titlePosition = page.indexOf(title, page.indexOf("<tbody>"));
        assertThat(titlePosition).as("row for %s", title).isNotNegative();
        return page.substring(page.lastIndexOf("<tr", titlePosition), page.indexOf("</tr>", titlePosition));
    }

    protected String linkTarget(String markup, String attribute, String pathPrefix) {
        var match = Pattern.compile(attribute + "=\"(" + Pattern.quote(pathPrefix) + "[^\"]+)\"").matcher(markup);
        assertThat(match.find()).as("%s starting with %s", attribute, pathPrefix).isTrue();
        return match.group(1);
    }

    protected MockHttpServletRequestBuilder submitActivity(String title, String startsAt, String endsAt, String deadline) {
        return submitActivity(title, startsAt, endsAt, deadline, 30);
    }

    protected MockHttpServletRequestBuilder submitActivity(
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

    protected void at(String instant) {
        when(clock.instant()).thenReturn(Instant.parse(instant));
    }
}
