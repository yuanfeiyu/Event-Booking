package com.campus.activities;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
class ActivityEditingWebTest {

    private static final Schedule ORIGINAL =
            new Schedule("2026-12-10T14:00", "2026-12-10T16:00", "2026-12-10T12:15");

    @Autowired
    private MockMvc web;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setTime() {
        at("2026-12-10T03:00:00Z");
    }

    @Test
    void updatedActivityDetailsAppearAtTheOriginalPosterAndRegistrationLinks() throws Exception {
        var links = publishActivity();
        String editPath = links.details() + "/edit";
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

    private ActivityLinks publishActivity() throws Exception {
        String title = "修改已发布场次-" + UUID.randomUUID();
        web.perform(activityForm("/admin/activities", title, "图书馆报告厅", ORIGINAL, 2))
                .andExpect(redirectedUrl("/admin/activities"));
        String details = linkIn(activityRow(title), "/admin/activities/");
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

    private String adminPage(String path) throws Exception {
        return web.perform(get(path).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String activityRow(String title) throws Exception {
        String page = adminPage("/admin/activities");
        int position = page.indexOf(title);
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

    private record ActivityLinks(String title, String details, String poster, String registration) {}

    private record Schedule(String start, String end, String deadline) {}
}
