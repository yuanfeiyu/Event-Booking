package com.campus.activities.settings;

import java.net.URI;

import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlWebTest
@Transactional
class ConnectivityWebTest extends ActivityWebTestSupport {
    private static final String CHECK = "/admin/settings/connectivity";

    @Test
    void onlyTheCurrentUnexpiredCodeCanReportAVisit() throws Exception {
        String first = generate();
        String path = URI.create(first).getPath();
        String statusPath = CHECK + "/" + path.substring(path.lastIndexOf('/') + 1);
        web.perform(get(statusPath).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$.state").value("WAITING"));
        web.perform(get(path)).andExpect(content().string(containsString("连接成功")));
        web.perform(get(statusPath).with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$.state").value("RECEIVED"));
        String next = generate();
        web.perform(get(path)).andExpect(status().isGone());
        web.perform(post("/admin/settings/follow").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        web.perform(get(URI.create(next).getPath())).andExpect(status().isGone());
        String last = generate();
        at("2026-12-10T03:05:00Z");
        web.perform(get(URI.create(last).getPath())).andExpect(status().isGone());
    }

    private String generate() throws Exception {
        String html = web.perform(post(CHECK).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = linkTarget(html, "data-check-url", "http://");
        String qr = linkTarget(html, "src", CHECK + "/");
        assertThat(decodeQr(web.perform(get(qr).with(user("admin").roles("ADMIN")))
                .andReturn().getResponse().getContentAsByteArray())).isEqualTo(url);
        return url;
    }
}
