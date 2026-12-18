package com.campus.activities.settings;

import java.util.UUID;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
@Transactional
class PublicAddressWebTest extends ActivityWebTestSupport {

    private static final String SETTINGS = "http://localhost:28080/admin/settings";

    @Test
    void administratorCanReplaceTheInitialAddressAndReturnToFollowingTheBrowser() throws Exception {
        web.perform(get(SETTINGS)).andExpect(status().is3xxRedirection());
        assertThat(settings()).contains("<dd>手动指定</dd>", "<dd>http://campus.test:8080</dd>", "http://localhost:28080");

        save("192.168.1.20");
        assertThat(settings()).contains("<dd>http://192.168.1.20:28080</dd>").doesNotContain("仅限本机");
        save("https://lecture.example:9443/");
        assertThat(settings()).contains("<dd>https://lecture.example:9443</dd>");
        web.perform(post(SETTINGS).with(user("admin").roles("ADMIN")).with(csrf())
                        .param("address", "http://example.org:65536"))
                .andExpect(status().isOk());
        assertThat(settings()).contains("<dd>https://lecture.example:9443</dd>");

        web.perform(post(SETTINGS + "/follow").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/admin/settings"));
        assertThat(settings()).contains("<dd>跟随访问地址</dd>", "仅限本机").doesNotContain("lecture.example", "campus.test");
    }

    @Test
    void changingTheAddressUpdatesSharingAndBothCodesForTheSamePublishedActivity() throws Exception {
        String title = "换网后的讲座-" + UUID.randomUUID();
        String registration = publishAndOpenRegistration(title, 10);
        web.perform(submitRegistration(registration, "已报名同学", "13800000123", "1")).andExpect(status().isOk());
        String row = activityRow(adminListPage(title), title);
        String details = linkTarget(row, "href", "/admin/activities/");
        String poster = linkTarget(row, "href", "/activities/");
        String publicId = poster.substring("/activities/".length());
        String copy = linkTarget(row, "data-poster-link", "/admin/activities/");
        web.perform(get(copy)).andExpect(status().is3xxRedirection());
        web.perform(get(copy).with(user("admin").roles("ADMIN")))
                .andExpect(jsonPath("$.url").value("http://campus.test:8080" + poster));

        save("192.168.1.20");
        String origin = "http://192.168.1.20:28080";
        String page = web.perform(get(details).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("已报名同学", "href=\"" + details + "/edit\"", "href=\"" + poster + "\"",
                "data-poster-link=\"" + copy + "\"").doesNotContain(origin + "/admin/");
        web.perform(get(copy).with(user("admin").roles("ADMIN")))
                .andExpect(jsonPath("$.url").value(origin + poster));
        assertThat(readQrDestination(get(poster + "/registration-qr.png"))).isEqualTo(origin + "/registration/" + publicId);
        at("2026-12-10T05:30:00Z");
        assertThat(readQrDestination(get(details + "/attendance-qr.png").with(user("admin").roles("ADMIN"))))
                .isEqualTo(origin + "/attendance/" + publicId + "?token=" + signedToken(publicId));

        at("2026-12-10T08:00:00Z");
        assertThat(activityRow(adminListPage(title), title)).contains("查看海报").doesNotContain("复制海报链接");
        web.perform(get(copy).with(user("admin").roles("ADMIN"))).andExpect(status().isNotFound());
    }

    private String readQrDestination(RequestBuilder request) throws Exception {
        return decodeQr(web.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private String settings() throws Exception {
        return web.perform(get(SETTINGS).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private void save(String address) throws Exception {
        web.perform(post(SETTINGS).with(user("admin").roles("ADMIN")).with(csrf()).param("address", address))
                .andExpect(redirectedUrl("/admin/settings"));
    }
}
